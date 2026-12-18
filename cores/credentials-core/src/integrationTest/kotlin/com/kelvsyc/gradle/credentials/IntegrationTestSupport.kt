package com.kelvsyc.gradle.credentials

import org.gradle.testkit.runner.BuildResult
import org.gradle.testkit.runner.GradleRunner
import java.io.File
import kotlin.io.path.createTempDirectory

/**
 * Utilities shared by the integration-test specs in this module.
 *
 * The convention plugin `com.kelvsyc.internal.gradle-tools.gradle-integration-test` exposes the host component's runtime
 * classpath (plus the `integrationTest` source set output) via the `integration-test.host-classpath` system
 * property; [buildscriptBlock] puts it on the generated project's build script classpath.
 */
internal object IntegrationTestSupport {
    private val ciVariables = setOf(
        "CI", "TF_BUILD", "GITHUB_ACTIONS", "GITLAB_CI", "BUILDKITE", "CIRCLECI", "TRAVIS", "JENKINS_URL", "BUILD_ID",
        "TEAMCITY_VERSION", "BITBUCKET_BUILD_NUMBER", "CODEBUILD_BUILD_ID",
    )

    private val hostClasspath: List<String>
        get() = requireNotNull(System.getProperty("integration-test.host-classpath")) {
            "integration-test.host-classpath system property not set; convention plugin not applied?"
        }.split(File.pathSeparator)

    fun buildscriptBlock(): String {
        val entries = hostClasspath.joinToString(",\n            ") { "\"" + it.replace("\\", "\\\\") + "\"" }
        return """
            buildscript {
                dependencies {
                    classpath(files(
                        $entries
                    ))
                }
            }
        """.trimIndent()
    }

    fun newProjectDir(prefix: String): File = createTempDirectory(prefix).toFile().apply { deleteOnExit() }

    /** The test's environment without any CI marker, plus [extra]. */
    fun environment(vararg extra: Pair<String, String>): Map<String, String> =
        System.getenv().filterKeys { it !in ciVariables } + extra

    fun run(
        projectDir: File,
        environment: Map<String, String>,
        fails: Boolean = false,
        arguments: List<String> = emptyList(),
    ): BuildResult {
        val runner = GradleRunner.create()
            .withProjectDir(projectDir)
            .withEnvironment(environment)
            .withArguments(listOf("print", "--configuration-cache", "--stacktrace") + arguments)
            .forwardOutput()
        return if (fails) runner.buildAndFail() else runner.build()
    }
}
