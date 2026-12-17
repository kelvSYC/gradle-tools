package com.kelvsyc.gradle.onepassword

import org.gradle.process.ExecOperations
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/** Environment variable `op` reads a service account token from. */
internal const val TOKEN_ENVIRONMENT_VARIABLE = "OP_SERVICE_ACCOUNT_TOKEN"

private const val AUTHORIZATION_TIMEOUT = "authorization timeout"

/** What `op` 2.x writes when a vault does not exist (or the account may not see it): an error, never "not found". */
private const val MISSING_VAULT = "isn't a vault"

/**
 * What `op` 2.x writes when an item, or a field of an existing item, does not exist: `item get` ("isn't an item"),
 * secret references ("could not find item", also for a deleted or archived item; "could not find field or file") and
 * field edits ("isn't a field in the").
 */
private val NOT_FOUND = listOf("isn't an item", "could not find item", "could not find field or file", "isn't a field in the")

/**
 * The outcome of one `op` invocation.
 *
 * @property exitCode the process exit code
 * @property stdout the process standard output, which may hold secret values
 * @property stderr the process standard error
 */
internal data class OpResult(val exitCode: Int, val stdout: String, val stderr: String) {
    /** Describes the result without [stdout], which may hold a secret value. */
    override fun toString(): String = "OpResult(exitCode=$exitCode, stderr=$stderr)"
}

/** Runs the `op` CLI. */
internal fun interface OpRunner {
    /**
     * Runs `op` with [args], feeding [stdin] to it when not null.
     *
     * @param args the `op` arguments
     * @param stdin text for the process standard input, if any
     * @return the outcome, whatever the exit code
     */
    fun run(args: List<String>, stdin: String?): OpResult
}

/**
 * [OpRunner] that starts `op` through [ExecOperations].
 *
 * @param execOperations starts the process
 * @param opCommand the `op` executable
 * @param account the account to address with `--account`, if any
 * @param token a service account token, passed to `op` only through its environment, if any
 */
internal class ExecOpRunner(
    private val execOperations: ExecOperations,
    private val opCommand: String,
    private val account: String?,
    private val token: String?
) : OpRunner {
    override fun run(args: List<String>, stdin: String?): OpResult {
        val fullArgs = if (account != null) listOf("--account", account) + args else args
        val out = ByteArrayOutputStream()
        val err = ByteArrayOutputStream()
        val result = execOperations.exec {
            executable(opCommand)
            args(fullArgs)
            if (token != null) environment(TOKEN_ENVIRONMENT_VARIABLE, token)
            if (stdin != null) standardInput = ByteArrayInputStream(stdin.toByteArray(Charsets.UTF_8))
            standardOutput = out
            errorOutput = err
            isIgnoreExitValue = true
        }
        return OpResult(result.exitValue, out.toString(Charsets.UTF_8), err.toString(Charsets.UTF_8))
    }
}

/**
 * Returns stdout when `op` exited with 0, whatever it wrote to stderr; otherwise throws.
 *
 * @param references the secret references the call was for, named in the failure
 * @return the standard output
 * @throws OnePasswordException when the exit code is not 0
 */
internal fun OpResult.orThrow(references: Collection<String>): String = failure(references)?.let { throw it } ?: stdout

/**
 * Returns the failure of a call that exited with a non-zero code, or `null` when `op` exited with 0, whatever it wrote
 * to stderr.
 *
 * @param references the secret references the call was for, named in the failure
 * @return the failure, naming the references and carrying `op`'s standard error, or `null`
 */
internal fun OpResult.failure(references: Collection<String>): OnePasswordException? {
    if (exitCode == 0) return null
    val hint = if (stderr.contains(AUTHORIZATION_TIMEOUT)) {
        "; approve the 1Password prompt, or use a service account token ($TOKEN_ENVIRONMENT_VARIABLE) in non-interactive builds"
    } else {
        ""
    }
    return OnePasswordException(
        "op failed (exit code $exitCode) for ${describeReferences(references)}: ${stderr.trim()}$hint"
    )
}

/**
 * Whether a failed call says that the item or field it asked for does not exist, as opposed to any other failure. A
 * vault that does not exist is not "not found": a service account without access to a vault gets the same answer.
 */
internal fun OpResult.isNotFound(): Boolean =
    exitCode != 0 && !stderr.contains(MISSING_VAULT) && NOT_FOUND.any { stderr.contains(it) }
