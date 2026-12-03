package com.kelvsyc.gradle.moshi

import com.kelvsyc.kotlin.moshi.JsonValue
import com.kelvsyc.gradle.moshi.internal.parseJsonOrThrow
import org.gradle.api.provider.Provider

/**
 * Returns a [Provider] that lazily parses this string provider's value as a [JsonValue] tree.
 *
 * Absent if this provider is absent. Querying the result fails with an [org.gradle.api.InvalidUserDataException] if
 * the string is not valid JSON.
 */
fun Provider<String>.parseJson(): Provider<JsonValue> = map { parseJsonOrThrow(it) }
