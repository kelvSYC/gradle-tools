package com.kelvsyc.gradle.clients.fixtures

import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters

/**
 * Stands in for a secret store: every `obtain()` returns a new value, `secret-<n>`, counting calls in [Params.counterFile].
 *
 * Since the value changes on every call, a build that reuses its configuration cache entry and still sees the next
 * value has computed it during execution rather than restoring it from the cache.
 */
abstract class CountingSecretSource : ValueSource<String, CountingSecretSource.Params> {
    /** Parameters of [CountingSecretSource]. */
    interface Params : ValueSourceParameters {
        /** The file holding the number of `obtain()` calls so far. */
        val counterFile: RegularFileProperty
    }

    override fun obtain(): String {
        val file = parameters.counterFile.get().asFile
        val count = (if (file.exists()) file.readText().trim().toInt() else 0) + 1
        file.writeText(count.toString())
        return "secret-$count"
    }
}
