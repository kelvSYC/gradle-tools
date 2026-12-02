package com.kelvsyc.gradle.jdbc.internal

import com.kelvsyc.gradle.jdbc.JdbcDriverNotFoundException
import org.gradle.api.logging.Logger
import org.gradle.api.logging.Logging
import java.io.File
import java.net.URL
import java.net.URLClassLoader
import java.sql.Connection
import java.sql.Driver
import java.util.Properties
import java.util.ServiceLoader
import java.util.function.ToIntFunction

/**
 * Connects through JDBC drivers loaded from [classpath] in a class loader of its own, whose parent is the platform
 * class loader (so `java.sql` resolves and nothing of Gradle's or the build's is visible).
 *
 * `DriverManager` is not used: it only hands out drivers visible from its caller's class loader. The driver is found
 * with [ServiceLoader] and connected to directly. Close connections before closing this connector, which deregisters
 * its drivers from `DriverManager` and closes the class loader.
 */
internal class IsolatedJdbcConnector(private val classpath: Collection<File>) : AutoCloseable {
    private val loader = DriverClassLoader(classpath.map { it.toURI().toURL() }.toTypedArray())
    private val registrations = loader.registrations()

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

    /**
     * Deregisters the drivers this connector loaded from `DriverManager`, where JDBC 4 drivers register themselves
     * when loaded and which would otherwise keep them, and so this class loader, for the life of the JVM; stops the
     * background threads of the drivers known to start one (see [DriverClassLoader.stopDriverThreads]); then closes
     * the class loader.
     */
    override fun close() {
        loader.use {
            registrations.applyAsInt(true)
            it.stopDriverThreads()
        }
    }

    /** The number of `DriverManager` registrations of drivers loaded by this connector's class loader. */
    fun registeredDriverCount(): Int = registrations.applyAsInt(false)

    private fun scheme(url: String): String = url.split(':').take(2).joinToString(":")
}

/**
 * The isolated driver class loader, able to define the `DriverRegistrations` shim (`src/driverShim`, shipped as a
 * resource) inside itself.
 */
private class DriverClassLoader(urls: Array<URL>) : URLClassLoader(urls, getPlatformClassLoader()) {
    @Suppress("UNCHECKED_CAST")
    fun registrations(): ToIntFunction<Boolean> {
        val resource = SHIM_DIRECTORY + SHIM_CLASS.replace('.', '/') + ".class.bin"
        val bytes = requireNotNull(DriverClassLoader::class.java.classLoader.getResourceAsStream(resource)) {
            "Missing $resource"
        }.use { it.readBytes() }
        val type = defineClass(SHIM_CLASS, bytes, 0, bytes.size)
        val constructor = type.getDeclaredConstructor()
        constructor.isAccessible = true
        return constructor.newInstance() as ToIntFunction<Boolean>
    }

    /**
     * Stops the background threads that known drivers start when loaded, which would otherwise keep this class loader
     * alive: MySQL Connector/J's abandoned-connection cleanup thread (`uncheckedShutdown()`; `checkedShutdown()` does
     * nothing unless the calling thread's context class loader is the driver's). Only classes this loader has already
     * loaded are touched, so nothing is loaded or started here.
     */
    fun stopDriverThreads() {
        THREAD_SHUTDOWNS.forEach { (className, method) ->
            val type = findLoadedClass(className) ?: return@forEach
            try {
                type.getMethod(method).invoke(null)
            } catch (e: ReflectiveOperationException) {
                logger.warn("Could not stop the background thread of {}", className, e)
            }
        }
    }

    private companion object {
        val logger: Logger = Logging.getLogger(DriverClassLoader::class.java)

        /**
         * Classes whose static method stops a thread their driver starts: Connector/J 8 and later, then 5.1. ant-bridge's
         * `AntRuntimeClassLoader` has the same list; keep the two in step.
         */
        val THREAD_SHUTDOWNS = listOf(
            "com.mysql.cj.jdbc.AbandonedConnectionCleanupThread" to "uncheckedShutdown",
            "com.mysql.jdbc.AbandonedConnectionCleanupThread" to "uncheckedShutdown",
        )

        const val SHIM_DIRECTORY = "jdbc-driver-shim/"
        const val SHIM_CLASS = "com.kelvsyc.gradle.jdbc.internal.DriverRegistrations"
    }
}
