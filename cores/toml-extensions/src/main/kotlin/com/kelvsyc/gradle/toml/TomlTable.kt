package com.kelvsyc.gradle.toml

import java.io.Serializable

/**
 * A parsed TOML table.
 *
 * [values] holds plain Kotlin types only: nested tables as `Map<String, Any?>`, arrays as `List<Any?>`, and scalars as
 * [String], [Long], [Double], [Boolean], or the `java.time` types [java.time.OffsetDateTime],
 * [java.time.LocalDateTime], [java.time.LocalDate] and [java.time.LocalTime]. Keys keep their order in the document.
 * The maps and lists are read-only.
 *
 * Read values with the path accessors on `Provider<TomlTable>`, such as [stringAt] and [tableAt].
 *
 * @property values the table's entries
 */
data class TomlTable(val values: Map<String, Any?>) : Serializable {
    private companion object {
        private const val serialVersionUID = 1L
    }
}
