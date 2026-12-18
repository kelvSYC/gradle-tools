package com.kelvsyc.gradle.credentials

import com.kelvsyc.gradle.plugins.CredentialsPlugin
import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.gradle.testfixtures.ProjectBuilder

class PlainLinksSpec : FunSpec({
    val property = "credentials.spec.token"

    fun credentials(): CredentialChainsExtension {
        val project = ProjectBuilder.builder().build()
        project.pluginManager.apply(CredentialsPlugin::class.java)
        return project.extensions.getByType(CredentialChainsExtension::class.java)
    }

    afterTest { System.clearProperty(property) }

    test("system property link returns the property") {
        System.setProperty(property, "secret")
        val credentials = credentials()
        credentials.register("token") { from(credentials.systemProperty(property)) }.get().value.get() shouldBe "secret"
    }

    test("empty system property is not found") {
        System.setProperty(property, "")
        val credentials = credentials()
        val chain = credentials.register("token") { from(credentials.systemProperty(property)) }.get()
        shouldThrowAny { chain.value.get() }.stackTraceToString() shouldContain "- system property $property: not found"
    }

    test("unset system property is not found") {
        val credentials = credentials()
        val chain = credentials.register("token") { from(credentials.systemProperty(property)) }.get()
        shouldThrowAny { chain.value.get() }.stackTraceToString() shouldContain "- system property $property: not found"
    }

    test("unset environment variable is not found") {
        val credentials = credentials()
        val chain = credentials.register("token") {
            from(credentials.environmentVariable("CREDENTIALS_SPEC_UNSET"))
        }.get()
        shouldThrowAny { chain.value.get() }.stackTraceToString() shouldContain
            "- environment variable CREDENTIALS_SPEC_UNSET: not found"
    }

    test("Gradle property link returns the property") {
        val dir = kotlin.io.path.createTempDirectory("credentials").toFile()
        dir.resolve("gradle.properties").writeText("credentials.spec.gradle=from-gradle\n")
        val project = ProjectBuilder.builder().withProjectDir(dir).build()
        project.pluginManager.apply(CredentialsPlugin::class.java)
        val credentials = project.extensions.getByType(CredentialChainsExtension::class.java)
        credentials.register("token") { from(credentials.gradleProperty("credentials.spec.gradle")) }
            .get().value.get() shouldBe "from-gradle"
    }

    test("environment predicates are exposed") {
        val os = System.getProperty("os.name")
        credentials().environment.macOs.get() shouldBe os.startsWith("Mac")
    }
})
