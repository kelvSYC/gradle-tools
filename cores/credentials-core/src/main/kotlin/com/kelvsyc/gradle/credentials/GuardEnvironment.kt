package com.kelvsyc.gradle.credentials

import com.kelvsyc.gradle.clients.CredentialReference
import java.io.File

/**
 * What a store link's guard reads from the machine, to decide without reading a secret whether the link applies:
 * whether the environment variables and system properties that credential references name are set, and whether
 * credential files exist. A guard uses [SYSTEM]; tests inject their own.
 *
 * Every method returns the reason the link does not apply here, or `null` when it does.
 *
 * @param env reads an environment variable, `null` when unset
 * @param sysProp reads a system property, `null` when unset
 * @param isFile whether a path is an existing file
 */
class GuardEnvironment(
    val env: (String) -> String?,
    val sysProp: (String) -> String?,
    val isFile: (File) -> Boolean,
) {
    /**
     * Why [reference] is not set on this machine: an environment variable or system property that is unset or empty.
     * A [CredentialReference.Literal] (including one bridged from another chain) is always set.
     */
    fun missing(reference: CredentialReference): String? = when (reference) {
        is CredentialReference.EnvironmentVariable ->
            "environment variable ${reference.name} is not set".takeIf { env(reference.name).isNullOrEmpty() }
        is CredentialReference.SystemProperty ->
            "system property ${reference.name} is not set".takeIf { sysProp(reference.name).isNullOrEmpty() }
        is CredentialReference.Literal -> null
    }

    /** Every reason of [missing] for [references], joined with `; `, or `null` when all are set. */
    fun missingAll(vararg references: CredentialReference): String? = missingAll(references.asList())

    /** Every reason of [missing] for [references], joined with `; `, or `null` when all are set. */
    fun missingAll(references: List<CredentialReference>): String? =
        references.mapNotNull(::missing).takeIf { it.isNotEmpty() }?.joinToString("; ")

    /** Why [file], described as [what], does not apply: it is not an existing file. */
    fun missingFile(what: String, file: File): String? = "$what $file does not exist".takeIf { !isFile(file) }

    companion object {
        /** The running JVM's environment variables, system properties and file system. */
        @JvmField
        val SYSTEM = GuardEnvironment(System::getenv, System::getProperty, File::isFile)
    }
}
