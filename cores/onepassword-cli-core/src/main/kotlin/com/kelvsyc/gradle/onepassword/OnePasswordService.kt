package com.kelvsyc.gradle.onepassword

import com.kelvsyc.gradle.clients.CredentialReference
import org.gradle.api.GradleException
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty
import org.gradle.api.services.BuildService
import org.gradle.api.services.BuildServiceParameters
import org.gradle.process.ExecOperations
import javax.inject.Inject

/**
 * Build service that reads 1Password secrets with the `op` CLI and keeps them in memory for the rest of the build.
 *
 * The first [secret] request resolves every registered reference ([Params.references]) with one `op inject` call.
 * A reference outside that batch is resolved by fetching its whole item with `op item get`, which then answers every
 * later request for the same item; [item] shares that item cache. If the batch or an item lookup fails, `op whoami`
 * (run at most once per service while it passes) tells a connection failure from a failing reference: a connection
 * failure fails every request without running `op` again; otherwise a failed batch resolves every reference through
 * its item. A failing item fails every later request for it without running `op` again.
 *
 * At most one `op` process runs at a time per service, and concurrent requests never run the batch twice. Failures
 * name secret references and `op`'s standard error, never secret values.
 *
 * Abstract only so that Gradle can generate [getParameters]; not designed to be extended.
 *
 * @param execOperations starts the `op` processes
 */
abstract class OnePasswordService @Inject constructor(
    private val execOperations: ExecOperations,
) : BuildService<OnePasswordService.Params> {
    /** Parameters of [OnePasswordService]. */
    interface Params : BuildServiceParameters {
        /** The `op` executable. */
        val opCommand: Property<String>

        /** The 1Password account to address with `op --account`; unset uses `op`'s default account. */
        val account: Property<String>

        /**
         * The service account token, given to `op` through its environment (`OP_SERVICE_ACCOUNT_TOKEN`) and resolved
         * only when `op` runs; unset lets `op` inherit the build's environment.
         */
        val tokenRef: Property<CredentialReference>

        /** The secret references to resolve in the first, batched `op inject` call. */
        val references: SetProperty<String>
    }

    private val values = HashMap<String, String>()
    private val items = HashMap<String, Result<OnePasswordItem>>()
    private var batchDone = false
    private var connectionVerified = false
    private var connectionFailure: OnePasswordException? = null
    private var runner: OpRunner? = null

    /**
     * Returns the value of a secret reference, exactly as 1Password stores it.
     *
     * @param reference a field reference, `op://vault/item/[section/]field[?attribute=otp|type]`
     * @return the value
     * @throws OnePasswordException if the reference is invalid, cannot be resolved, or `op` fails
     */
    @Synchronized
    fun secret(reference: String): String {
        val parsed = SecretReference.parse(reference)
        runBatch()
        return values[reference] ?: fetchItem(parsed.itemReference, parsed).resolve(parsed)
    }

    /**
     * Returns a 1Password item with all its fields.
     *
     * @param reference an item reference, `op://vault/item`
     * @return the item
     * @throws OnePasswordException if the reference is invalid, the item cannot be fetched, or `op` fails
     */
    @Synchronized
    fun item(reference: String): OnePasswordItem {
        val parsed = SecretReference.parseItem(reference)
        connectionFailure?.let { throw it }
        return fetchItem(parsed.itemReference, parsed)
    }

    /**
     * Creates the [OpRunner] the service runs `op` through; tests override it.
     *
     * @return a runner that starts [Params.opCommand] with [Params.account] and [Params.tokenRef]
     * @throws OnePasswordException if [Params.opCommand] cannot be resolved or [Params.tokenRef] is set but resolves
     *   to nothing
     */
    internal open fun createRunner(): OpRunner =
        ExecOpRunner(execOperations, opCommand(), parameters.account.orNull, token())

    private fun token(): String? = parameters.tokenRef.orNull?.let {
        it.resolveOrNull() ?: throw OnePasswordException("1Password token reference $it is not set")
    }

    private fun opCommand(): String = try {
        parameters.opCommand.get()
    } catch (e: GradleException) {
        throw notFound(e)
    } catch (e: IllegalStateException) {
        throw notFound(e)
    }

    private fun runBatch() {
        connectionFailure?.let { throw it }
        if (batchDone) return
        batchDone = true
        val references = parameters.references.get().toList()
        if (references.isEmpty()) return
        val batch = InjectBatch(references)
        val failure = try {
            values.putAll(batch.parse(op(listOf("inject"), batch.template).orThrow(references)))
            null
        } catch (e: OnePasswordException) {
            e
        }
        if (failure != null) checkConnection(failure)
    }

    /**
     * Runs `op whoami` unless it already passed. If it fails, [failure] (carrying the `whoami` error as suppressed)
     * becomes the connection failure and is thrown.
     */
    private fun checkConnection(failure: OnePasswordException) {
        if (connectionVerified) return
        val whoami = op(listOf("whoami"), null)
        if (whoami.exitCode != 0) {
            failure.addSuppressed(
                OnePasswordException("op whoami failed (exit code ${whoami.exitCode}): ${whoami.stderr.trim()}"),
            )
            connectionFailure = failure
            throw failure
        }
        connectionVerified = true
    }

    private fun fetchItem(itemReference: String, reference: SecretReference): OnePasswordItem =
        items.getOrPut(itemReference) {
            val args = listOf("item", "get", reference.item, "--vault", reference.vault, "--format", "json")
            try {
                val result = op(args, null)
                result.failure(listOf(reference.raw))?.let { checkConnection(it); throw it }
                Result.success(parseItemJson(result.stdout))
            } catch (e: OnePasswordException) {
                if (e === connectionFailure) throw e
                Result.failure(e)
            }
        }.getOrThrow()

    private fun op(args: List<String>, stdin: String?): OpResult {
        connectionFailure?.let { throw it }
        return failingConnection { (runner ?: createRunner().also { runner = it }).run(args, stdin) }
    }

    /** Runs [block], keeping a failure to create the runner or start `op` as the connection failure. */
    private inline fun <T> failingConnection(block: () -> T): T {
        return try {
            block()
        } catch (e: OnePasswordException) {
            connectionFailure = e
            throw e
        } catch (e: GradleException) {
            throw notFound(e).also { connectionFailure = it }
        }
    }
}

private fun notFound(cause: Throwable) =
    OnePasswordException("1Password CLI (op) not found; install it or set onePassword.opCommand", cause)
