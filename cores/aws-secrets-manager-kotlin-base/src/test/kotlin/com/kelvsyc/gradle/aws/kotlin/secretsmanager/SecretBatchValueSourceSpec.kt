package com.kelvsyc.gradle.aws.kotlin.secretsmanager

import aws.sdk.kotlin.services.secretsmanager.SecretsManagerClient
import aws.sdk.kotlin.services.secretsmanager.model.ApiErrorType
import aws.sdk.kotlin.services.secretsmanager.model.BatchGetSecretValueRequest
import aws.sdk.kotlin.services.secretsmanager.model.BatchGetSecretValueResponse
import aws.sdk.kotlin.services.secretsmanager.model.SecretValueEntry
import aws.sdk.kotlin.services.secretsmanager.model.SecretsManagerException
import aws.sdk.kotlin.services.secretsmanager.paginators.batchGetSecretValuePaginated
import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.maps.shouldContain
import io.kotest.matchers.maps.shouldHaveSize
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain as stringShouldContain
import io.kotest.matchers.string.shouldNotContain
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.slot
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import org.gradle.api.GradleException
import org.gradle.api.provider.Provider
import org.gradle.kotlin.dsl.registerIfAbsent
import org.gradle.testfixtures.ProjectBuilder

class SecretBatchValueSourceSpec : FunSpec() {
    init {
        test("obtain - returns map of secret names to values") {
            val project = ProjectBuilder.builder().build()
            val client = mockk<SecretsManagerClient>()
            MockSecretsManagerClientBuildService.mockClient = client
            val service =
                project.gradle.sharedServices.registerIfAbsent("sm", MockSecretsManagerClientBuildService::class)
            val requestSlot = slot<BatchGetSecretValueRequest>()

            mockkStatic("aws.sdk.kotlin.services.secretsmanager.paginators.PaginatorsKt")
            every { client.batchGetSecretValuePaginated(capture(requestSlot)) } returns flowOf(
                BatchGetSecretValueResponse {
                    secretValues = listOf(
                        SecretValueEntry { name = "secret-one"; secretString = "value-one" },
                        SecretValueEntry { name = "secret-two"; secretString = "value-two" },
                    )
                }
            )

            val provider = project.providers.of(SecretBatchValueSource::class.java) {
                parameters.service.set(service)
                parameters.secretIds.set(setOf("secret-one", "secret-two"))
            }
            val result = provider.get()

            result shouldHaveSize 2
            result shouldContain ("secret-one" to "value-one")
            result shouldContain ("secret-two" to "value-two")
            requestSlot.captured.secretIdList!! shouldContain "secret-one"
            requestSlot.captured.secretIdList!! shouldContain "secret-two"
        }

        test("batch omits not-found") {
            val provider = batchProvider(
                entries = listOf(entry("one", "value-one")),
                errors = listOf(error("two", "ResourceNotFoundException")),
            )

            provider.get() shouldBe mapOf("one" to "value-one")
        }

        test("batch error names failure without values") {
            val provider = batchProvider(
                entries = listOf(entry("one", "value-one")),
                errors = listOf(error("two", "AccessDeniedException")),
            )

            val failure = shouldThrowAny { provider.get() }.gradleCause().shouldNotBeNull()
            failure.message stringShouldContain "two"
            failure.message shouldNotContain "value-one"
        }

        test("batch binary entry throws") {
            val provider = batchProvider(entries = listOf(entry("bin", null)), errors = emptyList())

            shouldThrowAny { provider.get() }.gradleCause().shouldNotBeNull().message stringShouldContain "bin"
        }

        test("empty batch is an empty map") {
            batchProvider(entries = emptyList(), errors = emptyList()).get() shouldBe emptyMap()
        }

        test("request error throws") {
            val project = ProjectBuilder.builder().build()
            val client = mockk<SecretsManagerClient>()
            MockSecretsManagerClientBuildService.mockClient = client
            val service =
                project.gradle.sharedServices.registerIfAbsent("sm", MockSecretsManagerClientBuildService::class)
            mockkStatic("aws.sdk.kotlin.services.secretsmanager.paginators.PaginatorsKt")
            every { client.batchGetSecretValuePaginated(any<BatchGetSecretValueRequest>()) } returns
                flow { throw SecretsManagerException("throttled") }

            val provider = project.providers.of(SecretBatchValueSource::class.java) {
                parameters.service.set(service)
                parameters.secretIds.set(setOf("one"))
            }

            shouldThrowAny { provider.get() }.gradleCause().shouldNotBeNull().message stringShouldContain "one"
        }
    }

    private fun entry(name: String, value: String?): SecretValueEntry = SecretValueEntry {
        this.name = name
        secretString = value
        if (value == null) secretBinary = byteArrayOf(1)
    }

    private fun error(id: String, code: String): ApiErrorType = ApiErrorType {
        secretId = id
        errorCode = code
        message = "failed"
    }

    private fun batchProvider(entries: List<SecretValueEntry>, errors: List<ApiErrorType>): Provider<Map<String, String>> {
        val project = ProjectBuilder.builder().build()
        val client = mockk<SecretsManagerClient>()
        MockSecretsManagerClientBuildService.mockClient = client
        val service = project.gradle.sharedServices.registerIfAbsent("sm", MockSecretsManagerClientBuildService::class)
        mockkStatic("aws.sdk.kotlin.services.secretsmanager.paginators.PaginatorsKt")
        every { client.batchGetSecretValuePaginated(any<BatchGetSecretValueRequest>()) } returns flowOf(
            BatchGetSecretValueResponse {
                secretValues = entries
                this.errors = errors
            }
        )
        return project.providers.of(SecretBatchValueSource::class.java) {
            parameters.service.set(service)
            parameters.secretIds.set(entries.map { it.name!! } + errors.map { it.secretId!! })
        }
    }

    private fun Throwable.gradleCause(): GradleException? =
        generateSequence(this) { it.cause }.filterIsInstance<GradleException>().firstOrNull()
}
