package com.kelvsyc.gradle.jdbc.internal

/** One statement of a script, with the 1-based line it starts on. */
internal data class SqlStatement(val text: String, val startLine: Int)

/**
 * Splits SQL script text into statements without parsing SQL: with no delimiter the whole text is one statement;
 * otherwise only lines consisting solely of the delimiter (ignoring case and surrounding whitespace) separate
 * statements. Statements that are blank or only full-line `--` comments are dropped, since several databases reject
 * an empty query. A leading byte order mark is removed.
 */
internal object SqlScriptSplitter {
    private const val LINE_COMMENT = "--"
    private const val BYTE_ORDER_MARK = "\uFEFF"

    fun split(text: String, delimiter: String?): List<SqlStatement> {
        val statements = mutableListOf<SqlStatement>()
        val buffer = mutableListOf<String>()
        var startLine = 0

        fun flush() {
            val statement = buffer.joinToString("\n").trim()
            if (buffer.any { it.isNotBlank() && !it.trim().startsWith(LINE_COMMENT) }) {
                statements += SqlStatement(statement, startLine)
            }
            buffer.clear()
            startLine = 0
        }

        text.removePrefix(BYTE_ORDER_MARK).lines().forEachIndexed { index, line ->
            if (delimiter != null && line.trim().equals(delimiter.trim(), ignoreCase = true)) {
                flush()
            } else {
                if (startLine == 0 && line.isNotBlank()) startLine = index + 1
                buffer += line
            }
        }
        flush()
        return statements
    }
}
