package com.kelvsyc.gradle.onepassword

import java.util.UUID

/**
 * An `op inject` template that resolves several secret references in one `op` call, and the parser for its output.
 *
 * Each reference is wrapped in delimiters carrying a random marker, so a value is recovered exactly as stored
 * (multi-line, empty or containing template-like text) and cannot be confused with another value.
 *
 * @property references the secret references to resolve
 * @param marker the delimiter marker; random by default
 */
internal class InjectBatch(val references: List<String>, private val marker: String = UUID.randomUUID().toString()) {
    /** The template to pass to `op inject` on standard input. */
    val template: String = references.indices.joinToString("") { i ->
        "${begin(i)}\n{{ ${references[i]} }}\n${end(i)}\n"
    }

    /**
     * Recovers the value of each reference from `op inject`'s output.
     *
     * @param output the output of `op inject`; it holds secret values
     * @return the values by reference
     * @throws OnePasswordException if a delimiter is missing; the message names the references, never the output
     */
    fun parse(output: String): Map<String, String> {
        val values = LinkedHashMap<String, String>()
        var position = 0
        for (i in references.indices) {
            val beginTag = "${begin(i)}\n"
            val endTag = "\n${end(i)}"
            val start = output.indexOf(beginTag, position).takeIf { it >= 0 }?.plus(beginTag.length)
            val stop = start?.let { output.indexOf(endTag, it) }
            if (start == null || stop == null || stop < 0) throw malformed()
            values[references[i]] = output.substring(start, stop)
            position = stop + endTag.length
        }
        return values
    }

    private fun begin(index: Int) = "$marker:$index:BEGIN"

    private fun end(index: Int) = "$marker:$index:END"

    private fun malformed() = OnePasswordException(
        "op inject output for ${describeReferences(references)} is missing an expected delimiter",
    )
}
