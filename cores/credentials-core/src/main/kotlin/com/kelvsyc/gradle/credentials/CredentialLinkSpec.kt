package com.kelvsyc.gradle.credentials

import org.gradle.api.provider.Provider

/**
 * Configures one link of a [CredentialChain].
 */
interface CredentialLinkSpec {
    /**
     * Uses the link only when [condition] is `true`. Repeatable: every condition must be `true`. Conditions are read
     * during execution, when the chain's value is read, on every build. A condition with no value counts as `false`.
     */
    fun onlyIf(condition: Provider<Boolean>)
}
