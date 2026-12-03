package com.kelvsyc.gradle.dotenv

import org.gradle.api.provider.Provider

/**
 * Returns a [Provider] providing the value of [key] in these dotenv entries, or absent if the key is not declared.
 */
fun Provider<Map<String, String>>.dotenvValue(key: String): Provider<String> = map { it[key] }
