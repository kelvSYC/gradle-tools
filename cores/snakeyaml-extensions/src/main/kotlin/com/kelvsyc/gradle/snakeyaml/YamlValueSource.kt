package com.kelvsyc.gradle.snakeyaml

import com.kelvsyc.kotlin.snakeyaml.YamlValue
import com.kelvsyc.kotlin.snakeyaml.parseYaml
import org.gradle.api.InvalidUserDataException
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import org.snakeyaml.engine.v2.exceptions.YamlEngineException
import java.io.IOException

/**
 * Gradle [ValueSource] that provides a [YamlValue] tree parsed from a YAML file.
 *
 * **Missing and malformed input:** if the input file does not exist, or is empty (a YAML document whose value is
 * null), no value is provided. If the file exists but is malformed or cannot be read, the build fails with an
 * [InvalidUserDataException] naming the file.
 *
 * **Configuration cache and sensitive files:** Gradle serializes the entire [YamlValue] tree to the configuration
 * cache in plaintext when the cache is written. If the YAML file contains sensitive values — passwords, tokens, API
 * keys — those values will be stored in `.gradle/configuration-cache/`. This applies regardless of how the
 * resulting [org.gradle.api.provider.Provider] is stored: a task `@Input`, `@get:Internal`, or private `val` all
 * cause `obtain()` to run at configuration time and the parsed tree to be cached. For files containing sensitive
 * data, read and use the file entirely within a `@TaskAction` or [org.gradle.workers.WorkAction.execute] body
 * instead.
 */
abstract class YamlValueSource : ValueSource<YamlValue, YamlValueSource.Parameters> {
    /**
     * Parameters for [YamlValueSource].
     */
    interface Parameters : ValueSourceParameters {
        /**
         * The YAML input file.
         */
        val inputFile: RegularFileProperty
    }

    override fun obtain(): YamlValue? {
        val file = parameters.inputFile.get().asFile
        if (!file.exists()) return null
        return try {
            file.inputStream().use { it.parseYaml() }
        } catch (e: IOException) {
            throw InvalidUserDataException("Cannot read YAML file ${file.absolutePath}: ${e.message}", e)
        } catch (e: YamlEngineException) {
            throw InvalidUserDataException("Invalid YAML in ${file.absolutePath}: ${e.message}", e)
        }
    }
}
