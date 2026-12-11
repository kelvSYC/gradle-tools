package com.kelvsyc.gradle.aws.java.secretsmanager

import org.gradle.api.GradleException
import org.gradle.api.provider.Property
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import org.gradle.api.tasks.Internal
import software.amazon.awssdk.core.exception.SdkException
import software.amazon.awssdk.services.secretsmanager.model.GetSecretValueRequest

/**
 * [ValueSource] implementation backed by retrieving a secret from Secrets Manager.
 *
 * Only string secrets are supported.
 *
 * A secret that does not exist (`ResourceNotFoundException`) is absent. Every other failure (access denied, throttling,
 * network, missing credentials) fails with a [GradleException] naming the secret, as does a secret stored as binary.
 * See [Secret stores](https://github.com/kelvSYC/gradle-tools/blob/main/docs/secret-stores.md).
 *
 * **Configuration cache and sensitive values:** the result is computed when it is first needed and is not stored in
 * the configuration cache, unless something reads it during configuration (`get()` in a build script or a plugin's
 * `apply`). As a task `@Input` it is also recorded in plaintext in Gradle's execution history. For a sensitive value,
 * wire the provider into an `@Internal` task property, a worker parameter or a build service parameter, and read it
 * only during execution. See
 * [Sensitive values](https://github.com/kelvSYC/gradle-tools/blob/main/docs/sensitive-values.md).
 */
abstract class SecretsManagerValueSource : ValueSource<String, SecretsManagerValueSource.Parameters> {
    /**
     * Parameters for [SecretsManagerValueSource].
     */
    interface Parameters : ValueSourceParameters {
        /** The build service managing the Secrets Manager client. */
        @get:Internal
        val service: Property<SecretsManagerClientBuildService>

        /** The name or ARN of the secret to retrieve. */
        val secretName: Property<String>
    }

    override fun obtain(): String? {
        val request = GetSecretValueRequest.builder()
            .secretId(parameters.secretName.get())
            .build()

        val name = parameters.secretName.get()
        return try {
            secretString(name, parameters.service.get().getClient().getSecretValue(request).secretString())
        } catch (e: SdkException) {
            notFoundOrThrow(name, e)
        }
    }
}
