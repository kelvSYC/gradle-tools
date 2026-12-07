package com.kelvsyc.gradle.hocon.internal

import com.kelvsyc.gradle.hocon.HoconObject
import com.typesafe.config.Config
import com.typesafe.config.ConfigException
import com.typesafe.config.ConfigList
import com.typesafe.config.ConfigObject
import com.typesafe.config.ConfigResolveOptions
import com.typesafe.config.ConfigValue
import org.gradle.api.InvalidUserDataException
import java.util.Collections

/**
 * Resolves the configuration parsed by [parse], reading only [allowedEnvironmentVariables] from the environment, and
 * converts it to a [HoconObject], or throws
 * [InvalidUserDataException] if parsing or resolution fails.
 *
 * @param source names the input in the error message
 */
internal fun parseHoconOrThrow(
    source: String,
    allowedEnvironmentVariables: Set<String>,
    parse: () -> Config,
): HoconObject = try {
    val resolveOptions = ConfigResolveOptions.defaults()
        .setUseSystemEnvironment(false)
        .appendResolver(AllowlistResolver(allowedEnvironmentVariables))
    HoconObject(parse().resolve(resolveOptions).root().toPlainMap())
} catch (e: ConfigException) {
    throw InvalidUserDataException("Invalid HOCON in $source: ${e.message}", e)
}

// HOCON objects are unordered, and includes, merges and substitutions leave no single document order, so keys are
// sorted by name, as Typesafe Config renders them.
private fun ConfigObject.toPlainMap(): Map<String, Any?> = Collections.unmodifiableMap(
    entries.sortedBy { it.key }.associateTo(LinkedHashMap()) { it.key to it.value.toPlain() },
)

private fun ConfigValue.toPlain(): Any? = when (this) {
    is ConfigObject -> toPlainMap()
    is ConfigList -> Collections.unmodifiableList(map { it.toPlain() })
    else -> when (val value = unwrapped()) {
        is Number -> toPlainNumber(value)
        else -> value
    }
}

private const val TEXT_KEY = "v"

// A number whose text does not survive the round trip (1.10, 007) is kept as its text, as Typesafe's getString would
// return it; the numeric accessors still parse it.
private fun ConfigValue.toPlainNumber(value: Number): Any {
    val number: Any = when (value) {
        is Int -> value.toLong()
        is Long, is Double -> value
        else -> value.toDouble()
    }
    val text = atKey(TEXT_KEY).getString(TEXT_KEY)
    return if (text == number.toString()) number else text
}
