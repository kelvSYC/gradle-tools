package com.kelvsyc.gradle.jdbc

import org.gradle.api.model.ObjectFactory
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction
import javax.inject.Inject

/** A JDBC task for tests: its action copies the connection settings into [recorded] instead of submitting work. */
abstract class RecordingJdbcTask : AbstractJdbcTask() {
    /** The parameters the last action filled in. */
    @get:Internal
    var recorded: AbstractJdbcWorkAction.Parameters? = null

    /** Copies the connection settings into a fresh parameters instance. */
    @TaskAction
    fun record() {
        val parameters = objects.newInstance(AbstractJdbcWorkAction.Parameters::class.java)
        parameters.connectionFrom(this)
        recorded = parameters
    }

    @get:Inject
    protected abstract val objects: ObjectFactory
}
