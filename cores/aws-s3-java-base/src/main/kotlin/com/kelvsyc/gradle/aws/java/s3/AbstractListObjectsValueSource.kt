package com.kelvsyc.gradle.aws.java.s3

import org.gradle.api.provider.Property
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import org.gradle.api.tasks.Internal
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request
import software.amazon.awssdk.services.s3.model.S3Object

/**
 * Base class for [ValueSource] implementations that produce a value by listing objects in an S3 bucket.
 *
 * Pagination is handled internally; subclasses receive the full list of [S3Object] summaries across all pages
 * via [doObtain] and transform it to the desired type.
 *
 * **Configuration cache and sensitive values:** the result is computed when it is first needed and is not stored in
 * the configuration cache, unless something reads it during configuration (`get()` in a build script or a plugin's
 * `apply`). As a task `@Input` it is also recorded in plaintext in Gradle's execution history. For a sensitive value,
 * wire the provider into an `@Internal` task property, a worker parameter or a build service parameter, and read it
 * only during execution. See
 * [Sensitive values](https://github.com/kelvSYC/gradle-tools/blob/main/docs/sensitive-values.md).
 */
abstract class AbstractListObjectsValueSource<T : Any, P : AbstractListObjectsValueSource.Parameters>
    : ValueSource<T, P> {
    /**
     * Base parameters interface for [AbstractListObjectsValueSource].
     *
     * Extend this interface if there is a need to supply additional parameters to the subclass.
     */
    interface Parameters : ValueSourceParameters {
        /** The build service managing the S3 client. */
        @get:Internal
        val service: Property<S3ClientBuildService>

        /** S3 bucket name. */
        val bucket: Property<String>

        /** Optional key prefix used to filter the listing. */
        val prefix: Property<String>
    }

    /**
     * Transforms the listed objects into the target type.
     *
     * @param objects All [S3Object] summaries returned across paginated responses.
     * @return The transformed value, or `null` if the listing cannot be transformed.
     */
    abstract fun doObtain(objects: List<S3Object>): T?

    override fun obtain(): T? {
        val request = ListObjectsV2Request.builder().apply {
            bucket(parameters.bucket.get())
            parameters.prefix.orNull?.let { prefix(it) }
        }.build()

        val objects = parameters.service.get().getClient().listObjectsV2Paginator(request).flatMap { it.contents() }
        return doObtain(objects)
    }
}
