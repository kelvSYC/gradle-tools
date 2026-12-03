package com.kelvsyc.gradle.dotenv.internal

// The entry pattern of dotenv-java 3.x (DotenvParser); group 1 is the key, group 3 the value.
private const val KEY_GROUP = 1
private const val VALUE_GROUP = 3
private val ENTRY = Regex("""^\s*([\w.\-]+)\s*(=)\s*(['][^']*[']|["][^"]*["]|[^#]*)?\s*(#.*)?$""")

/**
 * What a line scan of a dotenv file finds, following dotenv-java's own line loop.
 *
 * @property keys the declared keys in the order they first appear
 * @property unterminatedLine the 1-based line where a double-quoted value starts that is never closed, or `null`;
 * dotenv-java silently discards such a value together with every line after it
 */
internal data class DotenvScan(val keys: List<String>, val unterminatedLine: Int?)

/**
 * Scans [text] the way dotenv-java does: a value that starts with `"` but does not end with `"` continues on the next
 * line, and whatever is still pending at the end of the file is lost.
 */
internal fun scanDotenv(text: String): DotenvScan {
    val keys = LinkedHashSet<String>()
    val pending = StringBuilder()
    var pendingLine = 0
    text.lines().forEachIndexed { index, line ->
        if (pending.isEmpty() && (line.isBlank() || line.trimStart().startsWith('#'))) return@forEachIndexed
        if (pending.isEmpty()) pendingLine = index + 1
        pending.append(line)
        val match = ENTRY.find(pending)
        val value = match?.groupValues?.get(VALUE_GROUP)?.trim().orEmpty()
        if (value.startsWith('"') && !value.endsWith('"')) {
            pending.append('\n')
        } else {
            match?.let { keys += it.groupValues[KEY_GROUP] }
            pending.clear()
        }
    }
    return DotenvScan(keys.toList(), if (pending.isNotEmpty()) pendingLine else null)
}
