package com.kelvsyc.gradle.jdbc

import com.kelvsyc.gradle.clients.CredentialReference
import com.kelvsyc.gradle.jdbc.internal.IsolatedJdbcConnector
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.workers.WorkAction
import org.gradle.workers.WorkParameters
import java.sql.Connection
import java.util.Properties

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
     * Connection settings of [AbstractJdbcWorkAction].
     */
    interface Parameters : WorkParameters {
        /** The JDBC driver and anything it needs; usually the `jdbcDriverClasspath` configuration. */
        val driverClasspath: ConfigurableFileCollection

        /** The JDBC URL. */
        val url: Property<String>

        /** The user name passed to the driver as `user`; optional. */
        val user: Property<String>

        /** Where to read the password at execution time, passed to the driver as `password`; optional. */
        val passwordRef: Property<CredentialReference>

        /**
         * Further driver properties; optional. The keys `user` and `password` (in any case) are rejected: use [user]
         * and [passwordRef]. These values are not secret-safe.
         */
        val connectionProperties: MapProperty<String, String>
    }

    /**
     * Connects and runs [execute] with the connection, then closes it.
     *
     * @throws IllegalArgumentException if [Parameters.connectionProperties] has a `user` or `password` key
     * @throws JdbcDriverNotFoundException if no driver on the classpath accepts the URL
     */
    final override fun execute() {
        val settings = parameters
        val extra = settings.connectionProperties.getOrElse(emptyMap())
        val reserved = extra.keys.filter { it.lowercase() in RESERVED_KEYS }
        require(reserved.isEmpty()) {
            "Connection properties $reserved are not allowed: set the user with 'user' and the password with 'passwordRef'."
        }
        val properties = Properties()
        properties.putAll(extra)
        settings.user.orNull?.let { properties.setProperty("user", it) }
        settings.passwordRef.orNull?.let { properties.setProperty("password", it.resolve()) }
        IsolatedJdbcConnector(settings.driverClasspath.files).use { connector ->
            connector.connect(settings.url.get(), properties).use { execute(it) }
        }
    }

    /**
     * The work, with an open [connection] that is closed when this returns or throws. Do not keep the connection or
     * anything obtained from it beyond this call.
     */
    protected abstract fun execute(connection: Connection)

    private companion object {
        val RESERVED_KEYS = setOf("user", "password")
    }
}
