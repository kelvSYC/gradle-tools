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
        val rs = connection.createStatement().executeQuery("select count(*) from ${parameters.table.get()}")
        rs.next()
        parameters.outputFile.get().asFile.writeText(rs.getInt(1).toString())
    }
}
