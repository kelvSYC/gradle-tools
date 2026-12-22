package com.kelvsyc.gradle.aws.java.secretsmanager

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.string.shouldContain
import org.gradle.testkit.runner.BuildResult
import org.gradle.testkit.runner.GradleRunner
import java.io.File

class SecretsManagerChainSpec : FunSpec({
    test("a link whose static credentials are unset is skipped, also when the cache entry is reused") {
        val dir = chainProject("staticCredentials()")

        run(dir).output shouldContain "VALUE=from-property"
        val second = run(dir)
        second.output shouldContain "Configuration cache entry reused"
        second.output shouldContain "VALUE=from-property"
    }

    test("a link whose service has no credential source fails the build") {
        val dir = chainProject("")

        run(dir, fails = true).output shouldContain "no credential source"
    }
})

private fun run(dir: File, fails: Boolean = false): BuildResult {
    val runner = GradleRunner.create()
        .withProjectDir(dir)
        .withEnvironment(System.getenv().filterKeys { !it.startsWith("AWS_") })
        .withArguments("print", "-Pfallback=from-property", "--configuration-cache", "--stacktrace")
        .forwardOutput()
    return if (fails) runner.buildAndFail() else runner.build()
}

private fun chainProject(credentials: String): File {
    val dir = IntegrationTestSupport.newProjectDir("secrets-manager-chain")
    File(dir, "settings.gradle.kts").writeText("")
    File(dir, "build.gradle.kts").writeText(
        """
        ${IntegrationTestSupport.buildscriptBlock()}

        import com.kelvsyc.gradle.aws.java.staticCredentials
        import com.kelvsyc.gradle.aws.java.secretsmanager.SecretsManagerClientBuildService
        import com.kelvsyc.gradle.aws.java.secretsmanager.secretsManagerLink
        import com.kelvsyc.gradle.credentials.CredentialChainsExtension

        apply(plugin = "com.kelvsyc.gradle.credentials-core")
        val chains = extensions.getByType(CredentialChainsExtension::class.java)

        val sm = gradle.sharedServices.registerIfAbsent("sm", SecretsManagerClientBuildService::class.java) {
            parameters.regionId.set("us-east-1")
            parameters.apply { $credentials }
        }

        val token = chains.register("token") {
            from(providers.secretsManagerLink(sm, "publish/token"))
            from(chains.gradleProperty("fallback"))
        }

        abstract class PrintValue : DefaultTask() {
            @get:Internal abstract val value: Property<String>

            @TaskAction fun print() = println("VALUE=" + value.get())
        }

        tasks.register<PrintValue>("print") { value.set(token.flatMap { it.value }) }
        """.trimIndent(),
    )
    return dir
}
