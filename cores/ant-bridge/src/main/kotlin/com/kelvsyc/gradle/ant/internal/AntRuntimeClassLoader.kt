package com.kelvsyc.gradle.ant.internal

import com.kelvsyc.gradle.plugins.AntBridgePlugin
import org.gradle.api.logging.Logger
import org.gradle.api.logging.Logging
import java.io.File
import java.net.URLClassLoader
import java.util.function.ToIntFunction

/**
 * An isolated class loader for Ant and its antlibs, whose parent is the platform class loader, so that neither
 * Gradle's own Ant nor the plugin's classes are visible to Ant. The shim classes (`com.kelvsyc.gradle.ant.shim`)
 * are defined in it from the plugin's `ant-bridge-shim/<path>.class.bin` resources.
 *
 * See the core's `INTERNALS.md` for why Ant is isolated this way.
 */
class AntRuntimeClassLoader(antClasspath: List<File>) :
    URLClassLoader(antClasspath.map { it.toURI().toURL() }.toTypedArray(), getPlatformClassLoader()) {

    override fun findClass(name: String): Class<*> {
        if (name.startsWith(SHIM_PACKAGE)) {
            val resource = "$SHIM_RESOURCE_ROOT/${name.replace('.', '/')}.class.bin"
            val bytes = AntBridgePlugin::class.java.classLoader.getResourceAsStream(resource)?.use { it.readBytes() }
            if (bytes != null) {
                return defineClass(name, bytes, 0, bytes.size)
            }
        }
        return super.findClass(name)
    }

    private val driverRegistrations: ToIntFunction<Boolean> by lazy {
        @Suppress("UNCHECKED_CAST")
        loadClass(DRIVER_REGISTRATIONS).getDeclaredConstructor().newInstance() as ToIntFunction<Boolean>
    }

    /** The number of `DriverManager` registrations of JDBC drivers this loader loaded. */
    internal fun registeredDriverCount(): Int = driverRegistrations.applyAsInt(false)

    /**
     * Undoes what JDBC drivers loaded here (by `<sql>` or an antlib) leave behind, which would otherwise keep this
     * loader, Ant and the driver in memory until the JVM exits, then closes the loader: deregisters them from
     * `java.sql.DriverManager`, where JDBC 4 drivers register themselves when loaded, and stops the background threads
     * of known drivers (MySQL Connector/J's cleanup thread). See the core's `INTERNALS.md`.
     */
    override fun close() {
        try {
            driverRegistrations.applyAsInt(true)
            stopDriverThreads()
        } finally {
            super.close()
        }
    }

    /**
     * Calls the static method that stops a known driver's background thread, for each such class this loader has
     * already loaded; nothing is loaded or started. `uncheckedShutdown()`, because Connector/J's `checkedShutdown()`
     * does nothing unless the calling thread's context class loader is the driver's.
     */
    private fun stopDriverThreads() {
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
        val logger: Logger = Logging.getLogger(AntRuntimeClassLoader::class.java)

        /**
         * Classes whose static method stops a thread their driver starts: Connector/J 8 and later, then 5.1. The same
         * list as the jdbc core's `DriverClassLoader`; keep the two in step.
         */
        val THREAD_SHUTDOWNS = listOf(
            "com.mysql.cj.jdbc.AbandonedConnectionCleanupThread" to "uncheckedShutdown",
            "com.mysql.jdbc.AbandonedConnectionCleanupThread" to "uncheckedShutdown",
        )

        const val DRIVER_REGISTRATIONS = "com.kelvsyc.gradle.ant.shim.DriverRegistrations"
        const val SHIM_PACKAGE = "com.kelvsyc.gradle.ant.shim."
        const val SHIM_RESOURCE_ROOT = "ant-bridge-shim"
    }
}
