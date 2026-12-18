package com.kelvsyc.gradle.google.cloud

import com.kelvsyc.gradle.credentials.GuardEnvironment
import org.gradle.api.GradleException
import org.gradle.api.provider.Property
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import org.gradle.api.services.BuildService

/**
 * The guard of a credential chain link that reads through a Google Cloud build service: the reason the link does not
 * apply on this machine, or absent when it does. Decided from the service's credential mode, without reading a secret
 * (see [gcpGuardReason]). The service is started, which builds no client, so no Google Cloud call is made.
 *
 * ## Configuration cache and sensitive values
 *
 * This value source never returns a secret: it reads only whether credential references are set and credential files
 * exist, during execution, when the chain's value is read. See
 * [Sensitive values](https://github.com/kelvSYC/gradle-tools/blob/main/docs/sensitive-values.md).
 */
internal abstract class GcpCredentialGuardValueSource : ValueSource<String, GcpCredentialGuardValueSource.Parameters> {
    /**
     * Parameters of [GcpCredentialGuardValueSource].
     */
    interface Parameters : ValueSourceParameters {
        /** The build service the link reads through; its parameters must be [GcpBuildServiceParams]. */
        val service: Property<BuildService<*>>
    }

    override fun obtain(): String? =
        gcpGuardReason(parameters.service.get().parameters as GcpBuildServiceParams, GuardEnvironment.SYSTEM)
}

/**
 * The rule of [GcpCredentialGuardValueSource]: an unset credential source fails, as does a mode whose reference or
 * file is not configured; no credentials and application default credentials apply; a key or config file applies
 * when it exists; a JSON, token or workload identity reference applies when it is set.
 *
 * @throws GradleException when the credential mode is not configured
 */
internal fun gcpGuardReason(params: GcpBuildServiceParams, environment: GuardEnvironment): String? =
    when (params.credentialSource.orNull) {
        null -> throw GradleException(
            "The Google Cloud build service has no credential source: choose one explicitly (noCredentials(), " +
                "applicationDefault(), serviceAccount(…), accessToken(…), externalAccount(…) or workloadIdentity(…))",
        )
        GcpCredentialSource.NONE, GcpCredentialSource.APPLICATION_DEFAULT -> null
        GcpCredentialSource.SERVICE_ACCOUNT_JSON_FILE -> environment.missingFile(
            "service account key file",
            required(params.credentialsFile.orNull?.asFile, "credentialsFile"),
        )
        GcpCredentialSource.SERVICE_ACCOUNT_JSON_ENV ->
            environment.missing(required(params.credentialsJsonRef.orNull, "credentialsJsonRef"))
        GcpCredentialSource.ACCESS_TOKEN ->
            environment.missing(required(params.accessTokenRef.orNull, "accessTokenRef"))
        GcpCredentialSource.EXTERNAL_ACCOUNT_CONFIG_FILE -> environment.missingFile(
            "external account config file",
            required(params.externalAccountConfigFile.orNull?.asFile, "externalAccountConfigFile"),
        )
        GcpCredentialSource.EXTERNAL_ACCOUNT_CONFIG_ENV ->
            environment.missing(required(params.externalAccountConfigRef.orNull, "externalAccountConfigRef"))
        GcpCredentialSource.WORKLOAD_IDENTITY_OIDC ->
            environment.missing(required(params.workloadIdentityTokenRef.orNull, "workloadIdentityTokenRef"))
    }

private fun <T : Any> required(value: T?, name: String): T = value
    ?: throw GradleException("The Google Cloud build service's credential source needs $name, which is not set")
