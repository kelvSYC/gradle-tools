package com.kelvsyc.gradle.onepassword

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import org.gradle.testkit.runner.TaskOutcome
import java.io.File

/**
 * Probe: configuration-cache round-trip of `OnePasswordService.Params`.
 *
 * A first invocation stores the configuration cache entry; a second reuses it.
 */
class BuildServiceConfigurationCacheSpec : FunSpec({
    test("OnePasswordService with no parameters survives config-cache round-trip") {
        val projectDir = IntegrationTestSupport.newProjectDir("onepassword-config-cache")
        File(projectDir, "settings.gradle.kts").writeText("")
        File(projectDir, "build.gradle.kts").writeText(
            """
            ${IntegrationTestSupport.buildscriptBlock()}

            import com.kelvsyc.gradle.onepassword.OnePasswordService
            import com.kelvsyc.gradle.onepassword.fixtures.OnePasswordServiceProbeTask

            val opService = gradle.sharedServices.registerIfAbsent("onePassword", OnePasswordService::class) {
                parameters {
                }
            }

            tasks.register<OnePasswordServiceProbeTask>("probe") {
                service.set(opService)
                usesService(opService)
            }
            """.trimIndent()
        )

        val first = IntegrationTestSupport.runProbe(projectDir, "probe", "--configuration-cache", "--stacktrace")
        first.shouldBeInstanceOf<ProbeOutcome.Succeeded>().result.task(":probe")?.outcome shouldBe TaskOutcome.SUCCESS

        val second = IntegrationTestSupport.runProbe(projectDir, "probe", "--configuration-cache", "--stacktrace")
        val result = second.shouldBeInstanceOf<ProbeOutcome.Succeeded>().result
        result.task(":probe")?.outcome shouldBe TaskOutcome.SUCCESS
        result.output shouldContain "Configuration cache entry reused"
    }
})
