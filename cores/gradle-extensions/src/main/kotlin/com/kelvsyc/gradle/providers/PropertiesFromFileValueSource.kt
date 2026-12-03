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
 * **Configuration cache:** The entire [Properties] result returned by [obtain] is serialized to the Gradle
 * configuration cache in plaintext when the cache is written. If the file contains sensitive values — passwords,
 * tokens, API keys — those values will be stored in `.gradle/configuration-cache/` and are readable by any
 * process with access to the build directory. Only use this source with files whose complete contents can be
 * safely cached. When sensitive values must be available at task execution time, read the file inside a
 * [org.gradle.workers.WorkAction] instead.
 *
 * **Missing and malformed input:** if the input file does not exist, no value is provided. If the file exists but is
 * malformed (a bad `\uXXXX` escape) or cannot be read, the build fails with an [InvalidUserDataException] naming the
 * file.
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
