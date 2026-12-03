package com.kelvsyc.gradle.toml

import com.kelvsyc.gradle.toml.internal.at
import com.kelvsyc.gradle.toml.internal.toTomlTableOrThrow
import org.gradle.api.provider.Provider
import org.tomlj.Toml
import java.time.temporal.TemporalAccessor

/**
 * Returns a [Provider] that lazily parses this string provider's value as TOML.
 *
 * Absent if this provider is absent. Querying the result fails with an [org.gradle.api.InvalidUserDataException]
 * listing every parse error if the string is not valid TOML.
 */
fun Provider<String>.parseToml(): Provider<TomlTable> = map { Toml.parse(it).toTomlTableOrThrow("string") }

private fun Provider<TomlTable>.valueAt(segments: Array<out String>): Provider<Any> = map { it.values.at(segments) }

/**
 * Returns a [Provider] providing the text of the scalar at the given path segments, or absent if the path does not
 * resolve to a scalar.
 *
 * Strings are returned as is; numbers and booleans as their `toString()`; dates and times in ISO-8601 form.
 * Each segment is one key (a quoted key containing dots is one segment) or an array index.
 */
fun Provider<TomlTable>.stringAt(vararg segments: String): Provider<String> = valueAt(segments).map {
    when (it) {
        is String -> it
        is Number, is Boolean, is TemporalAccessor -> it.toString()
        else -> null
    }
}

/**
 * Returns a [Provider] providing the integer at the given path segments, or absent if the path does not resolve to an
 * integer that fits in an [Int].
 */
fun Provider<TomlTable>.intAt(vararg segments: String): Provider<Int> = valueAt(segments).map {
    (it as? Long)?.takeIf { value -> value in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt()
}

/**
 * Returns a [Provider] providing the integer at the given path segments, or absent if the path does not resolve to an
 * integer.
 */
fun Provider<TomlTable>.longAt(vararg segments: String): Provider<Long> = valueAt(segments).map { it as? Long }

/**
 * Returns a [Provider] providing the number at the given path segments as a [Double], or absent if the path does not
 * resolve to a float or an integer.
 */
fun Provider<TomlTable>.doubleAt(vararg segments: String): Provider<Double> = valueAt(segments).map {
    when (it) {
        is Double -> it
        is Long -> it.toDouble()
        else -> null
    }
}

/**
 * Returns a [Provider] providing the boolean at the given path segments, or absent if the path does not resolve to a
 * boolean.
 */
fun Provider<TomlTable>.booleanAt(vararg segments: String): Provider<Boolean> =
    valueAt(segments).map { it as? Boolean }

/**
 * Returns a [Provider] providing the table at the given path segments, or absent if the path does not resolve to a
 * table.
 */
fun Provider<TomlTable>.tableAt(vararg segments: String): Provider<TomlTable> = valueAt(segments).map {
    @Suppress("UNCHECKED_CAST")
    (it as? Map<String, Any?>)?.let(::TomlTable)
}

/**
 * Returns a [Provider] providing the array at the given path segments, or absent if the path does not resolve to an
 * array.
 */
fun Provider<TomlTable>.arrayAt(vararg segments: String): Provider<List<Any?>> = valueAt(segments).map { it as? List<Any?> }
