package com.kelvsyc.gradle.aws.kotlin.ssm

import aws.sdk.kotlin.services.ssm.model.GetParameterRequest
import aws.sdk.kotlin.services.ssm.model.ParameterNotFound
import aws.sdk.kotlin.services.ssm.model.ParameterVersionNotFound
import aws.smithy.kotlin.runtime.SdkBaseException
import kotlinx.coroutines.runBlocking
import org.gradle.api.GradleException
import org.gradle.api.logging.Logging
import org.gradle.api.provider.Property
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import org.gradle.api.tasks.Internal

/**
 * [ValueSource] implementation backed by retrieving a single parameter from SSM Parameter Store.
 *
 * Returns the parameter value as a string. For `SecureString` parameters, set [Parameters.withDecryption] to
 * `true` to decrypt the value.
 *
 * A parameter (or a requested version, `name:version`) that does not exist is absent. Every other failure (access
 * denied, throttling, network, missing credentials) fails with a [GradleException] naming the parameter. See
 * [Secret stores](https://github.com/kelvSYC/gradle-tools/blob/main/docs/secret-stores.md).
 *
 * **Configuration cache and sensitive values:** the result is computed when it is first needed and is not stored in
 * the configuration cache, unless something reads it during configuration (`get()` in a build script or a plugin's
 * `apply`). As a task `@Input` it is also recorded in plaintext in Gradle's execution history. For a sensitive value,
 * wire the provider into an `@Internal` task property, a worker parameter or a build service parameter, and read it
 * only during execution. See
 * [Sensitive values](https://github.com/kelvSYC/gradle-tools/blob/main/docs/sensitive-values.md).
 */
abstract class GetParameterValueSource : ValueSource<String, GetParameterValueSource.Parameters> {
    /**
     * Parameters for [GetParameterValueSource].
     */
    interface Parameters : ValueSourceParameters {
        /** The build service managing the SSM client. */
        @get:Internal
        val service: Property<SsmClientBuildService>

        /** The name (or ARN) of the parameter to retrieve. */
        val parameterName: Property<String>

        /** Whether to decrypt `SecureString` parameter values. Defaults to `false`. */
        val withDecryption: Property<Boolean>
    }

    override fun obtain(): String? {
        val request = GetParameterRequest {
            name = parameters.parameterName.get()
            withDecryption = parameters.withDecryption.orNull
        }

        val name = parameters.parameterName.get()
        return try {
            runBlocking {
                parameters.service.get().getClient().getParameter(request).parameter?.value
            }
        } catch (e: ParameterNotFound) {
            notFound(name, e)
        } catch (e: ParameterVersionNotFound) {
            notFound(name, e)
        } catch (e: SdkBaseException) {
            throw GradleException("$STORE parameter '$name' could not be read: ${e.message}", e)
        }
    }

    private companion object {
        const val STORE = "AWS SSM Parameter Store"
        private val logger = Logging.getLogger(GetParameterValueSource::class.java)

        fun notFound(name: String, e: SdkBaseException): String? {
            logger.info("{} parameter '{}' not found: {}", STORE, name, e.message)
            return null
        }
    }
}
