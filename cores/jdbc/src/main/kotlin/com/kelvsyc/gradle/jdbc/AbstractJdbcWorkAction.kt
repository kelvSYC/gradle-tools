package com.kelvsyc.gradle.jdbc

import com.kelvsyc.gradle.jdbc.internal.JdbcConnections
import org.gradle.workers.WorkAction
import org.gradle.workers.WorkParameters
import java.sql.Connection

/**
 * Base for work actions that use a JDBC connection: implement [execute] with a [Connection].
 *
 * The action loads the JDBC driver from [Parameters.driverClasspath] in a class loader of its own, finds it through
 * `META-INF/services/java.sql.Driver` (so the driver must be JDBC 4) and connects without `java.sql.DriverManager`.
 * Submit it to any work queue: the queue's isolation mode only decides where it runs, and the queue's classpath needs
 * nothing. Each execution opens its own connection and closes it, and the class loader, when [execute] returns or
 * throws; nothing is pooled or shared between actions.
 *
 * Designed to be extended. Subclasses extend [Parameters] with their own parameters.
 *
 * @param P the parameters type
 */
abstract class AbstractJdbcWorkAction<P : AbstractJdbcWorkAction.Parameters> : WorkAction<P> {
    /**
     * Parameters of [AbstractJdbcWorkAction]: the connection settings of [JdbcConnectionParameters]. Subclasses extend
     * it with their own.
     */
    interface Parameters : WorkParameters, JdbcConnectionParameters

    /**
     * Connects and runs [execute] with the connection, then closes it.
     *
     * @throws IllegalArgumentException if [Parameters.connectionProperties] has a `user` or `password` key
     * @throws JdbcDriverNotFoundException if no driver on the classpath accepts the URL
     */
    final override fun execute() {
        JdbcConnections.withConnection(parameters) { execute(it) }
    }

    /**
     * The work, with an open [connection] that is closed when this returns or throws. Do not keep the connection or
     * anything obtained from it beyond this call.
     */
    protected abstract fun execute(connection: Connection)
}
