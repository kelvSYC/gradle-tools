package com.kelvsyc.gradle.jdbc

import org.gradle.api.GradleException

/**
 * Thrown when no JDBC driver on the driver classpath accepts the connection URL.
 *
 * Drivers are found only through `META-INF/services/java.sql.Driver`, so a driver must be JDBC 4 (self-registering).
 *
 * @param message what was searched and for which URL scheme
 */
class JdbcDriverNotFoundException(message: String) : GradleException(message)
