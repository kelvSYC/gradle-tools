package com.kelvsyc.gradle.aws.java.secretsmanager

import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain as collectionShouldContain
import io.kotest.matchers.maps.shouldContain
import io.kotest.matchers.maps.shouldHaveSize
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain as stringShouldContain
import io.kotest.matchers.string.shouldNotContain
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import org.gradle.api.GradleException
import org.gradle.api.provider.Provider
import org.gradle.kotlin.dsl.registerIfAbsent
import org.gradle.testfixtures.ProjectBuilder
import software.amazon.awssdk.services.secretsmanager.SecretsManagerClient
import software.amazon.awssdk.services.secretsmanager.model.APIErrorType
import software.amazon.awssdk.services.secretsmanager.model.BatchGetSecretValueRequest
import software.amazon.awssdk.services.secretsmanager.model.BatchGetSecretValueResponse
import software.amazon.awssdk.services.secretsmanager.model.SecretValueEntry
import software.amazon.awssdk.services.secretsmanager.model.SecretsManagerException
import software.amazon.awssdk.services.secretsmanager.paginators.BatchGetSecretValueIterable
import java.util.stream.Stream

class SecretBatchValueSourceSpec : FunSpec() {
    init {
        test("obtain - returns map of secret names to values") {
            val project = ProjectBuilder.builder().build()
            val client = mockk<SecretsManagerClient>()
            MockSecretsManagerClientBuildService.mockClient = client
            val service = project.gradle.sharedServices.registerIfAbsent(
                "sm",
                MockSecretsManagerClientBuildService::class
            )
            val requestSlot = slot<BatchGetSecretValueRequest>()

            val entry1 = mockk<SecretValueEntry>()
            every { entry1.name() } returns "secret-one"
            every { entry1.secretString() } returns "value-one"

            val entry2 = mockk<SecretValueEntry>()
            every { entry2.name() } returns "secret-two"
            every { entry2.secretString() } returns "value-two"

            val response = mockk<BatchGetSecretValueResponse>()
            every { response.secretValues() } returns listOf(entry1, entry2)
            every { response.errors() } returns emptyList()

            val paginator = mockk<BatchGetSecretValueIterable>()
            every { paginator.stream() } returns Stream.of(response)

            every { client.batchGetSecretValuePaginator(capture(requestSlot)) } returns paginator

            val provider = project.providers.of(SecretBatchValueSource::class.java) {
                parameters.service.set(service)
                parameters.secretIds.set(setOf("secret-one", "secret-two"))
            }
            val result = provider.get()

            result shouldHaveSize 2
            result shouldContain ("secret-one" to "value-one")
            result shouldContain ("secret-two" to "value-two")
            requestSlot.captured.secretIdList() collectionShouldContain "secret-one"
            requestSlot.captured.secretIdList() collectionShouldContain "secret-two"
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

            val failure = shouldThrowAny { provider.get() }.gradleCause().shouldNotBeNull()
            failure.message stringShouldContain "bin"
        }

        test("empty batch is an empty map") {
            batchProvider(entries = emptyList(), errors = emptyList()).get() shouldBe emptyMap()
        }

        test("request error throws") {
            val project = ProjectBuilder.builder().build()
            val client = mockk<SecretsManagerClient>()
            MockSecretsManagerClientBuildService.mockClient = client
            val service = project.gradle.sharedServices.registerIfAbsent("sm", MockSecretsManagerClientBuildService::class)
            every { client.batchGetSecretValuePaginator(any<BatchGetSecretValueRequest>()) } throws
                SecretsManagerException.builder().message("throttled").build()

            val provider = project.providers.of(SecretBatchValueSource::class.java) {
                parameters.service.set(service)
                parameters.secretIds.set(setOf("one"))
            }

            shouldThrowAny { provider.get() }.gradleCause().shouldNotBeNull().message stringShouldContain "one"
        }
    }

    private fun entry(name: String, value: String?): SecretValueEntry =
        SecretValueEntry.builder().name(name).secretString(value).build()

    private fun error(secretId: String, code: String): APIErrorType =
        APIErrorType.builder().secretId(secretId).errorCode(code).message("failed").build()

    private fun batchProvider(entries: List<SecretValueEntry>, errors: List<APIErrorType>): Provider<Map<String, String>> {
        val project = ProjectBuilder.builder().build()
        val client = mockk<SecretsManagerClient>()
        MockSecretsManagerClientBuildService.mockClient = client
        val service = project.gradle.sharedServices.registerIfAbsent("sm", MockSecretsManagerClientBuildService::class)
        val response = BatchGetSecretValueResponse.builder().secretValues(entries).errors(errors).build()
        val paginator = mockk<BatchGetSecretValueIterable>()
        every { paginator.stream() } returns Stream.of(response)
        every { client.batchGetSecretValuePaginator(any<BatchGetSecretValueRequest>()) } returns paginator
        return project.providers.of(SecretBatchValueSource::class.java) {
            parameters.service.set(service)
            parameters.secretIds.set(entries.map { it.name() } + errors.map { it.secretId() })
        }
    }

    private fun Throwable.gradleCause(): GradleException? =
        generateSequence(this) { it.cause }.filterIsInstance<GradleException>().firstOrNull()
}
