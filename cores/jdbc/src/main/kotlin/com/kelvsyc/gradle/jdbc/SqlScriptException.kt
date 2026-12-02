package com.kelvsyc.gradle.jdbc

import org.gradle.api.GradleException
import java.io.File
import java.sql.SQLException

/**
 * Thrown when a statement of a SQL script fails.
 *
 * @property file the script
 * @property statementIndex the failing statement's 1-based position in the script
 * @property startLine the 1-based line the failing statement starts on
 * @param cause the driver's error
 */
class SqlScriptException(
    val file: File,
    val statementIndex: Int,
    val startLine: Int,
    cause: SQLException
) : GradleException("${file.path}: statement $statementIndex (line $startLine) failed: ${cause.message}", cause)
