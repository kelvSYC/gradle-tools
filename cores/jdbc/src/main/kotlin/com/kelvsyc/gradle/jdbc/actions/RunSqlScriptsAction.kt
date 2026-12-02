package com.kelvsyc.gradle.jdbc.actions

import com.kelvsyc.gradle.jdbc.AbstractJdbcWorkAction
import com.kelvsyc.gradle.jdbc.SqlScriptException
import com.kelvsyc.gradle.jdbc.internal.SqlScriptSplitter
import org.gradle.api.file.RegularFile
import org.gradle.api.logging.Logging
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import java.nio.charset.Charset
import java.sql.Connection
import java.sql.SQLException

/**
 * Runs SQL script files in order over one connection.
 *
 * Statements are split only on lines that consist solely of [Parameters.delimiter]; without one, each file is one
 * statement. SQL is never parsed. With [Parameters.autoCommit] each statement commits as it runs; without it, each file
 * runs in one transaction that commits after the file and rolls back if a statement fails.
 *
 * Submitted by [com.kelvsyc.gradle.jdbc.RunSqlScripts]. Not designed to be extended.
 *
 * @throws SqlScriptException if a statement fails
 */
abstract class RunSqlScriptsAction : AbstractJdbcWorkAction<RunSqlScriptsAction.Parameters>() {
    /**
     * Parameters of [RunSqlScriptsAction].
     */
    interface Parameters : AbstractJdbcWorkAction.Parameters {
        /** The scripts, in the order to run them. */
        val scripts: ListProperty<RegularFile>

        /** The delimiter line separating statements; optional. Without it, each file is one statement. */
        val delimiter: Property<String>

        /** Whether each statement commits as it runs (`true`) or each file is one transaction (`false`). */
        val autoCommit: Property<Boolean>

        /** The scripts' character encoding name, such as `UTF-8`. */
        val encoding: Property<String>
    }

    override fun execute(connection: Connection) {
        val autoCommit = parameters.autoCommit.get()
        val charset = Charset.forName(parameters.encoding.get())
        connection.autoCommit = autoCommit
        parameters.scripts.get().map { it.asFile }.forEach { file ->
            val statements = SqlScriptSplitter.split(file.readText(charset), parameters.delimiter.orNull)
            statements.forEachIndexed { index, statement ->
                try {
                    connection.createStatement().use { it.execute(statement.text) }
                } catch (e: SQLException) {
                    if (!autoCommit) connection.rollback()
                    throw SqlScriptException(file, index + 1, statement.startLine, e)
                }
            }
            if (!autoCommit) connection.commit()
            logger.info("Ran {} statement(s) from {}", statements.size, file)
        }
    }

    private companion object {
        val logger = Logging.getLogger(RunSqlScriptsAction::class.java)
    }
}
