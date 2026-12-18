package com.kelvsyc.gradle.onepassword

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.string.shouldContain
import org.gradle.testkit.runner.BuildResult
import org.gradle.testkit.runner.GradleRunner
import java.io.File

class OnePasswordChainSpec : FunSpec({
    test("a 1Password link wins in desktop mode off CI, and is read again on reuse") {
        val projectDir = writeChainBuild()

        run(projectDir, ci = false).output shouldContain "token=value-of:op://v/i/f#1"
        val second = run(projectDir, ci = false)
        second.output shouldContain "Configuration cache entry reused"
        second.output shouldContain "token=value-of:op://v/i/f#2"
    }

    test("in desktop mode on CI the chain skips the 1Password link without running op") {
        val projectDir = writeChainBuild()

        run(projectDir, ci = true).output shouldContain "token=from-file"
        File(projectDir, "op-calls.log").exists().shouldBeFalse()
    }

    test("credentialChains.ci=true makes desktop mode skip off CI, without running op") {
        val projectDir = writeChainBuild()

        run(projectDir, ci = false, "-PcredentialChains.ci=true").output shouldContain "token=from-file"
        File(projectDir, "op-calls.log").exists().shouldBeFalse()
    }
})

private val ciVariables = setOf(
    "CI", "TF_BUILD", "GITHUB_ACTIONS", "GITLAB_CI", "BUILDKITE", "CIRCLECI", "TRAVIS", "JENKINS_URL", "BUILD_ID",
    "TEAMCITY_VERSION", "BITBUCKET_BUILD_NUMBER", "CODEBUILD_BUILD_ID", "OP_SERVICE_ACCOUNT_TOKEN", "OP_CONNECT_HOST", "OP_CONNECT_TOKEN",
)

private fun run(projectDir: File, ci: Boolean, vararg arguments: String): BuildResult = GradleRunner.create()
    .withProjectDir(projectDir)
    .withEnvironment(System.getenv().filterKeys { it !in ciVariables } + if (ci) mapOf("CI" to "true") else emptyMap())
    .withArguments(listOf("show", "--configuration-cache", "--stacktrace") + arguments)
    .forwardOutput()
    .build()

private fun writeChainBuild(): File {
    val projectDir = IntegrationTestSupport.newProjectDir("onepassword-chain")
    val op = IntegrationTestSupport.fakeOp(projectDir)
    File(projectDir, "fallback.txt").writeText("from-file")
    File(projectDir, "settings.gradle.kts").writeText("")
    File(projectDir, "build.gradle.kts").writeText(
        """
        ${IntegrationTestSupport.buildscriptBlock()}

        import com.kelvsyc.gradle.credentials.CredentialChainsExtension
        import com.kelvsyc.gradle.onepassword.OnePasswordExtension
        import com.kelvsyc.gradle.onepassword.fixtures.PrintValuesTask
        import com.kelvsyc.gradle.plugins.CredentialsPlugin
        import com.kelvsyc.gradle.plugins.OnePasswordCliPlugin

        apply<OnePasswordCliPlugin>()
        apply<CredentialsPlugin>()
        val onePassword = the<OnePasswordExtension>()
        val credentialChains = the<CredentialChainsExtension>()
        onePassword.opCommand.set("${op.path}")

        val token = credentialChains.register("token") {
            from(onePassword.source("op://v/i/f"))
            from("file", providers.fileContents(layout.projectDirectory.file("fallback.txt")).asText)
        }

        tasks.register<PrintValuesTask>("show") { values.put("token", token.flatMap { it.value }) }
        """.trimIndent()
    )
    return projectDir
}
