package com.kelvsyc.gradle.clients

/**
 * A reference to where a build service credential can be found at execution time.
 *
 * ## Why this type exists
 *
 * A credential held in a `Property<String>` on [BuildServiceParameters][org.gradle.api.services.BuildServiceParameters]
 * is safe only if it is wired lazily: a provider such as
 * [ProviderFactory.environmentVariable][org.gradle.api.provider.ProviderFactory.environmentVariable] is resolved when
 * first needed, during execution, and is not stored in the configuration cache. The parameter type cannot tell that
 * apart from an eager value, though: `set(System.getenv("TOKEN"))`, a provider's `get()` during configuration, or a
 * literal string all resolve the secret during configuration, and the configuration cache then stores it in plaintext
 * in `.gradle/configuration-cache/`. Nothing flags the mistake.
 *
 * A [CredentialReference] makes the safe path the only one: it holds only the *name* of an environment variable or JVM
 * system property, never the value, and the build service resolves it inside `createClient()`. Only that name is
 * stored in the configuration cache. The one way to store a secret is to ask for it explicitly with [Literal].
 *
 * It can only name an environment variable or system property. A secret held in a secret store (AWS Secrets Manager,
 * Azure Key Vault, Google Secret Manager) cannot be referenced: a parameter that takes only a [CredentialReference]
 * can receive such a secret only through an environment variable or system property. See
 * [Sensitive values](https://github.com/kelvSYC/gradle-tools/blob/main/docs/sensitive-values.md).
 *
 * ## Where resolution happens
 *
 * Subclasses of [com.kelvsyc.gradle.clients.AbstractClientBuildService] resolve credentials inside
 * `createClient()`, which is called lazily on first access during task execution — after the configuration
 * cache has already been read and deserialized. The actual secret value is obtained at that point via
 * [System.getenv] or [System.getProperty] and held only in memory for the lifetime of the build service.
 *
 * ## Implementing [Serializable]
 *
 * This sealed class implements [java.io.Serializable] so that Gradle's configuration cache can serialize
 * instances of it (Gradle falls back to Java serialization for custom types held in
 * [BuildServiceParameters][org.gradle.api.services.BuildServiceParameters] properties).
 *
 * @see EnvironmentVariable
 * @see SystemProperty
 */
sealed class CredentialReference : java.io.Serializable {
    /**
     * Resolves the credential from an environment variable at build execution time.
     *
     * Only the variable [name] is serialized to the configuration cache — the value is looked up via
     * [System.getenv] when the build service initializes its client, keeping the secret out of the cache.
     *
     * @param name The name of the environment variable (e.g. `"AWS_SECRET_ACCESS_KEY"`).
     */
    data class EnvironmentVariable(val name: String) : CredentialReference()

    /**
     * Resolves the credential from a JVM system property at build execution time.
     *
     * Only the property [name] is serialized to the configuration cache — the value is looked up via
     * [System.getProperty] when the build service initializes its client, keeping the secret out of the cache.
     *
     * @param name The name of the JVM system property (e.g. `"aws.secretAccessKey"`).
     *
     * ## Using `gradle.properties` as a source
     *
     * Gradle project properties (set in `gradle.properties` or via `-P`) are not accessible from a
     * [build service][org.gradle.api.services.BuildService] at execution time. However, any entry in
     * `gradle.properties` prefixed with `systemProp.` is forwarded by Gradle into the JVM system
     * properties, making it resolvable via [System.getProperty]:
     *
     * ```properties
     * # ~/.gradle/gradle.properties
     * systemProp.bitbucket.token=mytoken123
     * ```
     *
     * ```kotlin
     * parameters.tokenRef.set(CredentialReference.SystemProperty("bitbucket.token"))
     * ```
     *
     * This gives callers a `gradle.properties`-backed credential source that stays completely out of
     * the configuration cache. Contrast with `from(Provider<PasswordCredentials>)` (where available),
     * which resolves credentials during configuration and stores the resolved values in the cache —
     * appropriate for local development on a single machine, but not for shared CI/CD environments.
     */
    data class SystemProperty(val name: String) : CredentialReference()

    /**
     * Stores a credential value directly as a plain string.
     *
     * **WARNING — configuration cache unsafe**: the value is set during configuration, so the Gradle configuration
     * cache stores it in plaintext. Any process with read access to `.gradle/configuration-cache/` can extract it.
     * Prefer [EnvironmentVariable] or [SystemProperty] for all production and CI/CD use.
     *
     * This variant exists to support the `from(Provider<PasswordCredentials>)` family of extension
     * functions, which must resolve Gradle credential objects during the configuration phase because
     * [org.gradle.api.credentials.PasswordCredentials] is a configuration-time construct designed for
     * repository authentication — not for supplying credentials to services that run at task execution
     * time. Those `from()` functions are deprecated for exactly this reason; prefer
     * [EnvironmentVariable] or [SystemProperty] directly. For `gradle.properties`-backed credentials,
     * see [SystemProperty] and the `systemProp.` convention documented there.
     */
    data class Literal(val value: String) : CredentialReference()

    /**
     * Resolves this reference to the actual credential value.
     *
     * @throws IllegalStateException if the referenced environment variable or system property is not set.
     */
    fun resolve(): String = resolveOrNull()
        ?: error("Credential not set: $this")

    /**
     * Resolves this reference to the actual credential value, or `null` if the referenced environment
     * variable or system property is not set.
     */
    fun resolveOrNull(): String? = when (this) {
        is EnvironmentVariable -> System.getenv(name)
        is SystemProperty -> System.getProperty(name)
        is Literal -> value
    }
}
