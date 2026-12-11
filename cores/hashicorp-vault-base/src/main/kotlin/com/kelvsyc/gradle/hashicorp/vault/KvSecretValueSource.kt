package com.kelvsyc.gradle.hashicorp.vault

import org.gradle.api.provider.Property
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import org.gradle.api.tasks.Internal

/**
 * [ValueSource] that reads one key of a HashiCorp Vault KV secret through [VaultClientBuildService.getKvSecret].
 *
 * A path that does not exist (HTTP 404, which Vault also answers for a KV v2 soft-deleted or destroyed version), or a
 * key not present at the path, is absent. Every other failure (403 when the token may not read the path, a Vault that
 * cannot be reached) fails with a [org.gradle.api.GradleException] naming the path. See
 * [Secret stores](https://github.com/kelvSYC/gradle-tools/blob/main/docs/secret-stores.md).
 *
 * **Configuration cache and sensitive values:** the result is computed when it is first needed and is not stored in
 * the configuration cache, unless something reads it during configuration (`get()` in a build script or a plugin's
 * `apply`). As a task `@Input` it is also recorded in plaintext in Gradle's execution history. For a sensitive value,
 * wire the provider into an `@Internal` task property, a worker parameter or a build service parameter, and read it
 * only during execution. See
 * [Sensitive values](https://github.com/kelvSYC/gradle-tools/blob/main/docs/sensitive-values.md).
 *
 * Abstract only so that Gradle can generate [getParameters]; not designed to be extended.
 */
abstract class KvSecretValueSource : ValueSource<String, KvSecretValueSource.Parameters> {
    /** Parameters of [KvSecretValueSource]. */
    interface Parameters : ValueSourceParameters {
        /** The build service holding the Vault client; a provider registered with `gradle.sharedServices`. */
        @get:Internal
        val service: Property<VaultClientBuildService>

        /** The KV path, e.g. `secret/data/myapp` (KV v2) or `secret/myapp` (KV v1). */
        @get:Internal
        val path: Property<String>

        /** The key within the secret. */
        @get:Internal
        val key: Property<String>
    }

    override fun obtain(): String? = parameters.service.get().getKvSecret(parameters.path.get(), parameters.key.get())
}
