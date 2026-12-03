package com.kelvsyc.gradle.dotenv.internal

private const val QUOTES = "\"'"

/**
 * Returns the 1-based line number of a quoted value that is never closed, or `null` if every quoted value is closed.
 *
 * dotenv-java silently discards an unterminated quoted value together with every line after it; this check lets the
 * caller fail instead.
 */
internal fun findUnterminatedQuote(text: String): Int? {
    var openQuote: Char? = null
    var openLine = 0
    text.lineSequence().forEachIndexed { index, line ->
        val quote = openQuote
        if (quote != null) {
            if (line.hasClosing(quote, 0)) openQuote = null
        } else {
            val value = line.trim().takeUnless { it.isEmpty() || it.startsWith('#') }
                ?.substringAfter('=', "")?.trimStart().orEmpty()
            if (value.isNotEmpty() && value[0] in QUOTES && !value.hasClosing(value[0], 1)) {
                openQuote = value[0]
                openLine = index + 1
            }
        }
    }
    return if (openQuote != null) openLine else null
}

private fun String.hasClosing(quote: Char, from: Int): Boolean =
    (from until length).any { this[it] == quote && (it == 0 || this[it - 1] != '\\') }
