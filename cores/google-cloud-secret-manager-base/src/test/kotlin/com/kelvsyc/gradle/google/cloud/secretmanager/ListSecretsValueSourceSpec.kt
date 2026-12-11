package com.kelvsyc.gradle.google.cloud.secretmanager

import com.google.api.gax.rpc.ApiException
import com.google.api.gax.rpc.StatusCode
import com.google.cloud.secretmanager.v1.ListSecretsRequest
import com.google.cloud.secretmanager.v1.Secret
import com.google.cloud.secretmanager.v1.SecretManagerServiceClient
import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.core.spec.style.FunSpec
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

class ListSecretsValueSourceSpec : FunSpec() {
    init {
        test("obtain - returns secret resource names from paginated response") {
            val project = ProjectBuilder.builder().build()
            val client = mockk<SecretManagerServiceClient>()
            MockSecretManagerServiceClientBuildService.mockClient = client
            val service = project.gradle.sharedServices.registerIfAbsent("sm", MockSecretManagerServiceClientBuildService::class)

            val secrets = listOf(
                Secret.newBuilder().setName("projects/my-project/secrets/alpha").build(),
                Secret.newBuilder().setName("projects/my-project/secrets/bravo").build(),
            )
            val paged = mockk<SecretManagerServiceClient.ListSecretsPagedResponse>()
            every { paged.iterateAll() } returns secrets

            val slot = slot<ListSecretsRequest>()
            every { client.listSecrets(capture(slot)) } returns paged

            val provider = project.providers.of(ListSecretsValueSource::class.java) {
                parameters.service.set(service)
                parameters.projectId.set("my-project")
            }

            provider.get() shouldBe listOf(
                "projects/my-project/secrets/alpha",
                "projects/my-project/secrets/bravo",
            )
            slot.captured.parent shouldBe "projects/my-project"
        }

        test("empty project is an empty list") {
            val provider = listProvider {
                val paged = mockk<SecretManagerServiceClient.ListSecretsPagedResponse>()
                every { paged.iterateAll() } returns emptyList()
                every { it.listSecrets(any<ListSecretsRequest>()) } returns paged
            }

            provider.get() shouldBe emptyList()
        }

        test("missing credentials throws") {
            MockSecretManagerServiceClientBuildService.createFailure = IOException("Your default credentials were not found")
            try {
                val provider = listProvider { }

                val error = shouldThrowAny { provider.get() }.gradleCause().shouldNotBeNull()
                error.message shouldContain "Google Secret Manager"
                error.message shouldContain "my-project"
            } finally {
                MockSecretManagerServiceClientBuildService.createFailure = null
            }
        }

        test("request error throws") {
            val denied = ApiException(
                null,
                object : StatusCode {
                    override fun getCode(): StatusCode.Code = StatusCode.Code.PERMISSION_DENIED
                    override fun getTransportCode(): Any = getCode()
                },
                false,
            )
            val provider = listProvider { every { it.listSecrets(any<ListSecretsRequest>()) } throws denied }

            val error = shouldThrowAny { provider.get() }.gradleCause().shouldNotBeNull()
            error.message shouldContain "Google Secret Manager"
            error.message shouldContain "my-project"
        }
    }

    private fun listProvider(stub: (SecretManagerServiceClient) -> Unit): Provider<List<String>> {
        val project = ProjectBuilder.builder().build()
        val client = mockk<SecretManagerServiceClient>()
        stub(client)
        MockSecretManagerServiceClientBuildService.mockClient = client
        val service = project.gradle.sharedServices.registerIfAbsent("sm", MockSecretManagerServiceClientBuildService::class)
        return project.providers.of(ListSecretsValueSource::class.java) {
            parameters.service.set(service)
            parameters.projectId.set("my-project")
        }
    }

    private fun Throwable.gradleCause(): GradleException? =
        generateSequence(this) { it.cause }.filterIsInstance<GradleException>().firstOrNull()
}
