package com.kelvsyc.gradle.moshi

import com.kelvsyc.gradle.moshi.internal.parseJsonPathOrThrow
import com.kelvsyc.gradle.moshi.internal.readJsonFile
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters

/**
 * Gradle [ValueSource] that extracts a single string value from a JSON file using a JsonPath
 * expression.
 *
 * The matched value is coerced to a string: strings are returned directly, numbers and booleans
 * are converted via [toString], and nulls or non-scalar values result in no value being provided.
 *
 * If the path matches zero or multiple nodes, no value is provided; a malformed path expression fails the build with
 * an [org.gradle.api.InvalidUserDataException].
 *
 * **Missing and malformed input:** if the input file does not exist, no value is provided. If the file exists but is
 * malformed (including empty) or cannot be read, the build fails with an [org.gradle.api.InvalidUserDataException]
 * naming the file.
 *
 * **Configuration cache and sensitive files:** Gradle serializes the result to the configuration cache in plaintext
 * when the cache is written. If the value is sensitive — a password, token or API key — it will be stored in
 * `.gradle/configuration-cache/`. This applies regardless of how the resulting [org.gradle.api.provider.Provider] is
 * stored: a task `@Input`, `@get:Internal`, or private `val` all cause `obtain()` to run at configuration time and the
 * result to be cached. For files containing sensitive data, read and use the file entirely within a `@TaskAction` or
 * [org.gradle.workers.WorkAction.execute] body instead.
 */
abstract class JsonPathValueSource : ValueSource<String, JsonPathValueSource.Parameters> {
    /**
     * Parameters for [JsonPathValueSource].
     */
    interface Parameters : ValueSourceParameters {
        /**
         * The JSON input file.
         */
        val inputFile: RegularFileProperty

        /**
         * The JsonPath expression to evaluate.
         */
        val jsonPath: Property<String>
    }

    override fun obtain(): String? {
        val path = parseJsonPathOrThrow(parameters.jsonPath.get())
        val result = readJsonFile(parameters.inputFile.get().asFile)?.let(path::queryOne)
        return result?.asString() ?: result?.asNumber()?.toString() ?: result?.asBoolean()?.toString()
    }
}
