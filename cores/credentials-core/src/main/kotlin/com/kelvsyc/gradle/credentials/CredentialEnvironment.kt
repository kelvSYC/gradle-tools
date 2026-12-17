package com.kelvsyc.gradle.credentials

import org.gradle.api.provider.Provider
import org.gradle.api.provider.ProviderFactory

/** Environment variables whose presence (set and non-empty) marks a CI build, besides `CI` itself. */
private val CI_MARKERS = listOf(
    "TF_BUILD",
    "GITHUB_ACTIONS",
    "GITLAB_CI",
    "BUILDKITE",
    "CIRCLECI",
    "TRAVIS",
    "JENKINS_URL",
    "TEAMCITY_VERSION",
    "BITBUCKET_BUILD_NUMBER",
)

private const val CI = "CI"

/**
 * Whether the environment [env] (variable name to value, `null` when unset) is a CI build: `CI` is set, non-empty and
 * not `false` (in any case), or one of `TF_BUILD`, `GITHUB_ACTIONS`, `GITLAB_CI`, `BUILDKITE`, `CIRCLECI`, `TRAVIS`,
 * `JENKINS_URL`, `TEAMCITY_VERSION` or `BITBUCKET_BUILD_NUMBER` is set and non-empty.
 *
 * This is the one definition of CI detection; [CredentialEnvironment.ci] and the store cores' guards use it.
 */
fun isCi(env: (String) -> String?): Boolean {
    val ci = env(CI)
    return (!ci.isNullOrEmpty() && !ci.equals("false", ignoreCase = true)) ||
        CI_MARKERS.any { !env(it).isNullOrEmpty() }
}

/**
 * Lazy predicates about the environment the build runs in, for [CredentialLinkSpec.onlyIf]. Each is read during
 * execution, when a chain's value is read.
 */
class CredentialEnvironment(providers: ProviderFactory) {
    /** Whether the build runs on CI, by [isCi]. */
    val ci: Provider<Boolean> = (CI_MARKERS + CI)
        .map { name -> providers.environmentVariable(name).map { mapOf(name to it) }.orElse(emptyMap()) }
        .reduce { a, b -> a.zip(b) { x, y -> x + y } }
        .map { variables -> isCi(variables::get) }

    /** Whether the build runs on macOS. */
    val macOs: Provider<Boolean> = osNameStartsWith(providers, "Mac")

    /** Whether the build runs on Linux. */
    val linux: Provider<Boolean> = osNameStartsWith(providers, "Linux")

    /** Whether the build runs on Windows. */
    val windows: Provider<Boolean> = osNameStartsWith(providers, "Windows")

    private fun osNameStartsWith(providers: ProviderFactory, prefix: String): Provider<Boolean> =
        providers.systemProperty("os.name").map { it.startsWith(prefix) }.orElse(false)
}
