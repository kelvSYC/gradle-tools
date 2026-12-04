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
 * **Configuration cache and sensitive values:** the result is computed when it is first needed and is not stored in
 * the configuration cache, unless something reads it during configuration (`get()` in a build script or a plugin's
 * `apply`). As a task `@Input` it is also recorded in plaintext in Gradle's execution history. For a sensitive value,
 * wire the provider into an `@Internal` task property, a worker parameter or a build service parameter, and read it
 * only during execution. See
 * [Sensitive values](https://github.com/kelvSYC/gradle-tools/blob/main/docs/sensitive-values.md).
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
