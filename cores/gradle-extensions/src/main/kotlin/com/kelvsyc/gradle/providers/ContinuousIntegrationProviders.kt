package com.kelvsyc.gradle.providers

import org.gradle.api.provider.Provider
import org.gradle.api.provider.ProviderFactory
import javax.inject.Inject

/**
 * Analogue to [ProviderFactory], but for [Provider]s about continuous integration in general rather than one CI
 * platform (see [GitHubActionsProviders], [CircleCIProviders] and the others for those).
 *
 * Unlike those, it is not abstract (it is `open` only so that Gradle can decorate it): code without an
 * [ObjectFactory][org.gradle.api.model.ObjectFactory] constructs it from a [ProviderFactory] directly; with one, use
 * the `ObjectFactory.continuousIntegration` extension.
 */
open class ContinuousIntegrationProviders @Inject constructor(providers: ProviderFactory) {

    /**
     * Provides `true` if Gradle is running on a CI platform, read from environment variables when the value is
     * queried:
     *
     * - `CI` is set, non-empty and not `false` (in any case). Unlike the platform objects' `ci`, which is `true` only
     *   for `CI=true`, any other value counts, since some platforms set `CI` to `1` or to their own name.
     * - or a platform's own marker is set and non-empty: `TF_BUILD` (Azure Pipelines), `GITHUB_ACTIONS`, `GITLAB_CI`,
     *   `CIRCLECI`, `CODEBUILD_BUILD_ID` (AWS CodeBuild), `TEAMCITY_VERSION`, `BUILDKITE`, `TRAVIS` or
     *   `BITBUCKET_BUILD_NUMBER`.
     * - or `JENKINS_URL` and `BUILD_ID` are both set and non-empty (Jenkins sets both on every build; either alone is
     *   also set outside of builds, `JENKINS_URL` by agent setups and `BUILD_ID` by other tools).
     *
     * Google Cloud Build sets none of these by default; its build steps must pass `CI` explicitly.
     */
    val detected: Provider<Boolean> = (MARKERS + JENKINS + CI)
        .map { name -> providers.environmentVariable(name).map { mapOf(name to it) }.orElse(emptyMap()) }
        .reduce { a, b -> a.zip(b) { x, y -> x + y } }
        .map { variables -> isCi(variables) }

    private companion object {
        const val CI = "CI"
        val MARKERS = listOf(
            "TF_BUILD",
            "GITHUB_ACTIONS",
            "GITLAB_CI",
            "CIRCLECI",
            "CODEBUILD_BUILD_ID",
            "TEAMCITY_VERSION",
            "BUILDKITE",
            "TRAVIS",
            "BITBUCKET_BUILD_NUMBER",
        )
        val JENKINS = listOf("JENKINS_URL", "BUILD_ID")

        fun isCi(env: Map<String, String>): Boolean {
            val ci = env[CI]
            return (!ci.isNullOrEmpty() && !ci.equals("false", ignoreCase = true)) ||
                MARKERS.any { !env[it].isNullOrEmpty() } ||
                JENKINS.all { !env[it].isNullOrEmpty() }
        }
    }
}

