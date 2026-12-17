package com.kelvsyc.gradle.onepassword

import org.gradle.api.provider.Property
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import org.gradle.api.tasks.Internal

/**
 * [ValueSource] that reads the value of a 1Password secret reference through [OnePasswordService.secret].
 *
 * Use [OnePasswordExtension.secret] rather than creating it directly.
 *
 * Absent when the item, or the field in an existing item, does not exist; every other failure (a vault that does not
 * exist, authentication, `op` itself) fails the build. See
 * [Secret stores](https://github.com/kelvSYC/gradle-tools/blob/main/docs/secret-stores.md).
 *
 * **Configuration cache and sensitive values:** the result is computed when it is first needed and is not stored in
 * the configuration cache. Reading it during configuration (`get()` in a build script or a plugin's `apply`) uses the
 * build service at configuration time: with the configuration cache on, that fails the build and no entry is stored;
 * without it, the value is computed during configuration. As a task `@Input` it is also recorded in plaintext in
 * Gradle's execution history. For a sensitive value, wire the provider into an `@Internal` task property, a worker
 * parameter or a build service parameter, and read it only during execution. See
 * [Sensitive values](https://github.com/kelvSYC/gradle-tools/blob/main/docs/sensitive-values.md).
 *
 * Abstract only so that Gradle can generate [getParameters]; not designed to be extended.
 */
abstract class OnePasswordSecretValueSource : ValueSource<String, OnePasswordSecretValueSource.Params> {
    /** Parameters of [OnePasswordSecretValueSource]. */
    interface Params : ValueSourceParameters {
        /** The build service that runs `op`; a provider registered with `gradle.sharedServices`. */
        @get:Internal
        val service: Property<OnePasswordService>

        /** The field reference, `op://vault/item/[section/]field[?attribute=otp|type]`. */
        @get:Internal
        val reference: Property<String>
    }

    override fun obtain(): String? = parameters.service.get().secret(parameters.reference.get())
}
