package com.kelvsyc.gradle.jdbc

import org.gradle.api.Action
import org.gradle.api.file.FileCollection
import org.gradle.api.provider.Provider
import org.gradle.api.provider.ProviderFactory
import javax.inject.Inject

/**
 * The `jdbc` extension of the `com.kelvsyc.gradle.jdbc` plugin.
 *
 * Abstract only so that Gradle can instantiate it; not designed to be extended.
 *
 * @param driverClasspath the `jdbcDriverClasspath` configuration, resolved only when a query runs
 * @param providers the project's provider factory
 */
abstract class JdbcExtension @Inject constructor(
    private val driverClasspath: FileCollection,
    private val providers: ProviderFactory
) {
    /**
     * A lazy [JdbcQuery]: a provider of the query's rows, with the driver classpath set to `jdbcDriverClasspath`
     * before [configure] runs (`driverClasspath.setFrom(...)` in [configure] replaces it).
     *
     * Wire the provider into task inputs, mapping it as needed (`rows.map { it.firstOrNull()?.get("VERSION") }`): the
     * query then runs when the task runs, and the configuration cache is reused. Calling `get()` during configuration
     * works, but runs the query on every build, and twice with a full reconfiguration whenever the value has changed;
     * see the README's "Reading values into the build".
     */
    fun query(configure: Action<in JdbcQuery.Parameters>): Provider<List<Map<String, String?>>> =
        providers.of(JdbcQuery::class.java) {
            parameters {
                driverClasspath.from(this@JdbcExtension.driverClasspath)
                configure.execute(this)
            }
        }
}
