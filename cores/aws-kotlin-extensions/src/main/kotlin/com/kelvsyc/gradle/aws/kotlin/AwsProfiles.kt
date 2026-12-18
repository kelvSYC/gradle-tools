package com.kelvsyc.gradle.aws.kotlin

import com.kelvsyc.gradle.credentials.GuardEnvironment
import java.io.File

private const val CONFIG_FILE = "AWS_CONFIG_FILE"
private const val CREDENTIALS_FILE = "AWS_SHARED_CREDENTIALS_FILE"
private const val DEFAULT_PROFILE = "default"

/**
 * Whether the AWS profile [name] is defined on this machine, as the SDK finds it: a `[profile <name>]` section (or
 * `[default]` for `default`) in the config file, or a `[<name>]` section in the credentials file. The files are
 * `AWS_CONFIG_FILE` and `AWS_SHARED_CREDENTIALS_FILE` when set, else `.aws/config` and `.aws/credentials` under
 * [home]. [read] returns a file's text, `null` when it cannot be read.
 */
internal fun awsProfileDefined(
    name: String,
    environment: GuardEnvironment,
    home: File,
    read: (File) -> String?,
): Boolean {
    fun file(variable: String, default: String): File =
        environment.env(variable)?.takeIf { it.isNotEmpty() }?.let(::File) ?: File(home, ".aws/$default")

    val configNames = setOfNotNull("profile $name", name.takeIf { it == DEFAULT_PROFILE })
    return sections(file(CONFIG_FILE, "config"), environment, read).any { it in configNames } ||
        sections(file(CREDENTIALS_FILE, "credentials"), environment, read).any { it == name }
}

/** The section names of an INI-style file, with whitespace inside the brackets normalised; empty when it is absent. */
private fun sections(file: File, environment: GuardEnvironment, read: (File) -> String?): List<String> =
    (if (environment.isFile(file)) read(file) else null).orEmpty().lineSequence()
        .map(String::trim)
        .filter { it.startsWith("[") && it.endsWith("]") }
        .map { it.substring(1, it.length - 1).trim().split(Regex("\\s+")).joinToString(" ") }
        .toList()
