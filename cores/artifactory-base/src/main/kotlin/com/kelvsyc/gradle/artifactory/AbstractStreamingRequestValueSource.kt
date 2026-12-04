package com.kelvsyc.gradle.artifactory

import org.gradle.api.provider.Property
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import org.gradle.api.tasks.Internal
import org.jfrog.artifactory.client.ArtifactoryRequest
import org.jfrog.artifactory.client.ArtifactoryStreamingResponse

/**
 * Base class for [ValueSource] implementations that provide a value from performing a streaming REST API call to
 * Artifactory.
 *
 * Subclasses should implement the [doObtain] function, transforming an [ArtifactoryStreamingResponse] object to an
 * object of the desired type.
 *
 * If the API response may contain sensitive data, call the [ArtifactoryClientBuildService] client directly inside
 * a [org.gradle.workers.WorkAction.execute] body instead, where the result is never written to the cache.
 *
 * **Configuration cache and sensitive values:** the result is computed when it is first needed and is not stored in
 * the configuration cache, unless something reads it during configuration (`get()` in a build script or a plugin's
 * `apply`). As a task `@Input` it is also recorded in plaintext in Gradle's execution history. For a sensitive value,
 * wire the provider into an `@Internal` task property, a worker parameter or a build service parameter, and read it
 * only during execution. See
 * [Sensitive values](https://github.com/kelvSYC/gradle-tools/blob/main/docs/sensitive-values.md).
 */
abstract class AbstractStreamingRequestValueSource<T : Any, P : AbstractStreamingRequestValueSource.Parameters>
    : ValueSource<T, P> {
    /**
     * Base parameters interface for [AbstractStreamingRequestValueSource]. This contains the data needed to retrieve
     * an object from Artifactory.
     *
     * Extend this interface if there is a need to supply additional parameters to the [AbstractStreamingRequestValueSource]
     * subclass.
     */
    interface Parameters : ValueSourceParameters {
        @get:Internal
        val service: Property<ArtifactoryClientBuildService>

        @get:Internal
        val request: Property<ArtifactoryRequest>
    }

    /**
     * Transforms the response returned from Artifactory.
     *
     * This method is called only once per call to [obtain].
     *
     * @return The data retrieved from Artifactory, or `null` if the data cannot be transformed into the needed data.
     */
    abstract fun doObtain(response: ArtifactoryStreamingResponse): T?

    override fun obtain(): T? {
        val response = parameters.service.get().getClient()
            .streamingRestCall(parameters.request.get())
        return doObtain(response)
    }
}
