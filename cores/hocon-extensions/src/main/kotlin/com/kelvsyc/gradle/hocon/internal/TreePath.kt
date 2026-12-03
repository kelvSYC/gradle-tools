package com.kelvsyc.gradle.hocon.internal

/**
 * Walks a plain tree of maps and lists: each segment indexes a [Map] by key, or a [List] by its integer value.
 * Returns `null` if any segment does not resolve.
 */
internal fun Any?.at(segments: Array<out String>): Any? = segments.fold(this) { node, segment ->
    when (node) {
        is Map<*, *> -> node[segment]
        is List<*> -> segment.toIntOrNull()?.let { node.getOrNull(it) }
        else -> null
    }
}
