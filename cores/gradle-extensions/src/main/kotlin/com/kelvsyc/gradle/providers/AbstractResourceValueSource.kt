package com.kelvsyc.gradle.providers

import org.gradle.api.provider.Property
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import java.io.InputStream

/**
 * Base class for [ValueSource] implementations that provide a value from reading a resource bundled in the plugin JAR.
 *
 * Subclasses should implement the [doObtain] function, transforming an [InputStream] object to an object of the
 * desired type.
 *
 * **Configuration cache and sensitive values:** the result is computed when it is first needed and is not stored in
 * the configuration cache, unless something reads it during configuration (`get()` in a build script or a plugin's
 * `apply`). As a task `@Input` it is also recorded in plaintext in Gradle's execution history. For a sensitive value,
 * wire the provider into an `@Internal` task property, a worker parameter or a build service parameter, and read it
 * only during execution. See
 * [Sensitive values](https://github.com/kelvSYC/gradle-tools/blob/main/docs/sensitive-values.md).
 */
abstract class AbstractResourceValueSource<T : Any, P : AbstractResourceValueSource.Parameters> : ValueSource<T, P> {
    /**
     * Base parameters interface for [AbstractResourceValueSource]. This contains the data needed to locate a resource
     * on the classpath.
     *
     * Extend this interface if there is a need to supply additional parameters to the [AbstractResourceValueSource]
     * subclass.
     */
    interface Parameters : ValueSourceParameters {
        /**
         * The classpath resource path to read.
         */
        val resourcePath: Property<String>
    }

    /**
     * Transforms the data retrieved from the classpath resource.
     *
     * This method is called only once per call to [obtain].
     *
     * @return The transformed data, or `null` if the data cannot be transformed into the needed type.
     */
    abstract fun doObtain(input: InputStream): T?

    override fun obtain(): T? {
        val stream = this.javaClass.classLoader.getResourceAsStream(parameters.resourcePath.get()) ?: return null
        return stream.use(::doObtain)
    }
}
