package com.kelvsyc.gradle.plugins

import com.kelvsyc.gradle.jdbc.AbstractJdbcTask
import com.kelvsyc.gradle.jdbc.JdbcExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.attributes.Category
import org.gradle.api.attributes.LibraryElements
import org.gradle.api.attributes.Usage
import org.gradle.api.model.ObjectFactory
import javax.inject.Inject

/**
 * The `com.kelvsyc.gradle.jdbc` plugin: creates the `jdbcDriver` dependency scope, where JDBC drivers are declared,
 * and the resolvable `jdbcDriverClasspath` configuration, which it adds to the driver classpath of every
 * [AbstractJdbcTask]. A task that needs a different set of drivers replaces it with `driverClasspath.setFrom(...)`. It
 * also adds the `jdbc` extension ([JdbcExtension]), whose `query { }` reads values from a database lazily.
 */
class JdbcPlugin @Inject constructor(private val objects: ObjectFactory) : Plugin<Project> {
    override fun apply(project: Project) {
        val drivers = project.configurations.dependencyScope(DRIVER_CONFIGURATION) {
            description = "JDBC drivers for JDBC tasks."
        }
        val classpathConfiguration = project.configurations.resolvable(DRIVER_CLASSPATH_CONFIGURATION) {
            description = "The resolved JDBC driver classpath of JDBC tasks."
            extendsFrom(drivers.get())
            attributes.attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage::class.java, Usage.JAVA_RUNTIME))
            attributes.attribute(Category.CATEGORY_ATTRIBUTE, objects.named(Category::class.java, Category.LIBRARY))
            attributes.attribute(
                LibraryElements.LIBRARY_ELEMENTS_ATTRIBUTE,
                objects.named(LibraryElements::class.java, LibraryElements.JAR)
            )
        }
        project.tasks.withType(AbstractJdbcTask::class.java).configureEach {
            driverClasspath.from(classpathConfiguration)
        }
        project.extensions.create(EXTENSION_NAME, JdbcExtension::class.java, classpathConfiguration.get())
    }

    companion object {
        /** The name of the [JdbcExtension]. */
        const val EXTENSION_NAME = "jdbc"

        /** The dependency scope where JDBC drivers are declared. */
        const val DRIVER_CONFIGURATION = "jdbcDriver"

        /** The resolvable configuration holding the JDBC driver classpath. */
        const val DRIVER_CLASSPATH_CONFIGURATION = "jdbcDriverClasspath"
    }
}
