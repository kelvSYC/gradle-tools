package com.kelvsyc.gradle.credentials

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.mockk.every
import io.mockk.mockk
import org.gradle.api.GradleException
import org.gradle.api.provider.ProviderFactory
import org.gradle.testfixtures.ProjectBuilder

class CredentialEnvironmentSpec : FunSpec({
    val project = ProjectBuilder.builder().build()

    fun environment(env: Map<String, String>, properties: Map<String, String> = emptyMap()): CredentialEnvironment {
        val providers = mockk<ProviderFactory>()
        every { providers.environmentVariable(any<String>()) } answers {
            project.providers.provider { env[firstArg<String>()] }
        }
        every { providers.gradleProperty(any<String>()) } answers {
            project.providers.provider { properties[firstArg<String>()] }
        }
        every { providers.systemProperty(any<String>()) } answers { project.providers.systemProperty(firstArg<String>()) }
        return CredentialEnvironment(providers)
    }

    test("ci follows detection") {
        environment(mapOf("CI" to "true")).ci.get() shouldBe true
        environment(emptyMap()).ci.get() shouldBe false
    }

    test("credentialChains.ci=true overrides no detection") {
        environment(emptyMap(), mapOf("credentialChains.ci" to "true")).ci.get() shouldBe true
    }

    test("credentialChains.ci=false overrides detection") {
        environment(mapOf("GITHUB_ACTIONS" to "true"), mapOf("credentialChains.ci" to "false")).ci.get() shouldBe false
    }

    test("an invalid credentialChains.ci fails, naming the property and value") {
        val e = shouldThrow<GradleException> {
            environment(emptyMap(), mapOf("credentialChains.ci" to "yes")).ci.get()
        }
        e.message shouldContain "credentialChains.ci"
        e.message shouldContain "'yes'"
    }
})

