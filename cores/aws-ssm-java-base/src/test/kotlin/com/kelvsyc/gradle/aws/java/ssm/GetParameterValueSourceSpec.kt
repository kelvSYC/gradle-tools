package com.kelvsyc.gradle.aws.java.ssm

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
import software.amazon.awssdk.services.ssm.SsmClient
import software.amazon.awssdk.services.ssm.model.GetParameterRequest
import software.amazon.awssdk.services.ssm.model.GetParameterResponse
import software.amazon.awssdk.services.ssm.model.Parameter
import software.amazon.awssdk.services.ssm.model.ParameterNotFoundException
import software.amazon.awssdk.services.ssm.model.ParameterVersionNotFoundException
import software.amazon.awssdk.services.ssm.model.SsmException

class GetParameterValueSourceSpec : FunSpec() {
    init {
        test("obtain - returns parameter value on success") {
            val project = ProjectBuilder.builder().build()
            val client = mockk<SsmClient>()
            MockSsmClientBuildService.mockClient = client
            val service = project.gradle.sharedServices.registerIfAbsent("ssm", MockSsmClientBuildService::class)
            val slot = slot<GetParameterRequest>()
            val parameter = mockk<Parameter>()
            every { parameter.value() } returns "param-value"
            val response = mockk<GetParameterResponse>()
            every { response.parameter() } returns parameter
            every { client.getParameter(capture(slot)) } returns response

            val provider = project.providers.of(GetParameterValueSource::class.java) {
                parameters.service.set(service)
                parameters.parameterName.set("/my/parameter")
                parameters.withDecryption.set(true)
            }
            val result = provider.get()

            result shouldBe "param-value"
            slot.captured.name() shouldBe "/my/parameter"
            slot.captured.withDecryption() shouldBe true
        }

        test("not found is absent") {
            providerFailingWith("/app/key", ParameterNotFoundException.builder().message("nope").build())
                .orNull.shouldBeNull()
        }

        test("missing version absent") {
            providerFailingWith("/app/key:7", ParameterVersionNotFoundException.builder().message("nope").build())
                .orNull.shouldBeNull()
        }

        test("access denied throws") {
            val denied = SsmException.builder()
                .message("denied")
                .awsErrorDetails(AwsErrorDetails.builder().errorCode("AccessDeniedException").build())
                .build()
            val provider = providerFailingWith("/app/key", denied)

            val error = shouldThrowAny { provider.get() }.gradleCause().shouldNotBeNull()
            error.message shouldContain "AWS SSM Parameter Store"
            error.message shouldContain "/app/key"
        }

        test("client error throws") {
            val provider = providerFailingWith("/app/key", SdkClientException.create("no credentials"))

            val error = shouldThrowAny { provider.get() }.gradleCause().shouldNotBeNull()
            error.message shouldContain "AWS SSM Parameter Store"
            error.message shouldContain "/app/key"
        }
    }

    private fun providerFailingWith(name: String, exception: Exception): Provider<String> {
        val project = ProjectBuilder.builder().build()
        val client = mockk<SsmClient>()
        MockSsmClientBuildService.mockClient = client
        val service = project.gradle.sharedServices.registerIfAbsent("ssm", MockSsmClientBuildService::class)
        every { client.getParameter(any<GetParameterRequest>()) } throws exception
        return project.providers.of(GetParameterValueSource::class.java) {
            parameters.service.set(service)
            parameters.parameterName.set(name)
        }
    }

    private fun Throwable.gradleCause(): GradleException? =
        generateSequence(this) { it.cause }.filterIsInstance<GradleException>().firstOrNull()
}
