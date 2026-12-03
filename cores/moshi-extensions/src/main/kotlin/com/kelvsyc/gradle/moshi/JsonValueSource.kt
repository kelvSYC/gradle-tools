package com.kelvsyc.gradle.moshi

import com.kelvsyc.kotlin.moshi.JsonValue
import com.kelvsyc.gradle.moshi.internal.readJsonFile
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters

/**
 * Gradle [ValueSource] that provides a [JsonValue] tree parsed from a JSON file.
 *
 * **Missing and malformed input:** if the input file does not exist, no value is provided. If the file exists but is
 * malformed (including empty) or cannot be read, the build fails with an [org.gradle.api.InvalidUserDataException]
 * naming the file.
 *
 * **Configuration cache and sensitive files:** Gradle serializes the entire [JsonValue] result to the configuration
 * cache in plaintext when the cache is written. If the JSON file contains sensitive values — API keys, tokens,
 * passwords — those values will be stored in `.gradle/configuration-cache/`. This applies regardless of how the
 * resulting [org.gradle.api.provider.Provider] is stored: a task `@Input`, `@get:Internal`, or private `val` all
 * cause `obtain()` to run at configuration time and the parsed tree to be cached. For files containing sensitive
 * data, read and use the file entirely within a `@TaskAction` or [org.gradle.workers.WorkAction.execute] body
 * instead.
 */
abstract class JsonValueSource : ValueSource<JsonValue, JsonValueSource.Parameters> {
    /**
     * Parameters for [JsonValueSource].
     */
    interface Parameters : ValueSourceParameters {
        /**
         * The JSON input file.
         */
        val inputFile: RegularFileProperty
    }

    override fun obtain(): JsonValue? = readJsonFile(parameters.inputFile.get().asFile)
}
