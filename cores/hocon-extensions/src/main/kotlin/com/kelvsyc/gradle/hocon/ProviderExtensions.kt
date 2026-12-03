package com.kelvsyc.gradle.hocon

import com.kelvsyc.gradle.hocon.internal.ConfinedIncluder
import com.kelvsyc.gradle.hocon.internal.at
import com.kelvsyc.gradle.hocon.internal.parseHoconOrThrow
import com.typesafe.config.ConfigFactory
import com.typesafe.config.ConfigParseOptions
import org.gradle.api.provider.Provider

private val TRUE_STRINGS = setOf("true", "yes", "on")
private val FALSE_STRINGS = setOf("false", "no", "off")

/**
 * Returns a [Provider] that lazily parses this string provider's value as HOCON and resolves its substitutions.
 *
 * Absent if this provider is absent. Querying the result fails with an [org.gradle.api.InvalidUserDataException] if
 * the string is not valid HOCON, a required substitution cannot be resolved, it contains an `include` (a string has no
 * directory to resolve one against), or a substitution would read an environment variable that is set (a string has
 * no allowlist; use [hoconFile] for that).
 */
fun Provider<String>.parseHocon(): Provider<HoconObject> =
    map { text ->
        val options = ConfigParseOptions.defaults().setIncluder(ConfinedIncluder(null))
        parseHoconOrThrow("string", emptySet()) { ConfigFactory.parseString(text, options) }
    }

private fun Provider<HoconObject>.valueAt(segments: Array<out String>): Provider<Any> =
    map { it.values.at(segments) }

/**
 * Returns a [Provider] providing the text of the scalar at the given path segments, or absent if the path does not
 * resolve to a non-null scalar.
 *
 * Each segment is one key (a quoted key containing dots is one segment) or a list index.
 */
fun Provider<HoconObject>.stringAt(vararg segments: String): Provider<String> = valueAt(segments).map {
    when (it) {
        is String -> it
        is Number, is Boolean -> it.toString()
        else -> null
    }
}

/**
 * Returns a [Provider] providing the integer at the given path segments, or absent if the path does not resolve to an
 * integer, or a string holding one, that fits in an [Int].
 */
fun Provider<HoconObject>.intAt(vararg segments: String): Provider<Int> = valueAt(segments).map {
    it.asLong()?.takeIf { value -> value in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt()
}

/**
 * Returns a [Provider] providing the integer at the given path segments, or absent if the path does not resolve to an
 * integer or a string holding one.
 */
fun Provider<HoconObject>.longAt(vararg segments: String): Provider<Long> = valueAt(segments).map { it.asLong() }

/**
 * Returns a [Provider] providing the number at the given path segments as a [Double], or absent if the path does not
 * resolve to a number or a string holding one.
 */
fun Provider<HoconObject>.doubleAt(vararg segments: String): Provider<Double> = valueAt(segments).map {
    when (it) {
        is Double -> it
        is Long -> it.toDouble()
        is String -> it.toDoubleOrNull()
        else -> null
    }
}

/**
 * Returns a [Provider] providing the boolean at the given path segments, or absent if the path does not resolve to a
 * boolean or one of the strings HOCON converts to one (`true`, `yes`, `on`, `false`, `no`, `off`).
 */
fun Provider<HoconObject>.booleanAt(vararg segments: String): Provider<Boolean> = valueAt(segments).map {
    when (it) {
        is Boolean -> it
        in TRUE_STRINGS -> true
        in FALSE_STRINGS -> false
        else -> null
    }
}

/**
 * Returns a [Provider] providing the object at the given path segments, or absent if the path does not resolve to an
 * object.
 */
fun Provider<HoconObject>.objectAt(vararg segments: String): Provider<HoconObject> = valueAt(segments).map {
    @Suppress("UNCHECKED_CAST")
    (it as? Map<String, Any?>)?.let(::HoconObject)
}

/**
 * Returns a [Provider] providing the list at the given path segments, or absent if the path does not resolve to a
 * list.
 */
fun Provider<HoconObject>.listAt(vararg segments: String): Provider<List<Any?>> = valueAt(segments).map { it as? List<Any?> }

private fun Any.asLong(): Long? = when (this) {
    is Long -> this
    is String -> toLongOrNull()
    else -> null
}
