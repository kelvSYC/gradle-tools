package com.kelvsyc.gradle.onepassword

import com.kelvsyc.gradle.clients.CredentialReference
import com.kelvsyc.gradle.credentials.GuardEnvironment
import org.gradle.api.provider.Property
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import java.io.File

private const val CONNECT_HOST = "OP_CONNECT_HOST"
private const val CONNECT_TOKEN = "OP_CONNECT_TOKEN"

/**
 * The guard of a 1Password link in a credential chain ([OnePasswordExtension.source]): the reason the link does not
 * apply on this machine, or absent when it does.
 *
 * In this order: the `op` command must be found (an [Parameters.opCommand] containing a path separator is checked as
 * a file, otherwise each `PATH` entry is searched); with a [Parameters.tokenRef], the variable or property it names
 * must be set and non-empty; otherwise a token inherited from the environment (`OP_SERVICE_ACCOUNT_TOKEN`, set and
 * non-empty) applies; otherwise a 1Password Connect environment (`OP_CONNECT_HOST` and `OP_CONNECT_TOKEN`) applies;
 * otherwise `op` runs in desktop-app mode, which applies only when not on CI ([Parameters.ci]), since no one approves its
 * prompt there.
 *
 * ## Configuration cache and sensitive values
 *
 * This value source never returns a secret: it reads only whether the token is set, during execution, when the chain's
 * value is read. See [Sensitive values](https://github.com/kelvSYC/gradle-tools/blob/main/docs/sensitive-values.md).
 */
internal abstract class OnePasswordGuardValueSource : ValueSource<String, OnePasswordGuardValueSource.Parameters> {
    /**
     * Parameters of [OnePasswordGuardValueSource].
     */
    interface Parameters : ValueSourceParameters {
        /** The `op` command: a name searched on the `PATH`, or a path. */
        val opCommand: Property<String>

        /** Where the service account token is read from; unset when no token is configured. */
        val tokenRef: Property<CredentialReference>

        /** Whether the build runs on CI, from `credentialChains.environment.ci` (`credentials-core`). */
        val ci: Property<Boolean>
    }

    override fun obtain(): String? = guardReason(
        parameters.opCommand.get(),
        parameters.tokenRef.orNull,
        parameters.ci.get(),
        GuardEnvironment.SYSTEM,
    ) { it.isFile && it.canExecute() }
}

/** The rule of [OnePasswordGuardValueSource], over an injectable [environment] and [executable] check. */
internal fun guardReason(
    opCommand: String,
    tokenRef: CredentialReference?,
    ci: Boolean,
    environment: GuardEnvironment,
    executable: (File) -> Boolean,
): String? = when {
    !opFound(opCommand, environment.env, executable) -> "op command '$opCommand' not found"
    tokenRef != null -> environment.missing(tokenRef)
    !environment.env(TOKEN_ENVIRONMENT_VARIABLE).isNullOrEmpty() -> null
    !environment.env(CONNECT_HOST).isNullOrEmpty() && !environment.env(CONNECT_TOKEN).isNullOrEmpty() -> null
    ci -> "desktop app mode on CI"
    else -> null
}

private fun opFound(opCommand: String, env: (String) -> String?, executable: (File) -> Boolean): Boolean =
    if (opCommand.contains('/') || opCommand.contains(File.separatorChar)) {
        executable(File(opCommand))
    } else {
        env("PATH").orEmpty().split(File.pathSeparator).filter { it.isNotEmpty() }.any { dir ->
            executable(File(dir, opCommand)) || executable(File(dir, "$opCommand.exe"))
        }
    }
