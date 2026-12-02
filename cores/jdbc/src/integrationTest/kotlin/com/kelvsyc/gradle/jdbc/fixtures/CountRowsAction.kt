package com.kelvsyc.gradle.jdbc.fixtures

import com.kelvsyc.gradle.jdbc.AbstractJdbcWorkAction
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import java.sql.Connection

/** Writes the row count of [Parameters.table] to [Parameters.outputFile]. */
abstract class CountRowsAction : AbstractJdbcWorkAction<CountRowsAction.Parameters>() {
    /** Parameters of [CountRowsAction]. */
    interface Parameters : AbstractJdbcWorkAction.Parameters {
        /** The table to count. */
        val table: Property<String>

        /** Where to write the count. */
        val outputFile: RegularFileProperty
    }

    override fun execute(connection: Connection) {
        // A table name cannot be a bound parameter: check it against the tables this fixture supports instead.
        val table = parameters.table.get()
        require(table in COUNTABLE_TABLES) { "Unsupported table: $table" }
        connection.prepareStatement("select count(*) from $table").use { statement ->
            statement.executeQuery().use { rows ->
                rows.next()
                parameters.outputFile.get().asFile.writeText(rows.getInt(1).toString())
            }
        }
    }

    private companion object {
        val COUNTABLE_TABLES = setOf("t")
    }
}
