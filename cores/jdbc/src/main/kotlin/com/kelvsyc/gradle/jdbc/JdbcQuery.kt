package com.kelvsyc.gradle.jdbc

import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import java.math.BigDecimal
import java.sql.Connection

/**
 * Runs one query and returns its rows: one map per row, in result order, from column label to the column's value as
 * a string (SQL `NULL` as `null`). No rows give an empty list. Column labels are what the driver reports: H2 and Oracle
 * report unquoted identifiers in upper case (`select version` gives `VERSION`), PostgreSQL in lower case; a quoted alias
 * (`select version as "version"`) gives an exact label.
 *
 * Every value goes into the query as a bound parameter: write `?` in [Parameters.query] and add the values to
 * [Parameters.parameters], never into the query text. See [AbstractJdbcValueSource] for when the query runs and why
 * secrets must not be read this way. Usually created with the `jdbc` extension's `query { }`.
 *
 * Not designed to be extended; to read other value types, extend [AbstractJdbcValueSource].
 *
 * @throws IllegalArgumentException if a parameter has an unsupported type (before connecting)
 * @throws IllegalStateException if two columns have the same label
 */
abstract class JdbcQuery : AbstractJdbcValueSource<List<Map<String, String?>>, JdbcQuery.Parameters>() {
    /**
     * Parameters of [JdbcQuery].
     */
    interface Parameters : AbstractJdbcValueSource.Parameters {
        /** The SQL query, with a `?` placeholder for each value in [parameters]. Never paste values into it. */
        val query: Property<String>

        /**
         * The values bound to the query's placeholders, in order, with `PreparedStatement.setObject`. Accepted types:
         * `String`, `Int`, `Long`, `Short`, `Byte`, `Double`, `Float`, `java.math.BigDecimal` and `Boolean`. Gradle does
         * not accept `null` elements; write `is null` in the query instead.
         */
        val parameters: ListProperty<Any>
    }

    final override fun validate() {
        parameters.parameters.getOrElse(emptyList()).forEachIndexed { index, value ->
            require(SUPPORTED_TYPES.any { it.isInstance(value) }) {
                "parameters[$index] has unsupported type ${value.javaClass.simpleName}; supported: " +
                    SUPPORTED_TYPES.joinToString(", ") { it.simpleName }
            }
        }
    }

    final override fun obtain(connection: Connection): List<Map<String, String?>> =
        connection.prepareStatement(parameters.query.get()).use { statement ->
            parameters.parameters.getOrElse(emptyList()).forEachIndexed { index, value ->
                statement.setObject(index + 1, value)
            }
            statement.executeQuery().use { rows ->
                val meta = rows.metaData
                val labels = (1..meta.columnCount).map { meta.getColumnLabel(it) }
                val duplicates = labels.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
                check(duplicates.isEmpty()) { "The query returns several columns labelled $duplicates; alias them apart." }
                buildList {
                    while (rows.next()) {
                        add(labels.withIndex().associateTo(LinkedHashMap()) { (i, label) -> label to rows.getString(i + 1) })
                    }
                }
            }
        }

    private companion object {
        val SUPPORTED_TYPES: List<Class<*>> = listOf(
            String::class.java,
            Int::class.javaObjectType,
            Long::class.javaObjectType,
            Short::class.javaObjectType,
            Byte::class.javaObjectType,
            Double::class.javaObjectType,
            Float::class.javaObjectType,
            BigDecimal::class.java,
            Boolean::class.javaObjectType,
        )
    }
}
