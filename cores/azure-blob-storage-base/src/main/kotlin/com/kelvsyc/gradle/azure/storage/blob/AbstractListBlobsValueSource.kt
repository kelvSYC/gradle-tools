package com.kelvsyc.gradle.azure.storage.blob

import com.azure.storage.blob.models.BlobItem
import com.azure.storage.blob.models.ListBlobsOptions
import org.gradle.api.provider.Property
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import org.gradle.api.tasks.Internal

/**
 * Base class for [ValueSource] implementations that produce a value by listing blobs in an Azure Blob Storage
 * container.
 *
 * Pagination is handled internally; subclasses receive the full list of [BlobItem] entries across all pages
 * via [doObtain] and transform it to the desired type.
 *
 * **Configuration cache and sensitive values:** the result is computed when it is first needed and is not stored in
 * the configuration cache, unless something reads it during configuration (`get()` in a build script or a plugin's
 * `apply`). As a task `@Input` it is also recorded in plaintext in Gradle's execution history. For a sensitive value,
 * wire the provider into an `@Internal` task property, a worker parameter or a build service parameter, and read it
 * only during execution. See
 * [Sensitive values](https://github.com/kelvSYC/gradle-tools/blob/main/docs/sensitive-values.md).
 */
abstract class AbstractListBlobsValueSource<T : Any, P : AbstractListBlobsValueSource.Parameters> :
    ValueSource<T, P> {
    /**
     * Base parameters interface for [AbstractListBlobsValueSource].
     *
     * Extend this interface if there is a need to supply additional parameters to the subclass.
     */
    interface Parameters : ValueSourceParameters {
        /** The build service managing the account-scoped Blob Service client. */
        @get:Internal
        val service: Property<BlobServiceClientBuildService>

        /** The name of the blob container. */
        val containerName: Property<String>

        /** Optional blob name prefix used to filter the listing. */
        val prefix: Property<String>
    }

    /**
     * Transforms the listed blobs into the target type.
     *
     * @param blobs All [BlobItem] entries returned across paginated responses.
     * @return The transformed value, or `null` if the listing cannot be transformed.
     */
    abstract fun doObtain(blobs: List<BlobItem>): T?

    override fun obtain(): T? {
        val options = ListBlobsOptions().apply {
            parameters.prefix.orNull?.let { setPrefix(it) }
        }
        val blobs = parameters.service.get().getClient()
            .getBlobContainerClient(parameters.containerName.get())
            .listBlobs(options, null)
            .toList()
        return doObtain(blobs)
    }
}
