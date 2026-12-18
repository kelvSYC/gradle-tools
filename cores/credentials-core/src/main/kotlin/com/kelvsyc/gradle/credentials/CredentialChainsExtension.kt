package com.kelvsyc.gradle.credentials

import org.gradle.api.Action
import org.gradle.api.NamedDomainObjectContainer
import org.gradle.api.NamedDomainObjectProvider
import org.gradle.api.model.ObjectFactory
import org.gradle.api.provider.Provider
import org.gradle.api.provider.ProviderFactory
import javax.inject.Inject

/**
 * The `credentialChains { }` extension: named [CredentialChain]s. `abstract` only so that Gradle can instantiate it, not to
 * be extended.
 *
 * ```kotlin
 * val publishToken = credentialChains.register("publishToken") {
 *     from(onePassword.source("op://Build/Publishing/token"))
 *     from(credentialChains.environmentVariable("PUBLISH_TOKEN"))
 * }
 * ```
 */
abstract class CredentialChainsExtension @Inject constructor(
    private val objects: ObjectFactory,
    private val providers: ProviderFactory,
) {
    /** Every declared chain. */
    val chains: NamedDomainObjectContainer<CredentialChain> = objects.domainObjectContainer(CredentialChain::class.java)

    /** Declares the chain [name], configured by [configure]. */
    fun register(name: String, configure: Action<in CredentialChain>): NamedDomainObjectProvider<CredentialChain> =
        chains.register(name, configure)

    /** Lazy predicates about the environment, for [CredentialLinkSpec.onlyIf]. */
    val environment: CredentialEnvironment = CredentialEnvironment(providers)

    /** A link to the environment variable [name]; it always applies, and an unset or empty variable is not found. */
    fun environmentVariable(name: String): CredentialLink =
        plain("environment variable $name", providers.environmentVariable(name))

    /** A link to the system property [name]; it always applies, and an unset or empty property is not found. */
    fun systemProperty(name: String): CredentialLink = plain("system property $name", providers.systemProperty(name))

    /** A link to the Gradle property [name]; it always applies, and an unset or empty property is not found. */
    fun gradleProperty(name: String): CredentialLink = plain("Gradle property $name", providers.gradleProperty(name))

    private fun plain(description: String, value: Provider<String>): CredentialLink =
        CredentialLink(description, value.filter { it.isNotEmpty() }, objects.property(String::class.java))
}
