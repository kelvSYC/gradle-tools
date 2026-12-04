package com.kelvsyc.gradle.jdbc

import com.kelvsyc.gradle.jdbc.actions.RunSqlScriptsAction
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.ProjectLayout
import org.gradle.api.file.RegularFile
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault
import javax.inject.Inject

/**
 * Runs SQL script files against a database, in the order of [scripts], with [RunSqlScriptsAction].
 *
 * Statements are split only on lines consisting solely of [delimiter] (such as `/` or `GO`, ignoring case and
 * surrounding whitespace); without one, each file is sent to the driver as one statement. SQL is never parsed, so
 * dialect-aware splitting (semicolons, `$$` quoting, PL/SQL blocks) is out of scope: use Flyway or Liquibase for that.
 *
 * Abstract only so that Gradle can generate its managed properties; not designed to be extended. To write your own
 * JDBC task, extend [AbstractJdbcTask].
 */
@DisableCachingByDefault(because = "Works on database state, which Gradle cannot see")
abstract class RunSqlScripts @Inject constructor(private val layout: ProjectLayout) : AbstractJdbcTask() {
    /** The scripts, run in this collection's order. */
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val scripts: ConfigurableFileCollection

    /** The delimiter line separating statements; optional. Without it, each file is one statement. */
    @get:Input
    @get:Optional
    abstract val delimiter: Property<String>

    /**
     * Whether each statement commits as it runs (default `true`, safe for DDL on databases where DDL is not
     * transactional), or each file runs in one transaction that rolls back if a statement fails (`false`).
     */
    @get:Input
    abstract val autoCommit: Property<Boolean>

    /** The scripts' character encoding name (default `UTF-8`). */
    @get:Input
    abstract val encoding: Property<String>

    init {
        autoCommit.convention(true)
        encoding.convention("UTF-8")
    }

    /** Submits the scripts to [RunSqlScriptsAction]. */
    @TaskAction
    fun run() {
        val files = scripts.files.map { layout.projectDirectory.file(it.absolutePath) }
        workerExecutor.noIsolation().submit(RunSqlScriptsAction::class.java) { configure(this, files) }
    }

    /** Copies this task's properties, and the [files] resolved from [scripts], to [params]. Internal: exposed for tests. */
    internal fun configure(params: RunSqlScriptsAction.Parameters, files: List<RegularFile>) {
        params.connectionFrom(this)
        params.scripts.set(files)
        params.delimiter.set(delimiter)
        params.autoCommit.set(autoCommit)
        params.encoding.set(encoding)
    }
}
