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
 * stored in the configuration cache. A secret is stored only when it is put into a [Literal] during configuration.
 *
 * A secret that is not in an environment variable or system property, such as one held in a secret store (AWS Secrets
 * Manager, Azure Key Vault, Google Secret Manager) or in Gradle credentials, reaches a [CredentialReference] parameter
 * through [asCredentialReference]: a provider of a [Literal], computed during execution. See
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
     * the configuration cache. Gradle credentials (`-PnameUsername`/`-PnamePassword`, or `namePassword` in
     * `gradle.properties`) work too, through [asCredentialReference].
     */
    data class SystemProperty(val name: String) : CredentialReference()

    /**
     * Holds a credential value itself.
     *
     * Where it is stored depends on when it is created:
     *
     * - Created lazily, with [asCredentialReference] on a provider (a value source reading a secret store, Gradle
     *   credentials), it is computed during execution and not stored in the configuration cache.
     * - Created during configuration (`set(CredentialReference.Literal("..."))`, or from a provider's `get()`), it is
     *   stored in the configuration cache in plaintext. Any process with read access to `.gradle/configuration-cache/`
     *   can extract it.
     *
     * [toString] does not show the value. Creating one by hand requires opting in to [StoredCredential]; the
     * constructor is the only way to create one (it is not a data class, so there is no `copy` to bypass the
     * opt-in). Two literals with the same value are equal.
     *
     * @param value The credential value.
     */
    class Literal @StoredCredential constructor(val value: String) : CredentialReference() {
        override fun equals(other: Any?): Boolean = other is Literal && other.value == value

        override fun hashCode(): Int = value.hashCode()

        override fun toString(): String = "Literal(value=****)"
    }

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
