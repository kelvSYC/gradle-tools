package com.kelvsyc.gradle.jdbc

import com.kelvsyc.gradle.clients.CredentialReference
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property

/**
 * The settings of a JDBC connection, shared by the parameters of [AbstractJdbcWorkAction] and
 * [AbstractJdbcValueSource]. [AbstractJdbcTask.connectionFrom] fills them from a task.
 */
interface JdbcConnectionParameters {
    /** The JDBC driver and anything it needs; usually the `jdbcDriverClasspath` configuration. */
    val driverClasspath: ConfigurableFileCollection

    /** The JDBC URL. */
    val url: Property<String>

    /** The user name passed to the driver as `user`; optional. */
    val user: Property<String>

    /** Where to read the password when connecting, passed to the driver as `password`; optional. */
    val passwordRef: Property<CredentialReference>

    /**
     * Further driver properties; optional. The keys `user` and `password` (in any case) are rejected: use [user] and
     * [passwordRef]. These values are not secret-safe.
     */
    val connectionProperties: MapProperty<String, String>
}
