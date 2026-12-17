package com.kelvsyc.gradle.azure.keyvault

import com.azure.core.exception.AzureException
import com.azure.core.exception.ResourceNotFoundException
import org.gradle.api.GradleException
import org.gradle.api.logging.Logging
import org.gradle.api.provider.Property
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import org.gradle.api.tasks.Internal
import java.io.UncheckedIOException

/**
 * [ValueSource] implementation backed by retrieving a secret from Azure Key Vault.
 *
 * The secret value is returned as a string.
 *
 * A secret (or a requested version) that does not exist is absent; Key Vault answers a soft-deleted secret the same
 * way. Every other failure (access denied, a disabled secret, throttling, authentication, network) fails with a
 * [GradleException] naming the secret. See
 * [Secret stores](https://github.com/kelvSYC/gradle-tools/blob/main/docs/secret-stores.md).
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
        val name = parameters.secretName.get()
        val version = parameters.version.orNull
        return try {
            val client = parameters.service.get().getClient()
            val secret = if (version != null) client.getSecret(name, version) else client.getSecret(name)
            secret.value
        } catch (e: ResourceNotFoundException) {
            logger.info("{} secret '{}' not found: {}", STORE, describe(name, version), e.message)
            null
        } catch (e: AzureException) {
            throw readFailed(name, version, e)
        } catch (e: UncheckedIOException) {
            throw readFailed(name, version, e)
        }
    }

    private companion object {
        const val STORE = "Azure Key Vault"
        private val logger = Logging.getLogger(KeyVaultSecretValueSource::class.java)

        fun readFailed(name: String, version: String?, e: Exception) =
            GradleException("$STORE secret '${describe(name, version)}' could not be read: ${e.message}", e)

        fun describe(name: String, version: String?): String = if (version != null) "$name' version '$version" else name
    }
}
