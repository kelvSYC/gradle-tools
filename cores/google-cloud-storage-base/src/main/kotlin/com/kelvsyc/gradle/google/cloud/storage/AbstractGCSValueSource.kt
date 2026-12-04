package com.kelvsyc.gradle.google.cloud.storage

import org.gradle.api.provider.Property
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import org.gradle.api.tasks.Internal

/**
 * Base class for [ValueSource] implementations that provide a value by reading a value from GCS.
 *
 * Subclasses should implement the [doObtain] function, transforming a [ByteArray] to an object of the desired type.
 * This class should only be used on blobs for which the entire blob can be kept in memory.
 *
 * If the fetched blob may contain sensitive data, call the [StorageClientBuildService] client directly inside a
 * [org.gradle.workers.WorkAction.execute] body instead, where the result is never written to the cache.
 * Non-sensitive blobs (version manifests, metadata, changelogs) are safe to use at configuration time.
 *
 * **Configuration cache and sensitive values:** the result is computed when it is first needed and is not stored in
 * the configuration cache, unless something reads it during configuration (`get()` in a build script or a plugin's
 * `apply`). As a task `@Input` it is also recorded in plaintext in Gradle's execution history. For a sensitive value,
 * wire the provider into an `@Internal` task property, a worker parameter or a build service parameter, and read it
 * only during execution. See
 * [Sensitive values](https://github.com/kelvSYC/gradle-tools/blob/main/docs/sensitive-values.md).
 */
abstract class AbstractGCSValueSource<T : Any, P : AbstractGCSValueSource.Parameters> : ValueSource<T, P> {
    /**
     * Base parameters interface for [AbstractGCSValueSource]. This contains the data needed to retrieve a blob from
     * GCS.
     *
     * Extend this interface if there is a need to supply additional parameters to the [AbstractGCSValueSource]
     * subclass.
     */
    interface Parameters : ValueSourceParameters {
        @get:Internal
        val service: Property<StorageClientBuildService>

        val bucket: Property<String>
        val blobName: Property<String>
    }

    /**
     * Transforms the data retrieved from GCS.
     *
     * This method is called only once per call to [obtain].
     *
     * @return The data retrieved from GCS, or `null` if the data cannot be transformed into the needed data.
     */
    abstract fun doObtain(content: ByteArray): T?

    override fun obtain(): T? {
        val content = parameters.service.get().getClient()
            .readAllBytes(parameters.bucket.get(), parameters.blobName.get())
        return doObtain(content)
    }
}
