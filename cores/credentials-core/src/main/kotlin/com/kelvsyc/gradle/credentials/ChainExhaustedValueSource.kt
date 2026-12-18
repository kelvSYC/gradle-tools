package com.kelvsyc.gradle.credentials

import org.gradle.api.GradleException
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters

/**
 * The end of a [CredentialChain]: fails, naming the chain and every link with the reason it was skipped.
 *
 * It is obtained only when no link of the chain has the credential.
 *
 * ## Configuration cache and sensitive values
 *
 * This value source never holds a secret: its parameters are descriptions and skip reasons. It is obtained during
 * execution, when the chain's value is read. See
 * [Sensitive values](https://github.com/kelvSYC/gradle-tools/blob/main/docs/sensitive-values.md).
 */
internal abstract class ChainExhaustedValueSource : ValueSource<String, ChainExhaustedValueSource.Parameters> {
    /**
     * Parameters of [ChainExhaustedValueSource].
     */
    interface Parameters : ValueSourceParameters {
        /** Name of the chain. */
        val chainName: Property<String>

        /** Description of each link, in chain order. */
        val descriptions: ListProperty<String>

        /** Reason each link was skipped, in chain order. */
        val reasons: ListProperty<String>
    }

    override fun obtain(): String? {
        val links = parameters.descriptions.get().zip(parameters.reasons.get()).joinToString("") { (description, reason) ->
            "\n- $description: $reason"
        }
        throw GradleException("chain '${parameters.chainName.get()}' has no value:$links")
    }
}
