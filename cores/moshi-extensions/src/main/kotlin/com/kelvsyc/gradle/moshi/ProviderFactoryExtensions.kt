package com.kelvsyc.gradle.moshi

import com.kelvsyc.kotlin.moshi.JsonValue
import org.gradle.api.file.RegularFile
import org.gradle.api.provider.Provider
import org.gradle.api.provider.ProviderFactory

/**
 * Returns a [Provider] providing a [JsonValue] tree parsed from a JSON file.
 *
 * @param file the JSON file to parse
 * @see JsonValueSource
 */
fun ProviderFactory.jsonFile(file: RegularFile): Provider<JsonValue> = of(JsonValueSource::class.java) {
    parameters.inputFile.set(file)
}

/**
 * Returns a [Provider] providing a [JsonValue] tree parsed from a JSON file.
 *
 * @param file a provider for the JSON file to parse
 * @see JsonValueSource
 */
fun ProviderFactory.jsonFile(file: Provider<RegularFile>): Provider<JsonValue> = of(JsonValueSource::class.java) {
    parameters.inputFile.set(file)
}

/**
 * Returns a [Provider] providing a string value extracted from a JSON file using a JsonPath
 * expression.
 *
 * @param file the JSON file to parse
 * @param jsonPath the JsonPath expression to evaluate
 * @see JsonPathValueSource
 */
fun ProviderFactory.jsonPath(file: RegularFile, jsonPath: String): Provider<String> =
    of(JsonPathValueSource::class.java) {
        parameters.inputFile.set(file)
        parameters.jsonPath.set(jsonPath)
    }

/**
 * Returns a [Provider] providing a string value extracted from a JSON file using a JsonPath
 * expression.
 *
 * @param file a provider for the JSON file to parse
 * @param jsonPath the JsonPath expression to evaluate
 * @see JsonPathValueSource
 */
fun ProviderFactory.jsonPath(file: Provider<RegularFile>, jsonPath: String): Provider<String> =
    of(JsonPathValueSource::class.java) {
        parameters.inputFile.set(file)
        parameters.jsonPath.set(jsonPath)
    }

/**
 * Returns a [Provider] providing a string value extracted from a JSON file using a JsonPath
 * expression.
 *
 * @param file the JSON file to parse
 * @param jsonPath a provider for the JsonPath expression to evaluate
 * @see JsonPathValueSource
 */
fun ProviderFactory.jsonPath(file: RegularFile, jsonPath: Provider<String>): Provider<String> =
    of(JsonPathValueSource::class.java) {
        parameters.inputFile.set(file)
        parameters.jsonPath.set(jsonPath)
    }

/**
 * Returns a [Provider] providing a string value extracted from a JSON file using a JsonPath
 * expression.
 *
 * @param file a provider for the JSON file to parse
 * @param jsonPath a provider for the JsonPath expression to evaluate
 * @see JsonPathValueSource
 */
fun ProviderFactory.jsonPath(file: Provider<RegularFile>, jsonPath: Provider<String>): Provider<String> =
    of(JsonPathValueSource::class.java) {
        parameters.inputFile.set(file)
        parameters.jsonPath.set(jsonPath)
    }
