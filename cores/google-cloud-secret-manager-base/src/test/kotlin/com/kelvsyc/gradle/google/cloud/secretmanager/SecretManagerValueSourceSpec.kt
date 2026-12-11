package com.kelvsyc.gradle.google.cloud.secretmanager

import com.google.api.gax.rpc.ApiException
import com.google.api.gax.rpc.StatusCode
import com.google.cloud.secretmanager.v1.AccessSecretVersionRequest
import com.google.cloud.secretmanager.v1.AccessSecretVersionResponse
import com.google.cloud.secretmanager.v1.SecretManagerServiceClient
import com.google.cloud.secretmanager.v1.SecretPayload
import com.google.cloud.secretmanager.v1.SecretVersionName
import com.google.protobuf.ByteString
import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.mockk.MockKStubScope
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import org.gradle.api.GradleException
import org.gradle.api.provider.Provider
import org.gradle.kotlin.dsl.registerIfAbsent
import org.gradle.testfixtures.ProjectBuilder
import java.io.IOException

class SecretManagerValueSourceSpec : FunSpec() {
    init {
        test("obtain - returns secret string on success") {
            val project = ProjectBuilder.builder().build()
            val client = mockk<SecretManagerServiceClient>()
            MockSecretManagerServiceClientBuildService.mockClient = client
            val service = project.gradle.sharedServices.registerIfAbsent("sm", MockSecretManagerServiceClientBuildService::class)

            val slot = slot<AccessSecretVersionRequest>()
            val response = mockk<AccessSecretVersionResponse>()
            val payload = mockk<SecretPayload>()
            every { response.payload } returns payload
            every { payload.data } returns ByteString.copyFromUtf8("super-secret")
            every { client.accessSecretVersion(capture(slot)) } returns response

            val provider = project.providers.of(SecretManagerValueSource::class.java) {
                parameters.service.set(service)
                parameters.projectId.set("my-project")
                parameters.secretId.set("my-secret")
                parameters.versionId.set("1")
            }
            val result = provider.get()

            result shouldBe "super-secret"
            slot.captured.name shouldBe SecretVersionName.of("my-project", "my-secret", "1").toString()
        }

        test("obtain - uses 'latest' version when versionId not set") {
            val project = ProjectBuilder.builder().build()
            val client = mockk<SecretManagerServiceClient>()
            MockSecretManagerServiceClientBuildService.mockClient = client
            val service = project.gradle.sharedServices.registerIfAbsent("sm", MockSecretManagerServiceClientBuildService::class)

            val slot = slot<AccessSecretVersionRequest>()
            val response = mockk<AccessSecretVersionResponse>()
            val payload = mockk<SecretPayload>()
            every { response.payload } returns payload
            every { payload.data } returns ByteString.copyFromUtf8("secret-value")
            every { client.accessSecretVersion(capture(slot)) } returns response

            val provider = project.providers.of(SecretManagerValueSource::class.java) {
                parameters.service.set(service)
                parameters.projectId.set("my-project")
                parameters.secretId.set("my-secret")
            }
            provider.get()

            slot.captured.name shouldBe SecretVersionName.of("my-project", "my-secret", "latest").toString()
        }

        test("not found is absent") {
            providerOf(null) { throws(apiException(StatusCode.Code.NOT_FOUND)) }.orNull.shouldBeNull()
        }

        test("missing version absent") {
            providerOf("7") { throws(apiException(StatusCode.Code.NOT_FOUND)) }.orNull.shouldBeNull()
        }

        test("access denied throws") {
            val provider = providerOf(null) { throws(apiException(StatusCode.Code.PERMISSION_DENIED)) }

            val error = shouldThrowAny { provider.get() }.gradleCause().shouldNotBeNull()
            error.message shouldContain "Google Secret Manager"
            error.message shouldContain "my-secret"
        }

        test("disabled version throws") {
            val provider = providerOf("3") { throws(apiException(StatusCode.Code.FAILED_PRECONDITION)) }

            shouldThrowAny { provider.get() }.gradleCause().shouldNotBeNull().message shouldContain "my-secret"
        }

        test("missing credentials throws") {
            MockSecretManagerServiceClientBuildService.createFailure = IOException("Your default credentials were not found")
            try {
                val provider = providerOf(null) { returns(AccessSecretVersionResponse.getDefaultInstance()) }

                val error = shouldThrowAny { provider.get() }.gradleCause().shouldNotBeNull()
                error.message shouldContain "Google Secret Manager"
                error.message shouldContain "my-secret"
            } finally {
                MockSecretManagerServiceClientBuildService.createFailure = null
            }
        }

        test("invalid UTF-8 throws") {
            val payload = SecretPayload.newBuilder().setData(ByteString.copyFrom(byteArrayOf(0xC3.toByte(), 0x28))).build()
            val provider = providerOf(null) {
                returns(AccessSecretVersionResponse.newBuilder().setPayload(payload).build())
            }

            val error = shouldThrowAny { provider.get() }.gradleCause().shouldNotBeNull()
            error.message shouldContain "UTF-8"
            error.message shouldContain "my-secret"
        }
    }

    private fun apiException(code: StatusCode.Code): ApiException = ApiException(null, status(code), false)

    private fun status(code: StatusCode.Code): StatusCode = object : StatusCode {
        override fun getCode(): StatusCode.Code = code
        override fun getTransportCode(): Any = code
    }

    private fun providerOf(
        versionId: String?,
        answer: MockKStubScope<AccessSecretVersionResponse, AccessSecretVersionResponse>.() -> Unit,
    ): Provider<String> {
        val project = ProjectBuilder.builder().build()
        val client = mockk<SecretManagerServiceClient>()
        MockSecretManagerServiceClientBuildService.mockClient = client
        val service = project.gradle.sharedServices.registerIfAbsent("sm", MockSecretManagerServiceClientBuildService::class)
        every { client.accessSecretVersion(any<AccessSecretVersionRequest>()) }.answer()
        return project.providers.of(SecretManagerValueSource::class.java) {
            parameters.service.set(service)
            parameters.projectId.set("my-project")
            parameters.secretId.set("my-secret")
            versionId?.let { parameters.versionId.set(it) }
        }
    }

    private fun Throwable.gradleCause(): GradleException? =
        generateSequence(this) { it.cause }.filterIsInstance<GradleException>().firstOrNull()
}
