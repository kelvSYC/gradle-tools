package com.kelvsyc.gradle.credentials

import org.gradle.api.provider.Provider

/**
 * One place a credential may come from, as a link of a [CredentialChain].
 *
 * A link answers two questions, both lazily, when the chain's value is read during execution:
 *
 * - [notApplicable]: whether the link applies here at all. Present, with a secret-free reason (such as
 *   `AWS_ACCESS_KEY_ID is not set`), when it does not; absent when it does. A link that always applies passes an
 *   absent provider. It is evaluated without reading the credential, and may fail the build when the link is set up
 *   wrongly.
 * - [value]: the credential, following the read contract of
 *   [Secret stores](https://github.com/kelvSYC/gradle-tools/blob/main/docs/secret-stores.md): present when found,
 *   absent when the store says it does not exist, a failure for anything else.
 *
 * Links are immutable; one link may be added to several chains.
 *
 * @property description Human-readable, secret-free description used in diagnostics.
 * @property value The credential.
 * @property notApplicable The reason the link does not apply here, absent when it applies.
 */
class CredentialLink(
    val description: String,
    val value: Provider<String>,
    val notApplicable: Provider<String>,
)
