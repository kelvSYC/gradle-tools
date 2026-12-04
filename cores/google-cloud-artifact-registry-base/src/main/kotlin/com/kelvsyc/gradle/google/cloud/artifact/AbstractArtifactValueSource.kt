package com.kelvsyc.gradle.google.cloud.artifact

import com.google.devtools.artifactregistry.v1.FileName
import com.google.devtools.artifactregistry.v1.GetFileRequest
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.gradle.api.provider.Property
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import org.gradle.api.tasks.Internal
import java.io.InputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream

/**
 * Base class for [ValueSource] implementations that provide a value by reading a file from Google Artifact Registry.
 *
 * Subclasses should implement the [doObtain] function, transforming an [InputStream] to an object of the desired type.
 *
 * If the fetched file may contain sensitive data, call the [ArtifactRegistryClientBuildService] client directly
 * inside a [org.gradle.workers.WorkAction.execute] body instead, where the result is never written to the cache.
 * Non-sensitive files (version manifests, metadata, changelogs) are safe to use at configuration time.
 *
 * **Configuration cache and sensitive values:** the result is computed when it is first needed and is not stored in
 * the configuration cache, unless something reads it during configuration (`get()` in a build script or a plugin's
 * `apply`). As a task `@Input` it is also recorded in plaintext in Gradle's execution history. For a sensitive value,
 * wire the provider into an `@Internal` task property, a worker parameter or a build service parameter, and read it
 * only during execution. See
 * [Sensitive values](https://github.com/kelvSYC/gradle-tools/blob/main/docs/sensitive-values.md).
 */
abstract class AbstractArtifactValueSource<T : Any, P : AbstractArtifactValueSource.Parameters> : ValueSource<T, P> {
    interface Parameters : ValueSourceParameters {
        @get:Internal
        val service: Property<ArtifactRegistryClientBuildService>

        val projectName: Property<String>
        val location: Property<String>
        val repository: Property<String>
        val filename: Property<String>
    }

    abstract fun doObtain(input: InputStream): T?

    override fun obtain(): T? {
        val fileInternal = FileName.newBuilder().apply {
            project = parameters.projectName.get()
            location = parameters.location.get()
            repository = parameters.repository.get()
            file = parameters.filename.get()
        }.build()

        val request = GetFileRequest.newBuilder().apply {
            name = fileInternal.toString()
        }.build()

        return runBlocking {
            val out = PipedOutputStream()
            val input = PipedInputStream(out)

            val job = launch {
                val response = parameters.service.get().getClient().getFile(request)
                response.writeTo(out)
            }
            val result = doObtain(input)

            result.also {
                // Make sure we are done downloading
                job.join()
            }
        }
    }
}
