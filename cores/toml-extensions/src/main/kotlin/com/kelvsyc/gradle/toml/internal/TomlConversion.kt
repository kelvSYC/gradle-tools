package com.kelvsyc.gradle.toml.internal

import com.kelvsyc.gradle.toml.TomlTable
import org.gradle.api.InvalidUserDataException
import org.tomlj.TomlArray
import org.tomlj.TomlParseResult
import org.tomlj.TomlPosition
import java.util.Collections
import org.tomlj.TomlTable as TomljTable

/**
 * Converts a tomlj parse result to a [TomlTable], or throws [InvalidUserDataException] listing every parse error.
 *
 * @param source names the input in the error message
 */
internal fun TomlParseResult.toTomlTableOrThrow(source: String): TomlTable {
    if (hasErrors()) {
        throw InvalidUserDataException("Invalid TOML in $source:\n" + errors().joinToString("\n") { "  $it" })
    }
    return TomlTable(toPlainMap())
}

private val documentOrder = compareBy<TomlPosition>({ it.line() }, { it.column() })

// tomlj tables are hash-ordered; the input position restores document order.
private fun TomljTable.toPlainMap(): Map<String, Any?> = Collections.unmodifiableMap(
    keySet()
        .sortedWith(compareBy(nullsLast(documentOrder)) { key: String -> inputPositionOf(listOf(key)) })
        .associateWithTo(LinkedHashMap()) { toPlain(get(listOf(it))) },
)

private fun TomlArray.toPlainList(): List<Any?> =
    Collections.unmodifiableList((0 until size()).map { toPlain(get(it)) })

private fun toPlain(value: Any?): Any? = when (value) {
    is TomljTable -> value.toPlainMap()
    is TomlArray -> value.toPlainList()
    else -> value
}
