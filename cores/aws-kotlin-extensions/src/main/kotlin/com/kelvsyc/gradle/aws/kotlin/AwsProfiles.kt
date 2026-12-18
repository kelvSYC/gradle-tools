package com.kelvsyc.gradle.aws.kotlin

import com.kelvsyc.gradle.credentials.GuardEnvironment
import java.io.File

private const val CONFIG_FILE = "AWS_CONFIG_FILE"
private const val CONFIG_FILE_PROPERTY = "aws.configFile"
private const val CREDENTIALS_FILE = "AWS_SHARED_CREDENTIALS_FILE"
private const val CREDENTIALS_FILE_PROPERTY = "aws.sharedCredentialsFile"
private const val HOME_PREFIX = "~/"
private const val DEFAULT_PROFILE = "default"

/**
 * Whether the AWS profile [name] is defined on this machine, as the SDK finds it: a `[profile <name>]` section (or
 * `[default]` for `default`) in the config file, or a `[<name>]` section in the credentials file, ignoring a trailing
 * `#` or `;` comment. The files are the `aws.configFile` and `aws.sharedCredentialsFile` system properties, else the
 * `AWS_CONFIG_FILE` and `AWS_SHARED_CREDENTIALS_FILE` environment variables (a leading `~/` is [home]), else
 * `.aws/config` and `.aws/credentials` under [home]. [read] returns a file's text, `null` when it cannot be read.
 */
internal fun awsProfileDefined(
    name: String,
    environment: GuardEnvironment,
    home: File,
    read: (File) -> String?,
): Boolean {
    fun file(property: String, variable: String, default: String): File =
        (environment.sysProp(property) ?: environment.env(variable))?.takeIf { it.isNotEmpty() }
            ?.let { if (it.startsWith(HOME_PREFIX)) File(home, it.removePrefix(HOME_PREFIX)) else File(it) }
            ?: File(home, ".aws/$default")

    val configNames = setOfNotNull("profile $name", name.takeIf { it == DEFAULT_PROFILE })
    val config = file(CONFIG_FILE_PROPERTY, CONFIG_FILE, "config")
    val credentials = file(CREDENTIALS_FILE_PROPERTY, CREDENTIALS_FILE, "credentials")
    return sections(config, environment, read).any { it in configNames } ||
        sections(credentials, environment, read).any { it == name }
}

/** The home directory the AWS SDKs use: the `HOME` environment variable, else the `user.home` system property. */
internal fun awsHome(environment: GuardEnvironment): File =
    File(environment.env("HOME")?.takeIf { it.isNotEmpty() } ?: environment.sysProp("user.home").orEmpty())

/** The section names of an INI-style file, with whitespace inside the brackets normalised; empty when it is absent. */
private fun sections(file: File, environment: GuardEnvironment, read: (File) -> String?): List<String> =
    (if (environment.isFile(file)) read(file) else null).orEmpty().lineSequence()
        .map { it.substringBefore('#').substringBefore(';').trim() }
        .filter { it.startsWith("[") && it.endsWith("]") }
        .map { it.substring(1, it.length - 1).trim().split(Regex("\\s+")).joinToString(" ") }
        .toList()
