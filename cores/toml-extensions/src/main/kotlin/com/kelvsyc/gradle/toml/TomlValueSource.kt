package com.kelvsyc.gradle.toml

import com.kelvsyc.gradle.toml.internal.toTomlTableOrThrow
import org.gradle.api.InvalidUserDataException
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import org.tomlj.Toml
import java.io.IOException

/**
 * Gradle [ValueSource] that provides a [TomlTable] parsed from a TOML file.
 *
 * **Missing and malformed input:** if the input file does not exist, no value is provided. If the file exists but is
 * malformed or cannot be read, the build fails with an [InvalidUserDataException] naming the file and listing every
 * parse error.
 *
 * **Configuration cache and sensitive files:** Gradle serializes the entire [TomlTable] to the configuration cache in
 * plaintext when the cache is written. If the TOML file contains sensitive values — passwords, tokens, API keys —
 * those values will be stored in `.gradle/configuration-cache/`. This applies regardless of how the resulting
 * [org.gradle.api.provider.Provider] is stored: a task `@Input`, `@get:Internal`, or private `val` all cause
 * `obtain()` to run at configuration time and the result to be cached. For files containing sensitive data, read and
 * use the file entirely within a `@TaskAction` or [org.gradle.workers.WorkAction.execute] body instead.
 */
abstract class TomlValueSource : ValueSource<TomlTable, TomlValueSource.Parameters> {
    /**
     * Parameters for [TomlValueSource].
     */
    interface Parameters : ValueSourceParameters {
        /**
         * The TOML input file.
         */
        val inputFile: RegularFileProperty
    }

    override fun obtain(): TomlTable? {
        val file = parameters.inputFile.get().asFile
        if (!file.exists()) return null
        val result = try {
            Toml.parse(file.toPath())
        } catch (e: IOException) {
            throw InvalidUserDataException("Cannot read TOML file ${file.absolutePath}: ${e.message}", e)
        }
        return result.toTomlTableOrThrow(file.absolutePath)
    }
}
