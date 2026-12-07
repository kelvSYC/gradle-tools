package com.kelvsyc.gradle.clients

/**
 * Marks creating a [CredentialReference.Literal] by hand, which stores the credential in the configuration cache in
 * plaintext when it is done during configuration.
 *
 * A lazily computed secret (a value source reading a secret store, a Gradle property) reaches a credential parameter
 * through [asCredentialReference], which needs no opt-in and keeps the value out of the configuration cache. Opt in
 * only where a stored credential is acceptable, such as tests and local, throwaway setups: with
 * `@OptIn(StoredCredential::class)` on a declaration, `@file:OptIn(StoredCredential::class)` at the top of a file
 * (build scripts included), or for a whole module in its Kotlin compiler options. See
 * [Sensitive values](https://github.com/kelvSYC/gradle-tools/blob/main/docs/sensitive-values.md).
 */
@RequiresOptIn(
    message = "A CredentialReference.Literal created during configuration is stored in the configuration cache in " +
        "plaintext. Bridge a lazy provider with asCredentialReference() instead, or opt in with " +
        "@OptIn(StoredCredential::class).",
    level = RequiresOptIn.Level.WARNING,
)
@Retention(AnnotationRetention.BINARY)
@Target(AnnotationTarget.CONSTRUCTOR)
annotation class StoredCredential

