package com.kelvsyc.gradle.aws.kotlin.s3

import aws.sdk.kotlin.services.s3.model.GetObjectRequest
import aws.sdk.kotlin.services.s3.model.GetObjectResponse
import kotlinx.coroutines.runBlocking
import org.gradle.api.provider.Property
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import org.gradle.api.tasks.Internal

/**
 * Base class for [ValueSource] implementations that provide a value by reading an S3 object.
 *
 * Subclasses should implement the [doObtain] function, transforming a [GetObjectResponse] to an object of the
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
    interface Parameters : ValueSourceParameters {
        @get:Internal
        val service: Property<S3ClientBuildService>

        val bucket: Property<String>
        val key: Property<String>
    }

    abstract fun doObtain(response: GetObjectResponse): T?

    override fun obtain(): T? {
        val request = GetObjectRequest {
            bucket = parameters.bucket.get()
            key = parameters.key.get()
        }

        return runBlocking {
            parameters.service.get().getClient().getObject(request, ::doObtain)
        }
    }
}
