package com.kelvsyc.gradle.hashicorp.vault

import io.github.jopenlibs.vault.Vault
import io.github.jopenlibs.vault.api.Logical
import io.github.jopenlibs.vault.response.LogicalResponse
import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.mockk.every
import io.mockk.mockk
import org.gradle.api.GradleException
import org.gradle.api.provider.Provider
import org.gradle.kotlin.dsl.registerIfAbsent
import org.gradle.testfixtures.ProjectBuilder

class KvSecretValueSourceSpec : FunSpec() {
    init {
        test("returns value") {
            providerReading(200, mapOf("apiKey" to "k-1")).get() shouldBe "k-1"
        }

        test("absent when missing") {
            providerReading(404, emptyMap()).orNull.shouldBeNull()
        }

        test("403 throws") {
            val provider = providerReading(403, emptyMap())

            val error = shouldThrowAny { provider.get() }.gradleCause().shouldNotBeNull()
            error.message shouldContain "HashiCorp Vault"
            error.message shouldContain "secret/myapp"
        }
    }

    private fun providerReading(status: Int, data: Map<String, String>): Provider<String> {
        val project = ProjectBuilder.builder().build()
        val response = mockk<LogicalResponse>()
        every { response.restResponse.status } returns status
        every { response.data } returns data
        val logical = mockk<Logical>()
        every { logical.read("secret/myapp") } returns response
        val vault = mockk<Vault>()
        every { vault.logical() } returns logical
        MockVaultClientBuildService.mockClient = vault
        val service = project.gradle.sharedServices.registerIfAbsent("vault", MockVaultClientBuildService::class)
        return project.providers.of(KvSecretValueSource::class.java) {
            val parameters: KvSecretValueSource.Parameters = parameters
            parameters.service.set(service)
            parameters.path.set("secret/myapp")
            parameters.key.set("apiKey")
        }
    }

    private fun Throwable.gradleCause(): GradleException? =
        generateSequence(this) { it.cause }.filterIsInstance<GradleException>().firstOrNull()
}
