package com.kelvsyc.gradle.aws.kotlin.ssm

import aws.sdk.kotlin.services.ssm.model.GetParametersByPathRequest
import aws.sdk.kotlin.services.ssm.paginators.getParametersByPathPaginated
import aws.smithy.kotlin.runtime.SdkBaseException
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.gradle.api.GradleException
import org.gradle.api.provider.Property
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import org.gradle.api.tasks.Internal

/**
 * [ValueSource] implementation that retrieves all SSM parameters under a given hierarchy [Parameters.path],
 * returned as a [Map] keyed by parameter name.
 *
 * Pagination is handled internally via the SDK Kotlin paginated flow. For `SecureString` parameters, set
 * [Parameters.withDecryption] to `true` to decrypt the values.
 *
 * A path with no parameters gives an empty map, never an absent value. A failure of the request fails with a
 * [GradleException] naming the path. See
 * [Secret stores](https://github.com/kelvSYC/gradle-tools/blob/main/docs/secret-stores.md).
 *
 * **Configuration cache and sensitive values:** the result is computed when it is first needed and is not stored in
 * the configuration cache, unless something reads it during configuration (`get()` in a build script or a plugin's
 * `apply`). As a task `@Input` it is also recorded in plaintext in Gradle's execution history. For a sensitive value,
 * wire the provider into an `@Internal` task property, a worker parameter or a build service parameter, and read it
 * only during execution. See
 * [Sensitive values](https://github.com/kelvSYC/gradle-tools/blob/main/docs/sensitive-values.md).
 */
abstract class GetParametersByPathValueSource :
    ValueSource<Map<String, String>, GetParametersByPathValueSource.Parameters> {
    /**
     * Parameters for [GetParametersByPathValueSource].
     */
    interface Parameters : ValueSourceParameters {
        /** The build service managing the SSM client. */
        @get:Internal
        val service: Property<SsmClientBuildService>

        /** The hierarchy path under which parameters are retrieved (e.g. `/my/app/`). */
        val path: Property<String>

        /** Whether to retrieve all parameters in the hierarchy recursively. Defaults to `false`. */
        val recursive: Property<Boolean>

        /** Whether to decrypt `SecureString` parameter values. Defaults to `false`. */
        val withDecryption: Property<Boolean>
    }

    override fun obtain(): Map<String, String> {
        val path = parameters.path.get()
        val request = GetParametersByPathRequest {
            this.path = path
            recursive = parameters.recursive.orNull
            withDecryption = parameters.withDecryption.orNull
        }
        val client = parameters.service.get().getClient()

        val pages = try {
            runBlocking { client.getParametersByPathPaginated(request).toList() }
        } catch (e: SdkBaseException) {
            throw GradleException("AWS SSM Parameter Store parameters under '$path' could not be read: ${e.message}", e)
        }
        return pages
            .flatMap { it.parameters.orEmpty() }
            .associate { checkNotNull(it.name) to checkNotNull(it.value) }
    }
}
