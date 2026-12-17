package com.kelvsyc.gradle.hashicorp.vault

import io.github.jopenlibs.vault.Vault
import io.github.jopenlibs.vault.VaultException
import io.github.jopenlibs.vault.api.Logical
import io.github.jopenlibs.vault.response.LogicalResponse
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.mockk.every
import io.mockk.mockk
import org.gradle.api.GradleException
import org.gradle.kotlin.dsl.registerIfAbsent
import org.gradle.testfixtures.ProjectBuilder

class VaultClientBuildServiceKvSpec : FunSpec() {
    init {
        test("200 returns data") {
            val service = serviceReading { response(200, mapOf("apiKey" to "k-1")) }

            service.getKvSecretMap("secret/myapp") shouldBe mapOf("apiKey" to "k-1")
            service.getKvSecret("secret/myapp", "apiKey") shouldBe "k-1"
        }

        test("404 is absent") {
            val service = serviceReading { response(404, emptyMap()) }

            service.getKvSecretMap("secret/myapp").shouldBeNull()
            service.getKvSecret("secret/myapp", "apiKey").shouldBeNull()
        }

        test("missing key is absent") {
            val service = serviceReading { response(200, mapOf("other" to "x")) }

            service.getKvSecret("secret/myapp", "apiKey").shouldBeNull()
        }

        test("403 throws") {
            val service = serviceReading { response(403, emptyMap()) }

            val error = shouldThrow<GradleException> { service.getKvSecretMap("secret/myapp") }
            error.message shouldContain "HashiCorp Vault"
            error.message shouldContain "secret/myapp"
            error.message shouldContain "403"
        }

        test("driver error throws") {
            val service = serviceReading { throw VaultException("boom", 500) }

            val error = shouldThrow<GradleException> { service.getKvSecretMap("secret/myapp") }
            error.message shouldContain "secret/myapp"
        }
    }

    private fun response(status: Int, data: Map<String, String>): LogicalResponse = mockk<LogicalResponse>().also {
        every { it.restResponse.status } returns status
        every { it.data } returns data
    }

    private fun serviceReading(answer: () -> LogicalResponse): VaultClientBuildService {
        val project = ProjectBuilder.builder().build()
        val logical = mockk<Logical>()
        val vault = mockk<Vault>()
        every { vault.logical() } returns logical
        every { logical.read(any()) } answers { answer() }
        MockVaultClientBuildService.mockClient = vault
        return project.gradle.sharedServices.registerIfAbsent("vault", MockVaultClientBuildService::class).get()
    }
}
