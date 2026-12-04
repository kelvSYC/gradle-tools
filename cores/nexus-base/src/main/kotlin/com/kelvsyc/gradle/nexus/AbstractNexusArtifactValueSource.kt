package com.kelvsyc.gradle.nexus

import org.gradle.api.provider.Property
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import org.gradle.api.tasks.Internal
import java.io.InputStream

/**
 * Base class for [ValueSource] implementations that provide a value by downloading an artifact
 * from a Nexus raw repository at configuration time.
 *
 * Subclasses implement [doObtain] to transform the response [InputStream] into the desired type.
 *
 * If the fetched artifact may contain sensitive data, call the [NexusClientBuildService] client
 * directly inside a [org.gradle.workers.WorkAction.execute] body instead, where the result is
 * never written to the cache. Non-sensitive artifacts (version manifests, metadata, changelogs)
 * are safe to use at configuration time.
 *
 * **Configuration cache and sensitive values:** the result is computed when it is first needed and is not stored in
 * the configuration cache, unless something reads it during configuration (`get()` in a build script or a plugin's
 * `apply`). As a task `@Input` it is also recorded in plaintext in Gradle's execution history. For a sensitive value,
 * wire the provider into an `@Internal` task property, a worker parameter or a build service parameter, and read it
 * only during execution. See
 * [Sensitive values](https://github.com/kelvSYC/gradle-tools/blob/main/docs/sensitive-values.md).
 */
abstract class AbstractNexusArtifactValueSource<T : Any> :
    ValueSource<T, AbstractNexusArtifactValueSource.Parameters> {

    /**
     * Parameters for [AbstractNexusArtifactValueSource].
     */
    interface Parameters : ValueSourceParameters {
        /**
         * The build service managing the Nexus client.
         */
        @get:Internal
        val service: Property<NexusClientBuildService>

        /**
         * The name of the Nexus repository containing the artifact.
         */
        val repository: Property<String>

        /**
         * The path to the artifact within the repository (e.g. `com/example/1.0/artifact-1.0.jar`).
         */
        val path: Property<String>
    }

    /**
     * Transforms the artifact bytes downloaded from Nexus.
     *
     * Called once per [obtain] invocation with the response [InputStream]. The stream is
     * closed after this method returns.
     *
     * @return The transformed value, or `null` if the data cannot be transformed.
     */
    abstract fun doObtain(input: InputStream): T?

    override fun obtain(): T? {
        val response = parameters.service.get().getClient()
            .downloadAsset(parameters.repository.get(), parameters.path.get())
            .execute()
        return response.body()?.byteStream()?.use { doObtain(it) }
    }
}
