package com.kelvsyc.gradle.aws.java.secretsmanager

import org.gradle.api.GradleException
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import org.gradle.api.tasks.Internal
import software.amazon.awssdk.core.exception.SdkException
import software.amazon.awssdk.services.secretsmanager.model.BatchGetSecretValueRequest
import software.amazon.awssdk.services.secretsmanager.model.BatchGetSecretValueResponse
import kotlin.streams.asSequence

/**
 * [ValueSource] implementation that retrieves a set of secrets, by their IDs, from Secrets Manager.
 *
 * Only string secrets are supported.
 *
 * A requested secret that does not exist is left out of the map; nothing found gives an empty map, never an absent
 * value. Any other per-secret error, a secret stored as binary, or a failure of the request itself fails with a
 * [GradleException] naming the secrets concerned (never their values). See
 * [Secret stores](https://github.com/kelvSYC/gradle-tools/blob/main/docs/secret-stores.md).
 *
 * **Configuration cache and sensitive values:** the result is computed when it is first needed and is not stored in
 * the configuration cache, unless something reads it during configuration (`get()` in a build script or a plugin's
 * `apply`). As a task `@Input` it is also recorded in plaintext in Gradle's execution history. For a sensitive value,
 * wire the provider into an `@Internal` task property, a worker parameter or a build service parameter, and read it
 * only during execution. See
 * [Sensitive values](https://github.com/kelvSYC/gradle-tools/blob/main/docs/sensitive-values.md).
 */
abstract class SecretBatchValueSource : ValueSource<Map<String, String>, SecretBatchValueSource.Parameters> {
    /**
     * Parameters for [SecretBatchValueSource].
     */
    interface Parameters : ValueSourceParameters {
        /** The build service managing the Secrets Manager client. */
        @get:Internal
        val service: Property<SecretsManagerClientBuildService>

        /** Set of secret IDs (names or ARNs) to retrieve. */
        val secretIds: SetProperty<String>
    }

    override fun obtain(): Map<String, String> {
        val ids = parameters.secretIds.get()
        val request = BatchGetSecretValueRequest.builder()
            .secretIdList(ids)
            .build()

        val pages = try {
            parameters.service.get().getClient()
                .batchGetSecretValuePaginator(request)
                .stream()
                .asSequence()
                .toList()
        } catch (e: SdkException) {
            throw GradleException("$STORE secrets ${ids.sorted()} could not be read: ${e.message}", e)
        }
        checkErrors(pages)
        return pages
            .flatMap { it.secretValues() }
            .associate { it.name() to secretString(it.name(), it.secretString()) }
    }

    private fun checkErrors(pages: List<BatchGetSecretValueResponse>) {
        val failures = pages.flatMap { it.errors() }.filterNot { it.errorCode() == NOT_FOUND_CODE }
        if (failures.isNotEmpty()) {
            val described = failures.joinToString { "'${it.secretId()}' (${it.errorCode()})" }
            throw GradleException("$STORE secrets could not be read: $described")
        }
    }
}
