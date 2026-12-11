package com.kelvsyc.gradle.aws.java.ssm

import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.maps.shouldContain
import io.kotest.matchers.maps.shouldHaveSize
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain as stringShouldContain
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import java.util.stream.Stream
import org.gradle.api.GradleException
import org.gradle.kotlin.dsl.registerIfAbsent
import org.gradle.testfixtures.ProjectBuilder
import software.amazon.awssdk.services.ssm.SsmClient
import software.amazon.awssdk.services.ssm.model.GetParametersByPathRequest
import software.amazon.awssdk.services.ssm.model.GetParametersByPathResponse
import software.amazon.awssdk.services.ssm.model.Parameter
import software.amazon.awssdk.services.ssm.model.SsmException
import software.amazon.awssdk.services.ssm.paginators.GetParametersByPathIterable

class GetParametersByPathValueSourceSpec : FunSpec() {
    init {
        test("obtain - returns map of parameter names to values") {
            val project = ProjectBuilder.builder().build()
            val client = mockk<SsmClient>()
            MockSsmClientBuildService.mockClient = client
            val service = project.gradle.sharedServices.registerIfAbsent("ssm", MockSsmClientBuildService::class)
            val requestSlot = slot<GetParametersByPathRequest>()

            val param1 = mockk<Parameter>()
            every { param1.name() } returns "/app/one"
            every { param1.value() } returns "value-one"

            val param2 = mockk<Parameter>()
            every { param2.name() } returns "/app/two"
            every { param2.value() } returns "value-two"

            val response = mockk<GetParametersByPathResponse>()
            every { response.parameters() } returns listOf(param1, param2)

            val paginator = mockk<GetParametersByPathIterable>()
            every { paginator.stream() } returns Stream.of(response)

            every { client.getParametersByPathPaginator(capture(requestSlot)) } returns paginator

            val provider = project.providers.of(GetParametersByPathValueSource::class.java) {
                parameters.service.set(service)
                parameters.path.set("/app/")
                parameters.recursive.set(true)
                parameters.withDecryption.set(true)
            }
            val result = provider.get()

            result shouldHaveSize 2
            result shouldContain ("/app/one" to "value-one")
            result shouldContain ("/app/two" to "value-two")
            requestSlot.captured.path() shouldBe "/app/"
            requestSlot.captured.recursive() shouldBe true
            requestSlot.captured.withDecryption() shouldBe true
        }

        test("empty path is an empty map") {
            val project = ProjectBuilder.builder().build()
            val client = mockk<SsmClient>()
            MockSsmClientBuildService.mockClient = client
            val service = project.gradle.sharedServices.registerIfAbsent("ssm", MockSsmClientBuildService::class)
            val response = GetParametersByPathResponse.builder().parameters(emptyList()).build()
            val paginator = mockk<GetParametersByPathIterable>()
            every { paginator.stream() } returns Stream.of(response)
            every { client.getParametersByPathPaginator(any<GetParametersByPathRequest>()) } returns paginator

            val provider = project.providers.of(GetParametersByPathValueSource::class.java) {
                parameters.service.set(service)
                parameters.path.set("/empty/")
            }

            provider.get() shouldBe emptyMap()
        }

        test("request error throws") {
            val project = ProjectBuilder.builder().build()
            val client = mockk<SsmClient>()
            MockSsmClientBuildService.mockClient = client
            val service = project.gradle.sharedServices.registerIfAbsent("ssm", MockSsmClientBuildService::class)
            every { client.getParametersByPathPaginator(any<GetParametersByPathRequest>()) } throws
                SsmException.builder().message("denied").build()

            val provider = project.providers.of(GetParametersByPathValueSource::class.java) {
                parameters.service.set(service)
                parameters.path.set("/app/")
            }

            val error = shouldThrowAny { provider.get() }.gradleCause().shouldNotBeNull()
            error.message stringShouldContain "AWS SSM Parameter Store"
            error.message stringShouldContain "/app/"
        }
    }

    private fun Throwable.gradleCause(): GradleException? =
        generateSequence(this) { it.cause }.filterIsInstance<GradleException>().firstOrNull()
}
