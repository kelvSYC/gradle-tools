package com.kelvsyc.gradle.azure

import com.kelvsyc.gradle.credentials.GuardEnvironment
import org.gradle.api.GradleException
import org.gradle.api.provider.Property
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import org.gradle.api.services.BuildService

/**
 * The guard of a credential chain link that reads through an Azure build service: the reason the link does not apply
 * on this machine, or absent when it does. Decided from the service's credential mode, without reading a secret (see
 * [azureGuardReason]). The service is started, which builds no client, so no Azure call is made.
 *
 * ## Configuration cache and sensitive values
 *
 * This value source never returns a secret: it reads only whether credential references are set, during execution,
 * when the chain's value is read. See
 * [Sensitive values](https://github.com/kelvSYC/gradle-tools/blob/main/docs/sensitive-values.md).
 */
internal abstract class AzureCredentialGuardValueSource :
    ValueSource<String, AzureCredentialGuardValueSource.Parameters> {
    /**
     * Parameters of [AzureCredentialGuardValueSource].
     */
    interface Parameters : ValueSourceParameters {
        /** The build service the link reads through; its parameters must be [AzureBuildServiceParams]. */
        val service: Property<BuildService<*>>
    }

    override fun obtain(): String? =
        azureGuardReason(parameters.service.get().parameters as AzureBuildServiceParams, GuardEnvironment.SYSTEM)
}

/**
 * The rule of [AzureCredentialGuardValueSource]: an unset credential source fails, as does a mode whose reference is
 * not configured; no credentials, the default credential and managed identity apply; a client secret, SAS token or
 * account key applies when its reference is set.
 *
 * @throws GradleException when the credential mode is not configured
 */
internal fun azureGuardReason(params: AzureBuildServiceParams, environment: GuardEnvironment): String? =
    when (params.credentialSource.orNull) {
        null -> throw GradleException(
            "The Azure build service has no credential source: choose one explicitly (noCredentials(), " +
                "defaultCredential(), managedIdentity(…), clientSecret(…), sasToken(…) or sharedKey(…))",
        )
        AzureCredentialSource.NONE, AzureCredentialSource.DEFAULT, AzureCredentialSource.MANAGED_IDENTITY -> null
        AzureCredentialSource.CLIENT_SECRET ->
            environment.missing(required(params.clientSecretRef.orNull, "clientSecretRef"))
        AzureCredentialSource.SAS_TOKEN -> environment.missing(required(params.sasTokenRef.orNull, "sasTokenRef"))
        AzureCredentialSource.STORAGE_ACCOUNT_KEY ->
            environment.missing(required(params.accountKeyRef.orNull, "accountKeyRef"))
    }

private fun <T : Any> required(value: T?, name: String): T = value
    ?: throw GradleException("The Azure build service's credential source needs $name, which is not set")
