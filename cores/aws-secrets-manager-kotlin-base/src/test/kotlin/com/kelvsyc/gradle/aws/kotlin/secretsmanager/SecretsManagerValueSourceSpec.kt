package com.kelvsyc.gradle.aws.kotlin.secretsmanager

import aws.sdk.kotlin.services.secretsmanager.SecretsManagerClient
import aws.sdk.kotlin.services.secretsmanager.model.GetSecretValueRequest
import aws.sdk.kotlin.services.secretsmanager.model.GetSecretValueResponse
import aws.sdk.kotlin.services.secretsmanager.model.ResourceNotFoundException
import aws.sdk.kotlin.services.secretsmanager.model.SecretsManagerException
import aws.smithy.kotlin.runtime.ClientException
import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.mockk.coEvery
import io.mockk.mockk
import io.mockk.slot
import org.gradle.api.GradleException
import org.gradle.api.provider.Provider
import org.gradle.kotlin.dsl.registerIfAbsent
import org.gradle.testfixtures.ProjectBuilder

class SecretsManagerValueSourceSpec : FunSpec() {
    init {
        test("obtain - returns secret string on success") {
            val slot = slot<GetSecretValueRequest>()
            val provider = providerOf {
                coEvery { it.getSecretValue(capture(slot)) } returns GetSecretValueResponse {
                    secretString = "super-secret"
                }
            }

            provider.get() shouldBe "super-secret"
            slot.captured.secretId shouldBe "my-secret"
        }

        test("not found is absent") {
            val provider = providerOf {
                coEvery { it.getSecretValue(any<GetSecretValueRequest>()) } throws
                    ResourceNotFoundException { message = "nope" }
            }

            provider.orNull.shouldBeNull()
        }

        test("access denied throws") {
            val provider = providerOf {
                coEvery { it.getSecretValue(any<GetSecretValueRequest>()) } throws SecretsManagerException("denied")
            }

            val error = shouldThrowAny { provider.get() }.gradleCause().shouldNotBeNull()
            error.message shouldContain "AWS Secrets Manager"
            error.message shouldContain "my-secret"
        }

        test("client error throws") {
            val provider = providerOf {
                coEvery { it.getSecretValue(any<GetSecretValueRequest>()) } throws ClientException("no credentials")
            }

            val error = shouldThrowAny { provider.get() }.gradleCause().shouldNotBeNull()
            error.message shouldContain "AWS Secrets Manager"
            error.message shouldContain "my-secret"
        }

        test("binary secret throws") {
            val provider = providerOf {
                coEvery { it.getSecretValue(any<GetSecretValueRequest>()) } returns GetSecretValueResponse {
                    secretBinary = byteArrayOf(1)
                }
            }

            val error = shouldThrowAny { provider.get() }.gradleCause().shouldNotBeNull()
            error.message shouldContain "binary"
            error.message shouldContain "my-secret"
        }
    }

    private fun providerOf(stub: (SecretsManagerClient) -> Unit): Provider<String> {
        val project = ProjectBuilder.builder().build()
        val client = mockk<SecretsManagerClient>()
        stub(client)
        MockSecretsManagerClientBuildService.mockClient = client
        val service = project.gradle.sharedServices.registerIfAbsent("sm", MockSecretsManagerClientBuildService::class)
        return project.providers.of(SecretsManagerValueSource::class.java) {
            parameters.service.set(service)
            parameters.secretName.set("my-secret")
        }
    }

    private fun Throwable.gradleCause(): GradleException? =
        generateSequence(this) { it.cause }.filterIsInstance<GradleException>().firstOrNull()
}
