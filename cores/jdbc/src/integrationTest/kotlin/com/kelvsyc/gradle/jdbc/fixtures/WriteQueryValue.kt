package com.kelvsyc.gradle.jdbc.fixtures

import com.kelvsyc.gradle.jdbc.AbstractJdbcTask
import com.kelvsyc.gradle.jdbc.AbstractJdbcWorkAction
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction
import java.sql.Connection

/** Writes the first column of the first row of [query] to [outputFile]: the refresh task of the README's exit recipe. */
abstract class WriteQueryValue : AbstractJdbcTask() {
    /** The query; a constant, with no values pasted in. */
    @get:Input
    abstract val query: Property<String>

    /** Where to write the value. */
    @get:OutputFile
    abstract val outputFile: RegularFileProperty

    /** Submits [WriteQueryValueAction]. */
    @TaskAction
    fun write() {
        workerExecutor.noIsolation().submit(WriteQueryValueAction::class.java) {
            connectionFrom(this@WriteQueryValue)
            query.set(this@WriteQueryValue.query)
            outputFile.set(this@WriteQueryValue.outputFile)
        }
    }
}

/** The action of [WriteQueryValue]. */
abstract class WriteQueryValueAction : AbstractJdbcWorkAction<WriteQueryValueAction.Parameters>() {
    /** Parameters of [WriteQueryValueAction]. */
    interface Parameters : AbstractJdbcWorkAction.Parameters {
        /** The query. */
        val query: Property<String>

        /** Where to write the value. */
        val outputFile: RegularFileProperty
    }

    override fun execute(connection: Connection) {
        connection.prepareStatement(parameters.query.get()).use { statement ->
            statement.executeQuery().use { rows ->
                rows.next()
                parameters.outputFile.get().asFile.writeText(rows.getString(1))
            }
        }
    }
}
