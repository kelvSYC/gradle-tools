package com.kelvsyc.gradle.google.cloud.secretmanager

import com.google.api.gax.rpc.ApiException
import com.google.api.gax.rpc.StatusCode
import com.google.cloud.secretmanager.v1.AccessSecretVersionRequest
import com.google.cloud.secretmanager.v1.SecretVersionName
import com.google.protobuf.ByteString
import org.gradle.api.GradleException
import org.gradle.api.logging.Logging
import org.gradle.api.provider.Property
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import org.gradle.api.tasks.Internal
import java.io.IOException

/**
 * [ValueSource] implementation backed by retrieving a secret version from Google Cloud Secret Manager.
 *
 * The secret payload is returned as a UTF-8 string.
 *
 * A secret or version that does not exist (`NOT_FOUND`) is absent. Every other failure (access denied, a disabled or
 * destroyed version, throttling, network, missing credentials), and a payload that is not valid UTF-8, fails with a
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
abstract class SecretManagerValueSource : ValueSource<String, SecretManagerValueSource.Parameters> {
    private companion object {
        const val STORE = "Google Secret Manager"
        val logger = Logging.getLogger(SecretManagerValueSource::class.java)

        fun decode(secret: String, data: ByteString): String {
            if (!data.isValidUtf8) throw GradleException("$STORE secret '$secret' does not hold valid UTF-8 text")
            return data.toStringUtf8()
        }
    }

    interface Parameters : ValueSourceParameters {
        /** The build service managing the Secret Manager client. */
        @get:Internal
        val service: Property<SecretManagerServiceClientBuildService>

        val projectId: Property<String>
        val secretId: Property<String>

        /**
         * The version of the secret to retrieve. Defaults to `"latest"` if not set.
         */
        val versionId: Property<String>
    }

    override fun obtain(): String? {
        val version = if (parameters.versionId.isPresent) parameters.versionId.get() else "latest"
        val name = SecretVersionName.of(parameters.projectId.get(), parameters.secretId.get(), version)
        val request = AccessSecretVersionRequest.newBuilder().setName(name.toString()).build()

        val secret = "${parameters.secretId.get()}' version '$version"
        val data = try {
            parameters.service.get().getClient().accessSecretVersion(request).payload.data
        } catch (e: ApiException) {
            if (e.statusCode.code != StatusCode.Code.NOT_FOUND) {
                throw GradleException("$STORE secret '$secret' could not be read: ${e.message}", e)
            }
            logger.info("{} secret '{}' not found", STORE, secret)
            null
        } catch (e: IOException) {
            throw GradleException("$STORE secret '$secret' could not be read: ${e.message}", e)
        }
        return data?.let { decode(secret, it) }
    }
}
