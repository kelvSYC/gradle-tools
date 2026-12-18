package com.kelvsyc.gradle.onepassword

import com.kelvsyc.gradle.clients.CredentialReference
import com.kelvsyc.gradle.credentials.CredentialEnvironment
import com.kelvsyc.gradle.credentials.CredentialLink
import org.gradle.api.provider.Property
import org.gradle.api.provider.Provider
import org.gradle.api.provider.ProviderFactory
import org.gradle.api.services.BuildServiceRegistry
import java.security.MessageDigest
import javax.inject.Inject

/**
 * The `onePassword { }` extension: reads 1Password secrets and items with the `op` CLI as lazy providers.
 *
 * Every project's extension with the same [opCommand], [account] and [tokenRef] shares one [OnePasswordService], so
 * the references registered by [secret] across those projects are resolved with one `op inject` call. Projects
 * configured differently get separate services and never share a cache or a token.
 *
 * [opCommand], [account] and [tokenRef] are finalized by the first [secret] or [item] call; setting them afterwards
 * fails.
 *
 * Abstract only so that Gradle can generate its managed properties; not designed to be extended.
 *
 * @param providers creates the value sources and locates `op`
 * @param sharedServices registers the build service; passed by the plugin, since Gradle does not document it as
 *   injectable
 */
