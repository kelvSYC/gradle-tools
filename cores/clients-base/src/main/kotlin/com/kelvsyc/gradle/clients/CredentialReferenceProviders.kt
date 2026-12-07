package com.kelvsyc.gradle.clients

import org.gradle.api.provider.Provider

/**
 * Bridges a lazily computed secret into a `Property<CredentialReference>` parameter, as a [CredentialReference.Literal]
 * computed when the parameter is first read.
 *
 * This is how a secret that is not in an environment variable or system property reaches a credential parameter: a
 * value source reading a secret store (AWS Secrets Manager, Azure Key Vault, Google Secret Manager), or Gradle
 * credentials (`providers.credentials(PasswordCredentials::class, "name").map { it.password!! }`):
 *
 * ```kotlin
 * parameters.tokenRef.set(secretValueSource.asCredentialReference())
 * ```
 *
 * ## Configuration cache and sensitive values
 *
 * The result is a provider, so the secret stays out of the configuration cache as long as the receiver is lazy: Gradle
 * computes it during execution, when the build service first reads the parameter, and again on every build that
 * reuses the cache entry. Reading the receiver during configuration (`get()`, `orNull`) stores the secret. See
 * [Sensitive values](https://github.com/kelvSYC/gradle-tools/blob/main/docs/sensitive-values.md).
 *
 * @return a provider of a [CredentialReference.Literal] holding the receiver's value, absent when the receiver is.
 */
@OptIn(StoredCredential::class)
fun Provider<String>.asCredentialReference(): Provider<CredentialReference> =
    map { CredentialReference.Literal(it) }

