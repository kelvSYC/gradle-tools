package com.kelvsyc.gradle.onepassword

import com.kelvsyc.gradle.clients.CredentialReference
import org.gradle.api.GradleException
import org.gradle.api.logging.Logging
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty
import org.gradle.api.services.BuildService
import org.gradle.api.services.BuildServiceParameters
import org.gradle.process.ExecOperations
import java.util.concurrent.locks.ReentrantLock
import javax.inject.Inject

/**
 * Build service that reads 1Password secrets with the `op` CLI and keeps them in memory for the rest of the build.
 *
 * The first [secret] request resolves every registered reference ([Params.references]) with one `op inject` call.
 * A reference outside that batch is resolved by fetching its whole item with `op item get`, which then answers every
 * later request for the same item; [item] shares that item cache. Two kinds of reference are exceptions: a one-time
 * password (`?attribute=otp`) is never batched nor cached, and every request for it runs `op read`, since the code
 * changes every 30 seconds; a field type (`?attribute=type`) outside the batch is resolved with `op read` and cached,
 * since `op` reports types in a form the item JSON does not give. If the batch or a lookup fails, `op whoami` (run at
 * most once per service while it passes) tells a connection failure from a failing reference: a connection failure
 * fails every request without running `op` again; otherwise a failed batch resolves every reference through its item.
 * A failing item or type lookup fails every later request for it without running `op` again. An item, or a field of an
 * existing item, that does not exist is not a failure: the request gives `null`, and so does every later request for it
 * (see [Secret stores](https://github.com/kelvSYC/gradle-tools/blob/main/docs/secret-stores.md)).
 *
 * At most one `op` process runs at a time across every service loaded by the same classloader, so that several
 * connections ask for desktop approval one after the other rather than at once; a request waiting for that turn stops
 * when its thread is interrupted. Concurrent requests never run the batch twice. Failures name secret references and
 * `op`'s standard error, never secret values.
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
    private val items = HashMap<String, Result<OnePasswordItem?>>()
    private val types = HashMap<String, Result<String?>>()
    private var batchDone = false
    private var connectionVerified = false
    private var connectionFailure: OnePasswordException? = null
    private var runner: OpRunner? = null

    /**
     * Whether a failure may be cached: not the connection failure, which every request meets first, nor an interrupted
     * wait, which says nothing about the reference.
     */
    private val cacheable: (OnePasswordException) -> Boolean = {
        it !== connectionFailure && it.cause !is InterruptedException
    }

    /**
     * Returns the value of a secret reference, exactly as 1Password stores it.
     *
     * @param reference a field reference, `op://vault/item/[section/]field[?attribute=otp|type]`
     * @return the value, or `null` if the item, or the field in an existing item, does not exist
     * @throws OnePasswordException if the reference is invalid, the vault does not exist, or `op` fails
     */
    @Synchronized
    fun secret(reference: String): String? {
        val parsed = SecretReference.parse(reference)
        runBatch()
        return when {
            parsed.isOneTimePassword -> read(reference)
            parsed.attribute != null -> values[reference] ?: types.cached(reference, cacheable) {
                read(reference)
            }
            else -> values[reference] ?: fetchItem(parsed.itemReference, parsed)?.resolve(parsed)
        }
    }

    /**
     * Returns a 1Password item with all its fields.
     *
     * @param reference an item reference, `op://vault/item`
     * @return the item, or `null` if it does not exist
     * @throws OnePasswordException if the reference is invalid, the vault does not exist, the item cannot be fetched,
     *   or `op` fails
     */
    @Synchronized
    fun item(reference: String): OnePasswordItem? {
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
        ExecOpRunner(
            execOperations,
            parameters.opCommand.command(),
            parameters.account.orNull,
            parameters.tokenRef.token(),
        )

    private fun runBatch() {
        connectionFailure?.let { throw it }
        if (batchDone) return
        val references = parameters.references.get().filterNot { SecretReference.parse(it).isOneTimePassword }
        batchDone = true
        if (references.isEmpty()) return
        val batch = InjectBatch(references)
        val failure = try {
            values.putAll(batch.parse(op(listOf("inject"), batch.template).orThrow(references)))
            null
        } catch (e: OnePasswordException) {
            e
        }
        if (failure?.cause is InterruptedException) {
            batchDone = false
            throw failure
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

    private fun fetchItem(itemReference: String, reference: SecretReference): OnePasswordItem? =
        items.cached(itemReference, cacheable) {
            val args = listOf("item", "get", reference.item, "--vault", reference.vault, "--format", "json")
            output(args, reference.raw)?.let(::parseItemJson)
        }

    /** Resolves [reference] with `op read`, less the one newline `op read` appends to the value. */
    private fun read(reference: String): String? = output(listOf("read", reference), reference)?.removeSuffix("\n")

    /**
     * Runs `op` for [reference] and returns its standard output, or `null` when `op` answers that the item or field does
     * not exist; any other failure checks the connection, then is thrown.
     */
    private fun output(args: List<String>, reference: String): String? {
        val result = op(args, null)
        if (result.isNotFound()) {
            logger.info("1Password reference '{}' not found", reference)
            return null
        }
        result.failure(listOf(reference))?.let { checkConnection(it); throw it }
        return result.stdout
    }

    private fun op(args: List<String>, stdin: String?): OpResult {
        connectionFailure?.let { throw it }
        val opRunner = failingConnection { runner ?: createRunner().also { runner = it } }
        // Taken while holding this service's monitor, and never the other way round, so services cannot deadlock.
        // An interrupted wait is thrown outside failingConnection: it is not a connection failure.
        lockOp()
        try {
            return failingConnection { opRunner.run(args, stdin) }
        } finally {
            opLock.unlock()
        }
    }

    /** Runs [block], keeping a failure to create the runner or start `op` as the connection failure. */
    private inline fun <T> failingConnection(block: () -> T): T {
        return try {
            block()
        } catch (e: OnePasswordException) {
            connectionFailure = e
            throw e
        } catch (e: GradleException) {
            throw cannotRun(e).also { connectionFailure = it }
        }
    }
}

/**
 * Returns the cached outcome of [lookup] for [key], running it the first time. A failure is cached too when
 * [cacheable], else thrown.
 */
private inline fun <T> HashMap<String, Result<T>>.cached(
    key: String,
    cacheable: (OnePasswordException) -> Boolean,
    lookup: () -> T,
): T = getOrPut(key) {
    try {
        Result.success(lookup())
    } catch (e: OnePasswordException) {
        if (!cacheable(e)) throw e
        Result.failure(e)
    }
}.getOrThrow()

/** Resolves the `op` executable, failing with a hint when it cannot be found. */
private fun Property<String>.command(): String = try {
    get()
} catch (e: GradleException) {
    throw notFound(e)
} catch (e: IllegalStateException) {
    throw notFound(e)
}

/** Resolves the service account token, or `null` when no token reference is set. */
private fun Property<CredentialReference>.token(): String? = orNull?.let {
    it.resolveOrNull() ?: throw OnePasswordException("1Password token reference $it is not set")
}

/**
 * Held around every `op` process of every service, so one runs at a time among the services whose classes this
 * classloader loaded.
 */
private val logger = Logging.getLogger(OnePasswordService::class.java)

private val opLock = ReentrantLock()

/**
 * Takes [opLock], giving up if the thread is interrupted while waiting (a cancelled build need not wait out another
 * service's 60 s approval prompt).
 *
 * @throws OnePasswordException if interrupted; the thread's interrupt flag is restored
 */
private fun lockOp() {
    try {
        opLock.lockInterruptibly()
    } catch (e: InterruptedException) {
        Thread.currentThread().interrupt()
        throw OnePasswordException("Interrupted while waiting to run op", e)
    }
}

private fun notFound(cause: Throwable) =
    OnePasswordException("1Password CLI (op) not found; install it or set onePassword.opCommand", cause)

/**
 * A failure to start `op`. Gradle reports a missing executable and one that cannot be executed alike, telling them
 * apart only by launcher-specific error text, so the message covers both.
 */
private fun cannotRun(cause: Throwable) = OnePasswordException(
    "1Password CLI (op) could not be run; check it is installed and executable, or set onePassword.opCommand",
    cause,
)
