package com.kelvsyc.gradle.credentials

import com.kelvsyc.gradle.clients.CredentialReference
import com.kelvsyc.gradle.clients.asCredentialReference
import org.gradle.api.Action
import org.gradle.api.Named
import org.gradle.api.model.ObjectFactory
import org.gradle.api.provider.Property
import org.gradle.api.provider.Provider
import org.gradle.api.provider.ProviderFactory
import javax.inject.Inject

/**
 * A declared, ordered chain of places a credential may come from.
 *
 * When [value] is read, the links are tried in the order they were added: a link is used when it applies
 * ([CredentialLink.notApplicable] absent), its conditions ([CredentialLinkSpec.onlyIf]) are all `true` and its value
 * is present. The first such link wins and later links are not read. A link whose guard or value fails fails the read.
 * When every link is skipped, the read fails with [ChainExhaustedValueSource]'s message, listing each link and why it
 * was skipped.
 *
 * Created by [CredentialChainsExtension.register]; `abstract` only so that Gradle can instantiate it, not to be extended.
 *
 * ## Configuration cache and sensitive values
 *
 * Nothing about the chain is evaluated during configuration: guards, conditions and values are read during execution,
 * when [value] is first read, and again on every build that reuses the configuration cache. Wire [value] or
 * [reference] into an `@Internal` task property or a build service parameter; reading it during configuration
 * (`get()`, `orNull`) stores the secret in the cache entry. See
 * [Sensitive values](https://github.com/kelvSYC/gradle-tools/blob/main/docs/sensitive-values.md).
 */
abstract class CredentialChain @Inject constructor(
    private val chainName: String,
    private val objects: ObjectFactory,
    private val providers: ProviderFactory,
) : Named {
    private class Entry(val link: CredentialLink, val conditions: List<Provider<Boolean>>)

    private class LinkSpec : CredentialLinkSpec {
        val conditions = mutableListOf<Provider<Boolean>>()

        override fun onlyIf(condition: Provider<Boolean>) {
            conditions += condition.orElse(false)
        }
    }

    private val entries = mutableListOf<Entry>()
    private val composed: Property<String> = objects.property(String::class.java)

    init {
        compose()
    }

    override fun getName(): String = chainName

    /** The credential: the value of the first link that has it. */
    val value: Provider<String> get() = composed

    /** [value] as a [CredentialReference], for credential parameters of tasks and build services. */
    val reference: Provider<CredentialReference> get() = composed.asCredentialReference()

    /** Adds [link] to the end of the chain. */
    fun from(link: CredentialLink) = from(link) { }

    /** Adds [link] to the end of the chain, configured by [configure]. */
    fun from(link: CredentialLink, configure: Action<in CredentialLinkSpec>) {
        val spec = LinkSpec()
        configure.execute(spec)
        entries += Entry(link, spec.conditions.toList())
        compose()
    }

    /**
     * Adds a link over any [value] that follows the read contract, described by [description]. It always applies,
     * unless [configure] adds conditions.
     */
    @JvmOverloads
    fun from(description: String, value: Provider<String>, configure: Action<in CredentialLinkSpec> = Action { }) =
        from(CredentialLink(description, value, objects.property(String::class.java)), configure)

    private fun compose() {
        val exhausted = providers.of(ChainExhaustedValueSource::class.java) {
            parameters.chainName.set(chainName)
            entries.forEach { entry ->
                parameters.descriptions.add(entry.link.description)
                parameters.reasons.add(reason(entry))
            }
        }
        composed.set(entries.map(::gated).reduceOrNull { a, b -> a.orElse(b) }?.orElse(exhausted) ?: exhausted)
    }

    // Only map, zip, filter and orElse: flatMap and provider lambdas are evaluated when the configuration cache entry
    // is stored (see INTERNALS.md).
    private fun gated(entry: Entry): Provider<String> {
        val applies = entry.link.notApplicable.map { false }.orElse(true)
        return entry.conditions.fold(applies, ::and).filter { it }.zip(entry.link.value) { _, value -> value }
    }

    private fun reason(entry: Entry): Provider<String> {
        val conditions = entry.conditions.fold(constant(true), ::and)
        return entry.link.notApplicable.map { "not applicable: $it" }
            .orElse(conditions.map { if (it) "not found" else "condition false" })
    }

    private fun and(a: Provider<Boolean>, b: Provider<Boolean>): Provider<Boolean> = a.zip(b) { x, y -> x && y }

    private fun constant(value: Boolean): Provider<Boolean> = objects.property(Boolean::class.java).value(value)
}
