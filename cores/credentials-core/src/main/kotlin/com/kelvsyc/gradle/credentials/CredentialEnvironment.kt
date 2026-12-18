package com.kelvsyc.gradle.credentials

import com.kelvsyc.gradle.providers.ContinuousIntegrationProviders
import org.gradle.api.GradleException
import org.gradle.api.provider.Provider
import org.gradle.api.provider.ProviderFactory

private const val CI_PROPERTY = "credentialChains.ci"

/**
 * Lazy predicates about the environment the build runs in, for [CredentialLinkSpec.onlyIf]. Each is read during
 * execution, when a chain's value is read.
 */
class CredentialEnvironment(providers: ProviderFactory) {
    /**
     * Whether the build runs on CI: the `credentialChains.ci` Gradle property (`true` or `false`, in any case) when set, else
     * [ContinuousIntegrationProviders.detected] from `gradle-extensions`. Any other value of the property fails the
     * build when the value is read.
     */
    val ci: Provider<Boolean> = providers.gradleProperty(CI_PROPERTY)
        .map { value ->
            value.lowercase().toBooleanStrictOrNull()
                ?: throw GradleException("Gradle property $CI_PROPERTY must be true or false, not '$value'")
        }
        .orElse(ContinuousIntegrationProviders(providers).detected)

    /** Whether the build runs on macOS. */
    val macOs: Provider<Boolean> = osNameStartsWith(providers, "Mac")

    /** Whether the build runs on Linux. */
    val linux: Provider<Boolean> = osNameStartsWith(providers, "Linux")

    /** Whether the build runs on Windows. */
    val windows: Provider<Boolean> = osNameStartsWith(providers, "Windows")

    private fun osNameStartsWith(providers: ProviderFactory, prefix: String): Provider<Boolean> =
        providers.systemProperty("os.name").map { it.startsWith(prefix) }.orElse(false)
}
