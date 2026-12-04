package com.kelvsyc.gradle.artifactory

import org.gradle.api.provider.Property
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import org.gradle.api.tasks.Internal
import java.io.InputStream

/**
 * Base class for [ValueSource] implementations that provide a value from reading an artifact downloaded from
 * Artifactory.
 *
 * Subclasses should implement the [doObtain] function, transforming an [InputStream] object to an object of the
 * desired type.
 *
 * If the fetched artifact may contain sensitive data, call the [ArtifactoryClientBuildService] client directly
 * inside a [org.gradle.workers.WorkAction.execute] body instead, where the result is never written to the cache.
 * Non-sensitive artifacts (version manifests, metadata, changelogs) are safe to use at configuration time.
 *
 * **Configuration cache and sensitive values:** the result is computed when it is first needed and is not stored in
 * the configuration cache, unless something reads it during configuration (`get()` in a build script or a plugin's
 * `apply`). As a task `@Input` it is also recorded in plaintext in Gradle's execution history. For a sensitive value,
 * wire the provider into an `@Internal` task property, a worker parameter or a build service parameter, and read it
 * only during execution. See
 * [Sensitive values](https://github.com/kelvSYC/gradle-tools/blob/main/docs/sensitive-values.md).
 */
abstract class AbstractArtifactValueSource<T : Any, P : AbstractArtifactValueSource.Parameters> : ValueSource<T, P> {
    /**
     * Base parameters interface for [AbstractArtifactValueSource]. This contains the data needed to retrieve an object from
     * Artifactory.
     *
     * Extend this interface if there is a need to supply additional parameters to the [AbstractArtifactValueSource]
     * subclass.
     */
    interface Parameters : ValueSourceParameters {
        @get:Internal
        val service: Property<ArtifactoryClientBuildService>

        val repository: Property<String>
        val path: Property<String>
    }

    /**
     * Transforms the data retrieved from Artifactory.
     *
     * This method is called only once per call to [obtain].
     *
     * @return The data retrieved from Artifactory, or `null` if the data cannot be transformed into the needed data.
     */
    abstract fun doObtain(input: InputStream): T?

    override fun obtain(): T? {
        val artifact = parameters.service.get().getClient()
            .repository(parameters.repository.get())
            .download(parameters.path.get())

        return doObtain(artifact.doDownload())
    }
}
