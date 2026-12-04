package com.kelvsyc.gradle.azure.keyvault

import com.azure.core.exception.HttpResponseException
import org.gradle.api.logging.Logging
import org.gradle.api.provider.Property
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import org.gradle.api.tasks.Internal

/**
 * [ValueSource] implementation backed by retrieving a secret from Azure Key Vault.
 *
 * The secret value is returned as a string.
 *
 * **Configuration cache and sensitive values:** the result is computed when it is first needed and is not stored in
 * the configuration cache, unless something reads it during configuration (`get()` in a build script or a plugin's
 * `apply`). As a task `@Input` it is also recorded in plaintext in Gradle's execution history. For a sensitive value,
 * wire the provider into an `@Internal` task property, a worker parameter or a build service parameter, and read it
 * only during execution. See
 * [Sensitive values](https://github.com/kelvSYC/gradle-tools/blob/main/docs/sensitive-values.md).
 */
abstract class KeyVaultSecretValueSource : ValueSource<String, KeyVaultSecretValueSource.Parameters> {
    interface Parameters : ValueSourceParameters {
        /** The build service managing the Key Vault secret client. */
        @get:Internal
        val service: Property<SecretClientBuildService>

        /** The name of the secret to retrieve. */
        val secretName: Property<String>

        /** The version of the secret to retrieve. If absent, the latest version is used. */
        val version: Property<String>
    }

    override fun obtain(): String? {
        return try {
            val client = parameters.service.get().getClient()
            val secret = if (parameters.version.isPresent) {
                client.getSecret(parameters.secretName.get(), parameters.version.get())
            } else {
                client.getSecret(parameters.secretName.get())
            }
            secret.value
        } catch (e: HttpResponseException) {
            logger.warn("Unable to retrieve secret '${parameters.secretName.get()}' from Azure Key Vault", e)
            null
        }
    }

    private companion object {
        private val logger = Logging.getLogger(KeyVaultSecretValueSource::class.java)
    }
}
