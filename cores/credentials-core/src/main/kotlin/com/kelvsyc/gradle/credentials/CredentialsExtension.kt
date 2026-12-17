package com.kelvsyc.gradle.credentials

import org.gradle.api.Action
import org.gradle.api.NamedDomainObjectContainer
import org.gradle.api.NamedDomainObjectProvider
import org.gradle.api.model.ObjectFactory
import javax.inject.Inject

/**
 * The `credentials { }` extension: named [CredentialChain]s.
 *
 * ```kotlin
 * val publishToken = credentials.register("publishToken") {
 *     from(onePassword.source("op://Build/Publishing/token"))
 *     from(credentials.environmentVariable("PUBLISH_TOKEN"))
 * }
 * ```
 */
abstract class CredentialsExtension @Inject constructor(objects: ObjectFactory) {
    /** Every declared chain. */
    val chains: NamedDomainObjectContainer<CredentialChain> = objects.domainObjectContainer(CredentialChain::class.java)

    /** Declares the chain [name], configured by [configure]. */
    fun register(name: String, configure: Action<in CredentialChain>): NamedDomainObjectProvider<CredentialChain> =
        chains.register(name, configure)
}
