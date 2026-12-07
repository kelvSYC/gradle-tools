package com.kelvsyc.gradle.hocon

import java.io.Serializable

/**
 * A parsed and resolved HOCON object.
 *
 * [values] holds plain Kotlin types only: nested objects as `Map<String, Any?>`, lists as `List<Any?>`, and scalars as
 * [String], [Long], [Double], [Boolean], or `null` for a HOCON `null`. A number whose text does not survive conversion
 * (`1.10`, `007`) is kept as its text, a [String]. Keys are sorted by name: HOCON objects are unordered, and includes,
 * merges and substitutions leave no single document order. The maps and lists are read-only.
 *
 * Read values with the path accessors on `Provider<HoconObject>`, such as [stringAt] and [objectAt].
 *
 * @property values the object's entries
 */
data class HoconObject(val values: Map<String, Any?>) : Serializable {
    private companion object {
        private const val serialVersionUID = 1L
    }
}
