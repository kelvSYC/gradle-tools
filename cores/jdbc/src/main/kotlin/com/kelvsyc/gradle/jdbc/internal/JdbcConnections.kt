package com.kelvsyc.gradle.jdbc.internal

import com.kelvsyc.gradle.jdbc.JdbcConnectionParameters
import java.sql.Connection
import java.util.Properties

/** Opens connections from [JdbcConnectionParameters], for work actions and value sources alike. */
internal object JdbcConnections {
    private val RESERVED_KEYS = setOf("user", "password")

    /**
     * Connects with [settings], runs [block] with the connection and returns its result. The connection is closed
     * before the driver class loader, whether [block] returns or throws.
     *
     * @throws IllegalArgumentException if the connection properties have a `user` or `password` key
     */
    fun <T> withConnection(settings: JdbcConnectionParameters, block: (Connection) -> T): T {
        val extra = settings.connectionProperties.getOrElse(emptyMap())
        val reserved = extra.keys.filter { it.lowercase() in RESERVED_KEYS }
        require(reserved.isEmpty()) {
            "Connection properties $reserved are not allowed: set the user with 'user' and the password with 'passwordRef'."
        }
        val properties = Properties()
        properties.putAll(extra)
        settings.user.orNull?.let { properties.setProperty("user", it) }
        settings.passwordRef.orNull?.let { properties.setProperty("password", it.resolve()) }
        return IsolatedJdbcConnector(settings.driverClasspath.files).use { connector ->
            connector.connect(settings.url.get(), properties).use(block)
        }
    }
}
