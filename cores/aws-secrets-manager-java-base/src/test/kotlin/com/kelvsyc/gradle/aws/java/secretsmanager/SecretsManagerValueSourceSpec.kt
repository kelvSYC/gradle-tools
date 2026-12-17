package com.kelvsyc.gradle.aws.java.secretsmanager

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
import software.amazon.awssdk.awscore.exception.AwsErrorDetails
import software.amazon.awssdk.core.exception.SdkClientException
import software.amazon.awssdk.services.secretsmanager.SecretsManagerClient
import software.amazon.awssdk.services.secretsmanager.model.GetSecretValueRequest
import software.amazon.awssdk.services.secretsmanager.model.GetSecretValueResponse
import software.amazon.awssdk.services.secretsmanager.model.ResourceNotFoundException
import software.amazon.awssdk.services.secretsmanager.model.SecretsManagerException

class SecretsManagerValueSourceSpec : FunSpec() {
    init {
        test("obtain - returns secret string on success") {
            val project = ProjectBuilder.builder().build()
            val client = mockk<SecretsManagerClient>()
            MockSecretsManagerClientBuildService.mockClient = client
            val service = project.gradle.sharedServices.registerIfAbsent(
                "sm",
                MockSecretsManagerClientBuildService::class
            )
            val slot = slot<GetSecretValueRequest>()
            val response = mockk<GetSecretValueResponse>()
            every { response.secretString() } returns "super-secret"
            every { client.getSecretValue(capture(slot)) } returns response

            val provider = project.providers.of(SecretsManagerValueSource::class.java) {
                parameters.service.set(service)
                parameters.secretName.set("my-secret")
            }
            val result = provider.get()

            result shouldBe "super-secret"
            slot.captured.secretId() shouldBe "my-secret"
        }

        test("not found is absent") {
            val provider = providerFailingWith(ResourceNotFoundException.builder().message("nope").build())

            provider.orNull.shouldBeNull()
        }

        test("access denied throws") {
            val denied = SecretsManagerException.builder()
                .message("denied")
                .awsErrorDetails(AwsErrorDetails.builder().errorCode("AccessDeniedException").build())
                .build()
            val provider = providerFailingWith(denied)

            val error = shouldThrowAny { provider.get() }.gradleCause().shouldNotBeNull()
            error.message shouldContain "AWS Secrets Manager"
            error.message shouldContain "my-secret"
        }

        test("client error throws") {
            val provider = providerFailingWith(SdkClientException.create("no credentials"))

            val error = shouldThrowAny { provider.get() }.gradleCause().shouldNotBeNull()
            error.message shouldContain "AWS Secrets Manager"
            error.message shouldContain "my-secret"
        }

        test("binary secret throws") {
            val project = ProjectBuilder.builder().build()
            val client = mockk<SecretsManagerClient>()
            MockSecretsManagerClientBuildService.mockClient = client
            val service = project.gradle.sharedServices.registerIfAbsent("sm", MockSecretsManagerClientBuildService::class)
            val response = mockk<GetSecretValueResponse>()
            every { response.secretString() } returns null
            every { client.getSecretValue(any<GetSecretValueRequest>()) } returns response

            val provider = project.providers.of(SecretsManagerValueSource::class.java) {
                parameters.service.set(service)
                parameters.secretName.set("my-secret")
            }

            val error = shouldThrowAny { provider.get() }.gradleCause().shouldNotBeNull()
            error.message shouldContain "binary"
            error.message shouldContain "my-secret"
        }
    }

    private fun providerFailingWith(exception: Exception): Provider<String> {
        val project = ProjectBuilder.builder().build()
        val client = mockk<SecretsManagerClient>()
        MockSecretsManagerClientBuildService.mockClient = client
        val service = project.gradle.sharedServices.registerIfAbsent("sm", MockSecretsManagerClientBuildService::class)
        every { client.getSecretValue(any<GetSecretValueRequest>()) } throws exception
        return project.providers.of(SecretsManagerValueSource::class.java) {
            parameters.service.set(service)
            parameters.secretName.set("my-secret")
        }
    }

    private fun Throwable.gradleCause(): GradleException? =
        generateSequence(this) { it.cause }.filterIsInstance<GradleException>().firstOrNull()
}
