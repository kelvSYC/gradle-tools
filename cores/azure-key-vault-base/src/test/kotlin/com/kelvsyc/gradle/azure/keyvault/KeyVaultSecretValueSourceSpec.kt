package com.kelvsyc.gradle.azure.keyvault

import com.azure.core.exception.ClientAuthenticationException
import com.azure.core.exception.HttpResponseException
import com.azure.core.exception.ResourceNotFoundException
import com.azure.core.http.HttpResponse
import com.azure.security.keyvault.secrets.SecretClient
import com.azure.security.keyvault.secrets.models.KeyVaultSecret
import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import org.gradle.api.GradleException
import org.gradle.api.provider.Provider
import org.gradle.kotlin.dsl.registerIfAbsent
import org.gradle.testfixtures.ProjectBuilder
import java.io.IOException
import java.io.UncheckedIOException

class KeyVaultSecretValueSourceSpec : FunSpec() {
    init {
        test("obtain - returns secret value on success") {
            val project = ProjectBuilder.builder().build()
            val client = mockk<SecretClient>()
            MockSecretClientBuildService.mockClient = client
            val service = project.gradle.sharedServices.registerIfAbsent("kv", MockSecretClientBuildService::class)
            val nameSlot = slot<String>()
            val secret = mockk<KeyVaultSecret>()
            every { secret.value } returns "super-secret"
            every { client.getSecret(capture(nameSlot)) } returns secret

            val provider = project.providers.of(KeyVaultSecretValueSource::class.java) {
                parameters.service.set(service)
                parameters.secretName.set("my-secret")
            }
            val result = provider.get()

            result shouldBe "super-secret"
            nameSlot.captured shouldBe "my-secret"
        }

        test("obtain - passes version when set") {
            val project = ProjectBuilder.builder().build()
            val client = mockk<SecretClient>()
            MockSecretClientBuildService.mockClient = client
            val service = project.gradle.sharedServices.registerIfAbsent("kv", MockSecretClientBuildService::class)
            val nameSlot = slot<String>()
            val versionSlot = slot<String>()
            val secret = mockk<KeyVaultSecret>()
            every { secret.value } returns "versioned-secret"
            every { client.getSecret(capture(nameSlot), capture(versionSlot)) } returns secret

            val provider = project.providers.of(KeyVaultSecretValueSource::class.java) {
                parameters.service.set(service)
                parameters.secretName.set("my-secret")
                parameters.version.set("abc123")
            }
            val result = provider.get()

            result shouldBe "versioned-secret"
            nameSlot.captured shouldBe "my-secret"
            versionSlot.captured shouldBe "abc123"
        }

        test("not found is absent") {
            providerFailingWith(null, ResourceNotFoundException("nope", response(404))).orNull.shouldBeNull()
        }

        test("missing version absent") {
            providerFailingWith("v7", ResourceNotFoundException("nope", response(404))).orNull.shouldBeNull()
        }

        test("access denied throws") {
            val provider = providerFailingWith(null, HttpResponseException("forbidden", response(403)))

            val error = shouldThrowAny { provider.get() }.gradleCause().shouldNotBeNull()
            error.message shouldContain "Azure Key Vault"
            error.message shouldContain "my-secret"
        }

        test("network failure throws") {
            val provider = providerFailingWith(null, UncheckedIOException(IOException("Connection refused")))

            val error = shouldThrowAny { provider.get() }.gradleCause().shouldNotBeNull()
            error.message shouldContain "Azure Key Vault"
            error.message shouldContain "my-secret"
        }

        test("authentication failure throws") {
            val provider = providerFailingWith(null, ClientAuthenticationException("unauthenticated", response(401)))

            val error = shouldThrowAny { provider.get() }.gradleCause().shouldNotBeNull()
            error.message shouldContain "Azure Key Vault"
            error.message shouldContain "my-secret"
        }
    }

    private fun response(status: Int): HttpResponse = mockk<HttpResponse>(relaxed = true).also {
        every { it.statusCode } returns status
    }

    private fun providerFailingWith(version: String?, exception: Exception): Provider<String> {
        val project = ProjectBuilder.builder().build()
        val client = mockk<SecretClient>()
        MockSecretClientBuildService.mockClient = client
        val service = project.gradle.sharedServices.registerIfAbsent("kv", MockSecretClientBuildService::class)
        every { client.getSecret(any<String>()) } throws exception
        every { client.getSecret(any<String>(), any<String>()) } throws exception
        return project.providers.of(KeyVaultSecretValueSource::class.java) {
            parameters.service.set(service)
            parameters.secretName.set("my-secret")
            version?.let { parameters.version.set(it) }
        }
    }

    private fun Throwable.gradleCause(): GradleException? =
        generateSequence(this) { it.cause }.filterIsInstance<GradleException>().firstOrNull()
}
