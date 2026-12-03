package com.kelvsyc.gradle.jdbc

import com.kelvsyc.gradle.clients.CredentialReference
import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.Optional
import org.gradle.work.DisableCachingByDefault
import org.gradle.workers.WorkerExecutor
import javax.inject.Inject

/**
 * Base for tasks that run JDBC work: it holds the connection settings, and a subclass's task action submits an
 * [AbstractJdbcWorkAction] to [workerExecutor] and fills its parameters with [connectionFrom].
 *
 * The `com.kelvsyc.gradle.jdbc` plugin adds the `jdbcDriverClasspath` configuration to [driverClasspath] of every task
 * of this type. A task that declares no outputs, like [RunSqlScripts], runs every time. A subclass that declares outputs
 * is up to date when its inputs and outputs are unchanged, although Gradle cannot see the database's state: if its
 * outputs depend on that state, it should add `outputs.upToDateWhen { false }`.
 *
 * Designed to be extended. Takes no constructor parameters; [workerExecutor] is available to subclasses.
 */
@DisableCachingByDefault(because = "Works on database state, which Gradle cannot see")
abstract class AbstractJdbcTask : DefaultTask() {
    /** The JDBC driver and anything it needs. */
    @get:Classpath
    abstract val driverClasspath: ConfigurableFileCollection

    /** The JDBC URL. A password embedded in it is stored in the configuration cache; use [passwordRef] instead. */
    @get:Input
    abstract val url: Property<String>

    /** The user name; optional. */
    @get:Input
    @get:Optional
    abstract val user: Property<String>

    /**
     * Where to read the password at execution time; optional. Not a task input: it is a reference, not the secret,
     * and changing where the password comes from is no reason to run again.
     */
    @get:Internal
    abstract val passwordRef: Property<CredentialReference>

    /** Further driver properties; `user` and `password` keys are rejected. Not secret-safe. */
    @get:Input
    abstract val connectionProperties: MapProperty<String, String>

    /** The worker executor, for subclasses to submit their action. */
    @get:Inject
    protected abstract val workerExecutor: WorkerExecutor

    /** Copies [task]'s connection settings into these work action or value source parameters. */
    protected fun JdbcConnectionParameters.connectionFrom(task: AbstractJdbcTask) {
        driverClasspath.from(task.driverClasspath)
        url.set(task.url)
        user.set(task.user)
        passwordRef.set(task.passwordRef)
        connectionProperties.set(task.connectionProperties)
    }
}
