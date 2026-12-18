package com.kelvsyc.gradle.credentials

import com.kelvsyc.gradle.clients.CredentialReference
import org.gradle.api.GradleException
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.attribute.BasicFileAttributes

/**
 * What a store link's guard reads from the machine, to decide without reading a secret whether the link applies:
 * whether the environment variables and system properties that credential references name are set, and whether
 * credential files exist. A guard uses [SYSTEM]; tests inject their own.
 *
 * Every method returns the reason the link does not apply here, or `null` when it does.
 *
 * @param env reads an environment variable, `null` when unset
 * @param sysProp reads a system property, `null` when unset
 * @param exists whether a file exists; fails when it exists, or may exist, but cannot be read
 */
class GuardEnvironment(
    val env: (String) -> String?,
    val sysProp: (String) -> String?,
    val exists: (File) -> Boolean,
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

    /**
     * Why [file], described as [what], does not apply: it does not exist. With [SYSTEM], a file that cannot be read
     * fails instead.
     */
    fun missingFile(what: String, file: File): String? = "$what $file does not exist".takeIf { !exists(file) }

    companion object {
        /**
         * The running JVM's environment variables, system properties and file system. A file that exists but cannot be
         * read, or whose directory cannot be, is a broken credential setup rather than one that is not set up here, so
         * checking it throws a [GradleException] instead of letting the chain move on.
         */
        @JvmField
        val SYSTEM = GuardEnvironment(System::getenv, System::getProperty, ::readableFileExists)
    }
}

private fun readableFileExists(file: File): Boolean {
    val path = file.toPath()
    val exists = try {
        Files.readAttributes(path, BasicFileAttributes::class.java)
        true
    } catch (_: NoSuchFileException) {
        false
    } catch (e: IOException) {
        throw GradleException("The credential file $file cannot be read", e)
    }
    if (exists && !Files.isReadable(path)) {
        throw GradleException("The credential file $file cannot be read")
    }
    return exists
}
