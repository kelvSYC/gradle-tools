package com.kelvsyc.gradle.jdbc.fixtures

import com.kelvsyc.gradle.jdbc.AbstractJdbcTask
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction

/** A user-style task on the bases: writes a table's row count to [outputFile]. */
abstract class CountRows : AbstractJdbcTask() {
    /** The table to count. */
    @get:Input
    abstract val table: Property<String>

    /** Where to write the count. */
    @get:OutputFile
    abstract val outputFile: RegularFileProperty

    init {
        // The count depends on the database, which Gradle cannot see.
        outputs.upToDateWhen { false }
    }

    /** Submits [CountRowsAction]. */
    @TaskAction
    fun count() {
        workerExecutor.noIsolation().submit(CountRowsAction::class.java) {
            connectionFrom(this@CountRows)
            table.set(this@CountRows.table)
            outputFile.set(this@CountRows.outputFile)
        }
    }
}
