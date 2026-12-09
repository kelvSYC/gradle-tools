package com.kelvsyc.gradle.aws.java.appconfig

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.gradle.kotlin.dsl.registerIfAbsent
import org.gradle.testfixtures.ProjectBuilder
import software.amazon.awssdk.core.SdkBytes
import software.amazon.awssdk.services.appconfigdata.AppConfigDataClient
import software.amazon.awssdk.services.appconfigdata.model.GetLatestConfigurationRequest
import software.amazon.awssdk.services.appconfigdata.model.GetLatestConfigurationResponse
import software.amazon.awssdk.services.appconfigdata.model.StartConfigurationSessionRequest
import software.amazon.awssdk.services.appconfigdata.model.StartConfigurationSessionResponse

class AppConfigDataClientBuildServiceSpec : FunSpec({
    fun response(content: String, next: String): GetLatestConfigurationResponse = GetLatestConfigurationResponse.builder()
        .configuration(SdkBytes.fromUtf8String(content))
        .nextPollConfigurationToken(next)
        .build()

    fun serviceWith(client: AppConfigDataClient, name: String): AppConfigDataClientBuildService {
        MockAppConfigDataClientBuildService.mockClient = client
        every { client.startConfigurationSession(any<StartConfigurationSessionRequest>()) } returns
            StartConfigurationSessionResponse.builder().initialConfigurationToken("token-1").build()
        return ProjectBuilder.builder().build().gradle.sharedServices
            .registerIfAbsent(name, MockAppConfigDataClientBuildService::class).get()
    }

    afterEach { MockAppConfigDataClientBuildService.mockClient = null }

    test("a repeat fetch of an unchanged configuration returns the last content") {
        val client = mockk<AppConfigDataClient>()
        every { client.getLatestConfiguration(any<GetLatestConfigurationRequest>()) } returnsMany listOf(
            response("config-data", "token-2"),
            response("", "token-3"),
        )
        val service = serviceWith(client, "unchanged")

        service.fetchConfiguration("app", "env", "profile")!!.toString(Charsets.UTF_8) shouldBe "config-data"
        service.fetchConfiguration("app", "env", "profile")!!.toString(Charsets.UTF_8) shouldBe "config-data"

        verify(exactly = 1) { client.startConfigurationSession(any<StartConfigurationSessionRequest>()) }
        verify { client.getLatestConfiguration(GetLatestConfigurationRequest.builder().configurationToken("token-2").build()) }
    }

    test("a repeat fetch of a changed configuration returns the new content") {
        val client = mockk<AppConfigDataClient>()
        every { client.getLatestConfiguration(any<GetLatestConfigurationRequest>()) } returnsMany listOf(
            response("v1", "token-2"),
            response("v2", "token-3"),
        )
        val service = serviceWith(client, "changed")

        service.fetchConfiguration("app", "env", "profile")!!.toString(Charsets.UTF_8) shouldBe "v1"
        service.fetchConfiguration("app", "env", "profile")!!.toString(Charsets.UTF_8) shouldBe "v2"
    }

    test("the last content is kept per configuration") {
        val client = mockk<AppConfigDataClient>()
        every { client.getLatestConfiguration(any<GetLatestConfigurationRequest>()) } returnsMany listOf(
            response("a-data", "token-2"),
            response("b-data", "token-3"),
            response("", "token-4"),
        )
        val service = serviceWith(client, "per-key")

        service.fetchConfiguration("app", "env", "a")!!.toString(Charsets.UTF_8) shouldBe "a-data"
        service.fetchConfiguration("app", "env", "b")!!.toString(Charsets.UTF_8) shouldBe "b-data"
        service.fetchConfiguration("app", "env", "a")!!.toString(Charsets.UTF_8) shouldBe "a-data"
    }
})
