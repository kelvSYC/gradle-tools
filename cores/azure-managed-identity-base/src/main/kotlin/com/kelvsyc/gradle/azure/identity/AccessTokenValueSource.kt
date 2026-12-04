package com.kelvsyc.gradle.azure.identity

import com.azure.core.credential.TokenRequestContext
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import org.gradle.api.tasks.Internal

/**
 * [ValueSource] that obtains an OAuth2 access token for the specified scopes using a
 * [ManagedIdentityCredentialBuildService].
 *
 * The returned string is the raw bearer token value. Obtain a scoped token for Azure Resource
 * Manager via scope `https://management.azure.com/.default`.
 *
 * **Configuration cache and sensitive values:** the result is computed when it is first needed and is not stored in
 * the configuration cache, unless something reads it during configuration (`get()` in a build script or a plugin's
 * `apply`). As a task `@Input` it is also recorded in plaintext in Gradle's execution history. For a sensitive value,
 * wire the provider into an `@Internal` task property, a worker parameter or a build service parameter, and read it
 * only during execution. See
 * [Sensitive values](https://github.com/kelvSYC/gradle-tools/blob/main/docs/sensitive-values.md).
 */
abstract class AccessTokenValueSource : ValueSource<String, AccessTokenValueSource.Parameters> {

    /**
     * Parameters for [AccessTokenValueSource].
     */
    interface Parameters : ValueSourceParameters {
        /**
         * The build service managing the managed identity credential.
         */
        @get:Internal
        val service: Property<ManagedIdentityCredentialBuildService>

        /**
         * OAuth2 scopes to request. At least one scope must be provided.
         */
        val scopes: ListProperty<String>
    }

    override fun obtain(): String? {
        val context = TokenRequestContext()
        parameters.scopes.get().forEach { context.addScopes(it) }
        return parameters.service.get().getClient().getToken(context).block()?.token
    }
}
