package com.kelvsyc.gradle.providers

import org.gradle.api.InvalidUserDataException
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import java.io.IOException
import java.util.*

/**
 * Gradle [ValueSource] that provides a [Properties] object from reading a properties file.
 *
 * **Missing and malformed input:** if the input file does not exist, no value is provided. If the file exists but is
 * malformed (a bad `\uXXXX` escape) or cannot be read, the build fails with an [InvalidUserDataException] naming the
 * file.
 *
 * **Configuration cache and sensitive values:** the result is computed when it is first needed and is not stored in
 * the configuration cache, unless something reads it during configuration (`get()` in a build script or a plugin's
 * `apply`). As a task `@Input` it is also recorded in plaintext in Gradle's execution history. For a sensitive value,
 * wire the provider into an `@Internal` task property, a worker parameter or a build service parameter, and read it
 * only during execution. See
 * [Sensitive values](https://github.com/kelvSYC/gradle-tools/blob/main/docs/sensitive-values.md).
 */
abstract class PropertiesFromFileValueSource : ValueSource<Properties, PropertiesFromFileValueSource.Parameters> {
    /**
     * Parameters for [PropertiesFromFileValueSource]
     */
    interface Parameters : ValueSourceParameters {
        /**
         * The input file.
         */
        val inputFile: RegularFileProperty
    }

    override fun obtain(): Properties? {
        val file = parameters.inputFile.get().asFile
        if (!file.exists()) return null
        return try {
            file.reader().use { Properties().apply { load(it) } }
        } catch (e: IOException) {
            throw InvalidUserDataException("Cannot read properties file ${file.absolutePath}: ${e.message}", e)
        } catch (e: IllegalArgumentException) {
            // Properties.load reports a malformed \uXXXX escape this way.
            throw InvalidUserDataException("Invalid properties file ${file.absolutePath}: ${e.message}", e)
        }
    }
}
