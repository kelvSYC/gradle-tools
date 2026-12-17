package com.kelvsyc.gradle.aws.kotlin.ssm

import aws.sdk.kotlin.services.ssm.SsmClient
import aws.sdk.kotlin.services.ssm.model.GetParameterRequest
import aws.sdk.kotlin.services.ssm.model.GetParameterResponse
import aws.sdk.kotlin.services.ssm.model.Parameter
import aws.sdk.kotlin.services.ssm.model.ParameterNotFound
import aws.sdk.kotlin.services.ssm.model.ParameterVersionNotFound
import aws.sdk.kotlin.services.ssm.model.SsmException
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

class GetParameterValueSourceSpec : FunSpec() {
    init {
        test("obtain - returns parameter value on success") {
            val project = ProjectBuilder.builder().build()
            val client = mockk<SsmClient>()
            MockSsmClientBuildService.mockClient = client
            val service = project.gradle.sharedServices.registerIfAbsent("ssm", MockSsmClientBuildService::class)
            val slot = slot<GetParameterRequest>()
            coEvery { client.getParameter(capture(slot)) } returns GetParameterResponse {
                parameter = Parameter {
                    name = "/my/parameter"
                    value = "param-value"
                }
            }

            val provider = project.providers.of(GetParameterValueSource::class.java) {
                parameters.service.set(service)
                parameters.parameterName.set("/my/parameter")
                parameters.withDecryption.set(true)
            }
            val result = provider.get()

            result shouldBe "param-value"
            slot.captured.name shouldBe "/my/parameter"
            slot.captured.withDecryption shouldBe true
        }

        test("not found is absent") {
            providerFailingWith("/app/key", ParameterNotFound { message = "nope" }).orNull.shouldBeNull()
        }

        test("missing version absent") {
            providerFailingWith("/app/key:7", ParameterVersionNotFound { message = "nope" }).orNull.shouldBeNull()
        }

        test("access denied throws") {
            val provider = providerFailingWith("/app/key", SsmException("denied"))

            val error = shouldThrowAny { provider.get() }.gradleCause().shouldNotBeNull()
            error.message shouldContain "AWS SSM Parameter Store"
            error.message shouldContain "/app/key"
        }

        test("client error throws") {
            val provider = providerFailingWith("/app/key", ClientException("no credentials"))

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
        coEvery { client.getParameter(any<GetParameterRequest>()) } throws exception
        return project.providers.of(GetParameterValueSource::class.java) {
            parameters.service.set(service)
            parameters.parameterName.set(name)
        }
    }

    private fun Throwable.gradleCause(): GradleException? =
        generateSequence(this) { it.cause }.filterIsInstance<GradleException>().firstOrNull()
}
