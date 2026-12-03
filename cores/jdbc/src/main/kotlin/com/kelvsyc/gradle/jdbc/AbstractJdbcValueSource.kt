package com.kelvsyc.gradle.jdbc

import com.kelvsyc.gradle.jdbc.internal.JdbcConnections
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import java.sql.Connection

/**
 * Base for value sources that read a value from a database: implement [obtain] with a [Connection].
 *
 * The driver is loaded and connected to as for [AbstractJdbcWorkAction]: from [Parameters.driverClasspath] in a class
 * loader of its own, without `java.sql.DriverManager`, and the connection and class loader are closed (and the drivers
 * cleaned up) when [obtain] returns or throws.
 *
 * **When the query runs depends on how the value is used.** A provider of this value source that is only wired into
 * task inputs is obtained when the task runs, and the configuration cache is reused across builds. Read during
 * configuration (`get()` in a build script or plugin), it is obtained again on every build to check the configuration
 * cache, and when the value has changed, the cache is discarded and the value obtained a second time while the build
 * is configured again. Prefer the lazy use.
 *
 * **Do not read secrets this way.** A value read during configuration is stored in the configuration cache, and one
 * wired into a task input is stored in Gradle's task history. [Parameters.passwordRef] keeps the connection password
 * out of both, not the values read.
 *
 * Designed to be extended. Subclasses extend [Parameters] with their own parameters.
 *
 * @param T the value type
 * @param P the parameters type
 */
abstract class AbstractJdbcValueSource<T : Any, P : AbstractJdbcValueSource.Parameters> : ValueSource<T, P> {
    /**
     * Parameters of [AbstractJdbcValueSource]: the connection settings of [JdbcConnectionParameters]. Subclasses extend
     * it with their own.
     */
    interface Parameters : ValueSourceParameters, JdbcConnectionParameters

    /**
     * Runs [validate], connects, and returns what [obtain] returns for the connection, then closes it.
     *
     * @throws IllegalArgumentException if [Parameters.connectionProperties] has a `user` or `password` key
     * @throws JdbcDriverNotFoundException if no driver on the classpath accepts the URL
     */
    final override fun obtain(): T? {
        validate()
        return JdbcConnections.withConnection(parameters) { obtain(it) }
    }

    /**
     * Checks the parameters before any connection is attempted, so that bad input fails without one. Does nothing by
     * default; subclasses override it to check their own parameters.
     */
    protected open fun validate() {
        // Nothing to check by default.
    }

    /**
     * Reads the value with an open [connection] that is closed when this returns or throws. Returns `null` for an
     * absent value. Do not keep the connection or anything obtained from it beyond this call.
     */
    protected abstract fun obtain(connection: Connection): T?
}
