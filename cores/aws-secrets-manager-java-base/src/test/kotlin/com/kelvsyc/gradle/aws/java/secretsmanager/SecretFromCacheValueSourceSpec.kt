package com.kelvsyc.gradle.aws.java.secretsmanager

import com.amazonaws.secretsmanager.caching.SecretCache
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
import software.amazon.awssdk.awscore.exception.AwsErrorDetails
import software.amazon.awssdk.core.exception.SdkClientException
import software.amazon.awssdk.services.secretsmanager.model.ResourceNotFoundException
import software.amazon.awssdk.services.secretsmanager.model.SecretsManagerException

class SecretFromCacheValueSourceSpec : FunSpec() {
    init {
        test("obtain - returns secret string from cache") {
            val provider = providerOf { every { it.getSecretString("my-secret") } returns "cached-value" }

            provider.get() shouldBe "cached-value"
        }

        test("not found is absent") {
            val provider = providerOf {
                every { it.getSecretString("my-secret") } throws
                    ResourceNotFoundException.builder().message("nope").build()
            }

            provider.orNull.shouldBeNull()
        }

        test("access denied throws") {
            val denied = SecretsManagerException.builder()
                .message("denied")
                .awsErrorDetails(AwsErrorDetails.builder().errorCode("AccessDeniedException").build())
                .build()
            val provider = providerOf { every { it.getSecretString("my-secret") } throws denied }

            val error = shouldThrowAny { provider.get() }.gradleCause().shouldNotBeNull()
            error.message shouldContain "AWS Secrets Manager"
            error.message shouldContain "my-secret"
        }

        test("client error throws") {
            val provider = providerOf {
                every { it.getSecretString("my-secret") } throws SdkClientException.create("no credentials")
            }

            val error = shouldThrowAny { provider.get() }.gradleCause().shouldNotBeNull()
            error.message shouldContain "AWS Secrets Manager"
            error.message shouldContain "my-secret"
        }

        test("binary secret throws") {
            val provider = providerOf { every { it.getSecretString("my-secret") } returns null }

            val error = shouldThrowAny { provider.get() }.gradleCause().shouldNotBeNull()
            error.message shouldContain "binary"
            error.message shouldContain "my-secret"
        }
    }

    private fun providerOf(stub: (SecretCache) -> Unit): Provider<String> {
        val project = ProjectBuilder.builder().build()
        val cache = mockk<SecretCache>()
        stub(cache)
        MockSecretCacheBuildService.mockClient = cache
        val service = project.gradle.sharedServices.registerIfAbsent("sm-cache", MockSecretCacheBuildService::class)
        return project.providers.of(SecretFromCacheValueSource::class.java) {
            parameters.service.set(service)
            parameters.secretName.set("my-secret")
        }
    }

    private fun Throwable.gradleCause(): GradleException? =
        generateSequence(this) { it.cause }.filterIsInstance<GradleException>().firstOrNull()
}
