package com.kelvsyc.gradle.onepassword

import com.kelvsyc.gradle.clients.CredentialReference
import com.kelvsyc.gradle.clients.StoredCredential
import com.kelvsyc.gradle.clients.asCredentialReference
import com.kelvsyc.gradle.plugins.OnePasswordCliPlugin
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.string.shouldStartWith
import org.gradle.api.Project
import org.gradle.api.services.BuildServiceRegistration
import org.gradle.testfixtures.ProjectBuilder
import java.io.File

class OnePasswordExtensionSpec : FunSpec() {
    private class Fixture {
        val root: Project = ProjectBuilder.builder().build()
        val child: Project = ProjectBuilder.builder().withParent(root).withName("child").build()

        init {
            root.pluginManager.apply(OnePasswordCliPlugin::class.java)
            child.pluginManager.apply(OnePasswordCliPlugin::class.java)
        }

        fun extension(project: Project): OnePasswordExtension =
            project.extensions.getByType(OnePasswordExtension::class.java)

        fun registrations(): List<BuildServiceRegistration<*, *>> =
            root.gradle.sharedServices.registrations.filter { it.name.startsWith("onePassword-") }

        fun references(registration: BuildServiceRegistration<*, *>): Set<String> =
            (registration.parameters as OnePasswordService.Params).references.get()
    }

    init {
        test("the plugin creates the onePassword extension") {
            val fixture = Fixture()

            fixture.root.extensions.findByName("onePassword") shouldBe fixture.extension(fixture.root)
        }

        test("secret() adds the reference to the service's references") {
            val fixture = Fixture()

            fixture.extension(fixture.root).secret("op://v/i/f")

            val registrations = fixture.registrations()
            registrations shouldHaveSize 1
            fixture.references(registrations.single()) shouldContainExactly setOf("op://v/i/f")
        }

        test("the same reference from two projects with the same settings uses one service and one entry") {
            val fixture = Fixture()

            fixture.extension(fixture.root).secret("op://v/i/f")
            fixture.extension(fixture.child).secret("op://v/i/f")

            val registrations = fixture.registrations()
            registrations shouldHaveSize 1
            fixture.references(registrations.single()) shouldContainExactly setOf("op://v/i/f")
        }

        test("a different account uses a second service") {
            val fixture = Fixture()
            fixture.extension(fixture.child).account.set("other.1password.com")

            fixture.extension(fixture.root).secret("op://v/i/f")
            fixture.extension(fixture.child).secret("op://v/i/g")

            val registrations = fixture.registrations()
            registrations shouldHaveSize 2
            registrations.map { fixture.references(it) }.toSet() shouldBe setOf(setOf("op://v/i/f"), setOf("op://v/i/g"))
            val child = registrations.single { fixture.references(it) == setOf("op://v/i/g") }
            (child.parameters as OnePasswordService.Params).account.get() shouldBe "other.1password.com"
        }

        test("an explicit opCommand uses a second service and reaches its parameters") {
            val fixture = Fixture()
            fixture.extension(fixture.child).opCommand.set("/opt/op")

            fixture.extension(fixture.root).secret("op://v/i/f")
            fixture.extension(fixture.child).secret("op://v/i/g")

            val registrations = fixture.registrations()
            registrations shouldHaveSize 2
            val child = registrations.single { fixture.references(it) == setOf("op://v/i/g") }
            (child.parameters as OnePasswordService.Params).opCommand.get() shouldBe "/opt/op"
        }

        test("an environment variable tokenRef is accepted and reaches the service's parameters") {
            val fixture = Fixture()
            fixture.extension(fixture.root).tokenRef.set(CredentialReference.EnvironmentVariable("T"))

            fixture.extension(fixture.root).secret("op://v/i/f")

            val params = fixture.registrations().single().parameters as OnePasswordService.Params
            params.tokenRef.get() shouldBe CredentialReference.EnvironmentVariable("T")
        }

        test("a different tokenRef uses a second service") {
            val fixture = Fixture()
            fixture.extension(fixture.root).tokenRef.set(CredentialReference.EnvironmentVariable("T"))
            fixture.extension(fixture.child).tokenRef.set(CredentialReference.SystemProperty("T"))

            fixture.extension(fixture.root).secret("op://v/i/f")
            fixture.extension(fixture.child).secret("op://v/i/f")

            fixture.registrations() shouldHaveSize 2
        }

        test("a literal tokenRef fails without registering a service or showing the value") {
            val fixture = Fixture()
            val extension = fixture.extension(fixture.root)
            extension.tokenRef.set(fixture.root.providers.provider { "x-token-value" }.asCredentialReference())

            val e = shouldThrow<OnePasswordException> { extension.secret("op://v/i/f") }

            e.message shouldNotContain "x-token-value"
            fixture.registrations().shouldBeEmpty()
        }

        test("a literal tokenRef fails item() too") {
            val fixture = Fixture()
            val extension = fixture.extension(fixture.root)
            @OptIn(StoredCredential::class)
            extension.tokenRef.set(CredentialReference.Literal("x-token-value"))

            shouldThrow<OnePasswordException> { extension.item("op://v/i") }
            fixture.registrations().shouldBeEmpty()
        }

        test("setting account after secret() fails") {
            val fixture = Fixture()
            val extension = fixture.extension(fixture.root)
            extension.secret("op://v/i/f")

            shouldThrowAny { extension.account.set("late") }.message shouldContain "final"
        }

        test("an invalid reference fails at the secret() call") {
            val fixture = Fixture()

            shouldThrow<OnePasswordException> { fixture.extension(fixture.root).secret("op://v") }
            shouldThrow<OnePasswordException> { fixture.extension(fixture.root).item("op://v/i/f") }
        }

        test("item() registers the service without adding a reference") {
            val fixture = Fixture()

            fixture.extension(fixture.root).item("op://v/i")

            fixture.references(fixture.registrations().single()).shouldBeEmpty()
        }

        test("the service is named after a hash of the connection") {
            val fixture = Fixture()

            fixture.extension(fixture.root).secret("op://v/i/f")

            fixture.registrations().single().name shouldStartWith "onePassword-"
            fixture.registrations().single().name.length shouldBe "onePassword-".length + 12
        }

        test("the providers are not computed by secret() or item(), only when read") {
            val dir = tempdir()
            val marker = File(dir, "ran")
            val op = File(dir, "op").apply {
                writeText("#!/bin/sh\ntouch '${marker.absolutePath}'\nexit 1\n")
                setExecutable(true)
            }
            val fixture = Fixture()
            val extension = fixture.extension(fixture.root)
            extension.opCommand.set(op.absolutePath)

            val secret = extension.secret("op://v/i/f")
            extension.item("op://v/i")

            marker.exists() shouldBe false
            shouldThrowAny { secret.get() }
            marker.exists() shouldBe true
        }
    }
}
