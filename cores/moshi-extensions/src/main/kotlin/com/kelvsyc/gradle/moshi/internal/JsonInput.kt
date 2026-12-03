package com.kelvsyc.gradle.moshi.internal

import com.kelvsyc.kotlin.moshi.JsonPath
import com.kelvsyc.kotlin.moshi.JsonValue
import com.kelvsyc.kotlin.moshi.JsonValueAdapter
import com.squareup.moshi.JsonDataException
import com.squareup.moshi.JsonReader
import okio.Buffer
import okio.BufferedSource
import okio.buffer
import okio.source
import org.gradle.api.InvalidUserDataException
import java.io.File
import java.io.IOException

/**
 * Parses [file] as JSON: `null` if it does not exist, [InvalidUserDataException] if it cannot be read or parsed.
 */
internal fun readJsonFile(file: File): JsonValue? {
    if (!file.exists()) return null
    return parseOrThrow("JSON file ${file.absolutePath}") { file.source().buffer().use(::parseWholeDocument) }
}

/**
 * Parses [text] as JSON, throwing [InvalidUserDataException] if it is not valid JSON.
 */
internal fun parseJsonOrThrow(text: String): JsonValue =
    parseOrThrow("JSON string") { Buffer().writeUtf8(text).use(::parseWholeDocument) }

// kotlin-tools' parseJson stops after the first value; like Moshi's own JsonAdapter.fromJson(String), require that
// nothing but whitespace follows it.
private fun parseWholeDocument(source: BufferedSource): JsonValue = JsonReader.of(source).use { reader ->
    val value = JsonValueAdapter().fromJson(reader)
    if (reader.peek() != JsonReader.Token.END_DOCUMENT) {
        throw JsonDataException("Unexpected content after the JSON value at path ${reader.path}")
    }
    value
}

/**
 * Parses a JSON path [expression], throwing [InvalidUserDataException] if it is malformed.
 */
internal fun parseJsonPathOrThrow(expression: String): JsonPath = try {
    JsonPath.parse(expression)
} catch (e: IllegalArgumentException) {
    throw InvalidUserDataException("Invalid JSON path expression \"$expression\": ${e.message}", e)
}

// Moshi reports syntax errors (and an empty input) as IOException subtypes and structural errors as JsonDataException.
private fun parseOrThrow(source: String, parse: () -> JsonValue): JsonValue = try {
    parse()
} catch (e: IOException) {
    throw InvalidUserDataException("Cannot read $source: ${e.message}", e)
} catch (e: JsonDataException) {
    throw InvalidUserDataException("Invalid $source: ${e.message}", e)
}
