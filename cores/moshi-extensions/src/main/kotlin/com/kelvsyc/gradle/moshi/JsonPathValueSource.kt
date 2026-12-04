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
 * **Configuration cache and sensitive values:** the result is computed when it is first needed and is not stored in
 * the configuration cache, unless something reads it during configuration (`get()` in a build script or a plugin's
 * `apply`). As a task `@Input` it is also recorded in plaintext in Gradle's execution history. For a sensitive value,
 * wire the provider into an `@Internal` task property, a worker parameter or a build service parameter, and read it
 * only during execution. See
 * [Sensitive values](https://github.com/kelvSYC/gradle-tools/blob/main/docs/sensitive-values.md).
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
