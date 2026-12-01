package com.kelvsyc.gradle.jdbc.internal

import com.kelvsyc.gradle.jdbc.JdbcDriverNotFoundException
import java.io.File
import java.net.URLClassLoader
import java.sql.Connection
import java.sql.Driver
import java.util.Properties
import java.util.ServiceLoader

/**
 * Connects through JDBC drivers loaded from [classpath] in a class loader of its own, whose parent is the platform
 * class loader (so `java.sql` resolves and nothing of Gradle's or the build's is visible).
 *
 * `DriverManager` is not used: it only hands out drivers visible from its caller's class loader. The driver is found
 * with [ServiceLoader] and connected to directly. Close connections before closing this connector, which closes the
 * class loader.
 */
internal class IsolatedJdbcConnector(private val classpath: Collection<File>) : AutoCloseable {
    private val loader = URLClassLoader(
        classpath.map { it.toURI().toURL() }.toTypedArray(),
        ClassLoader.getPlatformClassLoader()
    )

    /** Connects to [url] with the first driver that accepts it, passing [properties] to the driver. */
    fun connect(url: String, properties: Properties): Connection {
        val driver = ServiceLoader.load(Driver::class.java, loader).firstOrNull { it.acceptsURL(url) }
            ?: throw JdbcDriverNotFoundException(
                "No JDBC driver accepts URLs starting with '${scheme(url)}'. Searched: " +
                    classpath.joinToString(", ") { it.name }.ifEmpty { "(empty driver classpath)" } +
                    ". Drivers must be JDBC 4 (self-registering through META-INF/services/java.sql.Driver)."
            )
        return requireNotNull(driver.connect(url, properties)) { "Driver ${driver.javaClass.name} returned no connection" }
    }

    override fun close() = loader.close()

    private fun scheme(url: String): String = url.split(':').take(2).joinToString(":")
}