abstract class OnePasswordExtension @Inject constructor(
    private val providers: ProviderFactory,
    private val sharedServices: BuildServiceRegistry,
) {
    /**
     * The `op` executable; unset finds `op` on the `PATH`. An explicitly set provider is computed during
     * configuration, because the service identity is derived from it.
     */
    abstract val opCommand: Property<String>

    /**
     * The 1Password account to address with `op --account`; unset uses `op`'s default account. An explicitly set
     * provider is computed during configuration, because the service identity is derived from it.
     */
    abstract val account: Property<String>

    /**
     * The service account token, given to `op` as `OP_SERVICE_ACCOUNT_TOKEN`; unset lets `op` inherit the build's
     * environment. Must be a [CredentialReference.EnvironmentVariable] or [CredentialReference.SystemProperty]: it is
     * computed during configuration to choose the service, so a [CredentialReference.Literal], including a
     * provider-backed value such as `asCredentialReference()`, is rejected (after being computed).
     */
    abstract val tokenRef: Property<CredentialReference>

    private val registration: Registration by lazy { registerService() }

    /**
     * Returns a provider of a secret's value, exactly as 1Password stores it, and registers the reference with the
     * service. A reference registered before the service first runs `op` is resolved in its batched `op inject` call;
     * one registered later (for example after a provider was read during configuration) is not seen by the running
     * service and is fetched with `op item get`, which still costs one call per item. Nothing runs until the provider
     * is read. The provider is absent when the item, or the field in an existing item, does not exist; every other
     * failure fails when it is read. A one-time password (`?attribute=otp`) is never batched and runs its own `op read`, but Gradle computes
     * a provider only once, so a reused provider returns the same, possibly expired, code (valid for about 30
     * seconds): create one provider per use and read it just before the code is used.
     *
     * @param reference a field reference, `op://vault/item/[section/]field[?attribute=otp|type]`
     * @return a provider of the value
     * @throws OnePasswordException if the reference is invalid, or [tokenRef] is a [CredentialReference.Literal]
     */
    fun secret(reference: String): Provider<String> {
        SecretReference.parse(reference)
        val (service, params) = registration
        params.references.add(reference)
        return providers.of(OnePasswordSecretValueSource::class.java) {
            parameters.service.set(service)
            parameters.reference.set(reference)
        }
    }

    /**
     * Returns a provider of a 1Password item with all its fields, absent when the item does not exist. Nothing runs
     * until the provider is read.
     *
     * @param reference an item reference, `op://vault/item`
     * @return a provider of the item
     * @throws OnePasswordException if the reference is invalid, or [tokenRef] is a [CredentialReference.Literal]
     */
    fun item(reference: String): Provider<OnePasswordItem> {
        SecretReference.parseItem(reference)
        val service = registration.service
        return providers.of(OnePasswordItemValueSource::class.java) {
            parameters.service.set(service)
            parameters.reference.set(reference)
        }
    }

    /**
     * Returns a link to the secret [reference] for a credential chain (`credentials-core`), described as
     * `1Password secret <reference>`. Its value is [secret]: absent when the item or field does not exist, so the chain
     * moves on, and read through the same service and batch. It does not apply, and the chain skips it without
     * running `op`, when the `op` command is not found, when [tokenRef] names a variable or property that is unset or
     * empty, or when `op` would run in desktop-app mode (no token, configured or inherited as `OP_SERVICE_ACCOUNT_TOKEN`,
     * and no 1Password Connect environment) on CI
     * (`credentialChains.environment.ci`, which the `credentialChains.ci` Gradle property overrides), where no one
     * approves its prompt. See [OnePasswordGuardValueSource].
     *
     * @param reference a field reference, `op://vault/item/[section/]field[?attribute=otp|type]`
     * @return the link
     * @throws OnePasswordException if the reference is invalid, or [tokenRef] is a [CredentialReference.Literal]
     */
    fun source(reference: String): CredentialLink {
        val value = secret(reference)
        val command = opCommand.orNull ?: OP
        val token = tokenRef.orNull
        val guard = providers.of(OnePasswordGuardValueSource::class.java) {
            parameters.opCommand.set(command)
            token?.let { parameters.tokenRef.set(it) }
            parameters.ci.set(CredentialEnvironment(providers).ci)
        }
        return CredentialLink("1Password secret $reference", value, guard)
    }

    private fun registerService(): Registration {
        opCommand.finalizeValue()
        account.finalizeValue()
        tokenRef.finalizeValue()
        val command = opCommand.orNull
        val accountName = account.orNull
        val token = tokenRef.orNull
        if (token is CredentialReference.Literal) {
            throw OnePasswordException(
                "onePassword.tokenRef must name an environment variable or system property, not hold the token: " +
                    "it is read during configuration to choose the 1Password service",
            )
        }
        val identity = listOf(command, accountName, token?.let(::describe)).joinToString("|") { part(it) }
        val name = serviceName(identity)
        val service = sharedServices.registerIfAbsent(name, OnePasswordService::class.java) {
            parameters.opCommand.convention(providers.which(OP))
            command?.let { parameters.opCommand.set(it) }
            accountName?.let { parameters.account.set(it) }
            token?.let { parameters.tokenRef.set(it) }
        }
        // Parameters of the registration stay mutable until the service is first instantiated; Gradle then isolates a
        // copy for the instance, so references added later are not seen by it and are fetched per item.
        val params = sharedServices.registrations.getByName(name).parameters as OnePasswordService.Params
        return Registration(service, params)
    }

    private data class Registration(val service: Provider<OnePasswordService>, val params: OnePasswordService.Params)

    private companion object {
        const val OP = "op"
        const val SERVICE_PREFIX = "onePassword-"
        const val NAME_HASH_LENGTH = 12

        fun describe(reference: CredentialReference): String = when (reference) {
            is CredentialReference.EnvironmentVariable -> "env:${reference.name}"
            is CredentialReference.SystemProperty -> "sys:${reference.name}"
            is CredentialReference.Literal -> error("unreachable")
        }

        /** Encodes an identity part so that unset, empty and `|`-containing values stay distinct. */
        fun part(value: String?): String = value?.let { "${it.length}:$it" } ?: "-"

        fun serviceName(identity: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(identity.toByteArray(Charsets.UTF_8))
            return SERVICE_PREFIX + digest.joinToString("") { "%02x".format(it) }.take(NAME_HASH_LENGTH)
        }
    }
}
