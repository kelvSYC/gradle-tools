package com.kelvsyc.gradle.aws.java.s3

import org.gradle.api.provider.Property
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import org.gradle.api.tasks.Internal
import software.amazon.awssdk.core.ResponseBytes
import software.amazon.awssdk.services.s3.model.GetObjectRequest
import software.amazon.awssdk.services.s3.model.GetObjectResponse

/**
 * Base class for [ValueSource] implementations that provide a value by reading an S3 object.
 *
 * Subclasses should implement the [doObtain] function, transforming a [ResponseBytes] object to an object of the
 * desired type. This class should only be used on S3 objects for which the entire object can be kept in memory.
 *
 * If the fetched object may contain sensitive data, call the [S3ClientBuildService] client directly inside a
 * [org.gradle.workers.WorkAction.execute] body instead, where the result is never written to the cache.
 * Non-sensitive objects (version manifests, metadata, changelogs) are safe to use at configuration time.
 *
 * **Configuration cache and sensitive values:** the result is computed when it is first needed and is not stored in
 * the configuration cache, unless something reads it during configuration (`get()` in a build script or a plugin's
 * `apply`). As a task `@Input` it is also recorded in plaintext in Gradle's execution history. For a sensitive value,
 * wire the provider into an `@Internal` task property, a worker parameter or a build service parameter, and read it
 * only during execution. See
 * [Sensitive values](https://github.com/kelvSYC/gradle-tools/blob/main/docs/sensitive-values.md).
 */
abstract class AbstractS3ValueSource<T : Any, P : AbstractS3ValueSource.Parameters> : ValueSource<T, P> {
    /**
     * Base parameters interface for [AbstractS3ValueSource].
     *
     * Extend this interface if there is a need to supply additional parameters to the subclass.
     */
    interface Parameters : ValueSourceParameters {
        /** The build service managing the S3 client. */
        @get:Internal
        val service: Property<S3ClientBuildService>

        /** S3 bucket name. */
        val bucket: Property<String>

        /** S3 object key. */
        val key: Property<String>
    }

    /**
     * Transforms the data retrieved from AWS.
     *
     * This method is called only once per call to [obtain].
     *
     * @return The data retrieved from AWS, or `null` if the data cannot be transformed into the needed data.
     */
    abstract fun doObtain(content: ResponseBytes<GetObjectResponse>): T?

    override fun obtain(): T? {
        val request = GetObjectRequest.builder()
            .bucket(parameters.bucket.get())
            .key(parameters.key.get())
            .build()
        val response = parameters.service.get().getClient().getObjectAsBytes(request)
        return doObtain(response)
    }
}
