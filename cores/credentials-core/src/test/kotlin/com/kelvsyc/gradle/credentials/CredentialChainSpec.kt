package com.kelvsyc.gradle.credentials

import com.kelvsyc.gradle.plugins.CredentialsPlugin
import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.maps.shouldBeEmpty
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.provider.Provider
import org.gradle.testfixtures.ProjectBuilder

class CredentialChainSpec : FunSpec() {
    private lateinit var project: Project
    private lateinit var credentials: CredentialChainsExtension

    init {
        beforeTest {
            TestSecretValueSource.obtained.clear()
            project = ProjectBuilder.builder().build()
            project.pluginManager.apply(CredentialsPlugin::class.java)
            credentials = project.extensions.getByType(CredentialChainsExtension::class.java)
            project.file("b.txt").writeText("b")
            project.file("c.txt").writeText("c")
        }

        test("first present link wins") {
            val chain = chain { from(link("A", "a.txt")); from(link("B", "b.txt")); from(link("C", "c.txt")) }
            chain.value.get() shouldBe "b"
            TestSecretValueSource.obtained["c.txt"].shouldBeNull()
        }

        test("not applicable link is skipped without reading its value") {
            val chain = chain { from(link("A", "b.txt", notApplicable = "X is not set")); from(link("B", "c.txt")) }
            chain.value.get() shouldBe "c"
            TestSecretValueSource.obtained["b.txt"].shouldBeNull()
        }

        test("false condition skips without reading") {
            val chain = chain { from(link("A", "b.txt")) { onlyIf(constant(false)) }; from(link("B", "c.txt")) }
            chain.value.get() shouldBe "c"
            TestSecretValueSource.obtained["b.txt"].shouldBeNull()
        }

        test("failing link fails the read and stops the chain") {
            val chain = chain { from(link("A", "a.txt", fail = "link broken")); from(link("B", "b.txt")) }
            val error = shouldThrowAny { chain.value.get() }.gradleCause().shouldNotBeNull()
            error.message shouldBe "link broken"
            TestSecretValueSource.obtained["b.txt"].shouldBeNull()
        }

        test("exhausted chain lists every link with its reason") {
            val chain = chain {
                from(link("A", "b.txt", notApplicable = "X is not set"))
                from(link("B", "b.txt")) { onlyIf(constant(false)) }
                from(link("C", "missing.txt"))
            }
            val message = shouldThrowAny { chain.value.get() }.gradleCause().shouldNotBeNull().message
            message shouldContain "chain 'token' has no value:"
            message shouldContain "- A: not applicable: X is not set"
            message shouldContain "- B: condition false"
            message shouldContain "- C: not found"
        }

        test("a condition with no value counts as false") {
            val chain = chain {
                from(link("A", "b.txt")) { onlyIf(project.objects.property(Boolean::class.java)) }
                from(link("C", "missing.txt"))
            }
            val message = shouldThrowAny { chain.value.get() }.gradleCause().shouldNotBeNull().message
            message shouldContain "chain 'token' has no value:"
            message shouldContain "- A: condition false"
            TestSecretValueSource.obtained["b.txt"].shouldBeNull()
        }

        test("empty chain fails with the exhaustion message") {
            val chain = chain { }
            shouldThrowAny { chain.value.get() }.gradleCause().shouldNotBeNull().message shouldBe
                "chain 'token' has no value:"
        }

        test("link added after wiring takes part") {
            val chain = chain { }
            val value = chain.value
            chain.from(link("B", "b.txt"))
            value.get() shouldBe "b"
        }

        test("reference resolves to the value") {
            val chain = chain { from(link("B", "b.txt")) }
            chain.reference.get().resolve() shouldBe "b"
        }

        test("one link shared by two chains") {
            val shared = link("S", "b.txt")
            val x = credentials.register("x") { from(shared) { onlyIf(constant(false)) } }.get()
            val y = credentials.register("y") { from(shared) }.get()
            shouldThrowAny { x.value.get() }.gradleCause().shouldNotBeNull().message shouldContain "- S: condition false"
            y.value.get() shouldBe "b"
        }

        test("generic link wraps any provider") {
            val chain = chain { from("generic", secret("b.txt")) }
            chain.value.get() shouldBe "b"
        }

        test("nothing is evaluated while configuring") {
            val chain = chain {
                from(link("A", "a.txt", notApplicable = "X is not set"))
                from(link("B", "b.txt")) { onlyIf(constant(true)) }
                from(link("C", "c.txt"))
            }
            project.objects.property(String::class.java).set(chain.value)
            TestSecretValueSource.obtained.shouldBeEmpty()
        }
    }

    private fun chain(configure: CredentialChain.() -> Unit): CredentialChain =
        credentials.register("token") { configure() }.get()

    private fun secret(file: String, fail: String? = null): Provider<String> =
        project.providers.of(TestSecretValueSource::class.java) {
            parameters.file.set(project.file(file))
            fail?.let { parameters.fail.set(it) }
        }

    private fun link(description: String, file: String, notApplicable: String? = null, fail: String? = null) =
        CredentialLink(
            description,
            secret(file, fail),
            project.objects.property(String::class.java).apply { notApplicable?.let { value(it) } },
        )

    private fun constant(value: Boolean): Provider<Boolean> = project.objects.property(Boolean::class.java).value(value)

    private fun Throwable.gradleCause(): GradleException? =
        generateSequence(this) { it.cause }.filterIsInstance<GradleException>().firstOrNull()
}
