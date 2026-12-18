package com.kelvsyc.gradle.hashicorp.vault

import com.kelvsyc.gradle.credentials.GuardEnvironment
import org.gradle.api.GradleException
import org.gradle.api.provider.Property
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import org.gradle.api.services.BuildService
import java.io.File

/**
 * The guard of a credential chain link that reads through a Vault build service: the reason the link does not apply on
 * this machine, or absent when it does. Decided from the service's authentication method, without reading a secret
 * (see [vaultGuardReason]). The service is started, which logs in to nothing, so no Vault call is made.
 *
 * ## Configuration cache and sensitive values
 *
 * This value source never returns a secret: it reads only whether credential references are set and whether the
 * Kubernetes token file exists, during execution, when the chain's value is read. See
 * [Sensitive values](https://github.com/kelvSYC/gradle-tools/blob/main/docs/sensitive-values.md).
 */
internal abstract class VaultCredentialGuardValueSource :
    ValueSource<String, VaultCredentialGuardValueSource.Parameters> {
    /**
     * Parameters of [VaultCredentialGuardValueSource].
     */
    interface Parameters : ValueSourceParameters {
        /** The build service the link reads through; its parameters must be [VaultBuildServiceParams]. */
        val service: Property<BuildService<*>>
    }

    override fun obtain(): String? =
        vaultGuardReason(parameters.service.get().parameters as VaultBuildServiceParams, GuardEnvironment.SYSTEM)
}

/**
 * The rule of [VaultCredentialGuardValueSource]: an unset authentication method fails, as does a method whose
 * reference is not configured; a token, AppRole secret ID or GCP JWT applies when its reference is set; Kubernetes
 * applies when its service account token file exists; Azure MSI and AWS IAM apply, and then always fail the build,
 * as neither is supported in the build.
 *
 * @throws GradleException when the authentication method is not configured
 */
internal fun vaultGuardReason(params: VaultBuildServiceParams, environment: GuardEnvironment): String? =
    when (params.credentialSource.orNull) {
        null -> throw GradleException(
            "The Vault build service has no credential source: choose one explicitly (tokenAuth(…), " +
                "appRoleAuth(…), kubernetesAuth(…), gcpAuth(…), azureMsiAuth() or awsIamAuth())",
        )
        VaultCredentialSource.TOKEN -> environment.missing(required(params.tokenRef.orNull, "tokenRef"))
        VaultCredentialSource.APP_ROLE -> environment.missing(required(params.secretIdRef.orNull, "secretIdRef"))
        VaultCredentialSource.GCP -> environment.missing(required(params.jwtRef.orNull, "jwtRef"))
        VaultCredentialSource.KUBERNETES -> environment.missingFile(
            "Kubernetes service account token",
            File(required(params.kubernetesJwtPath.orNull, "kubernetesJwtPath")),
        )
        VaultCredentialSource.AZURE_MSI, VaultCredentialSource.AWS_IAM -> null
    }

private fun <T : Any> required(value: T?, name: String): T = value
    ?: throw GradleException("The Vault build service's credential source needs $name, which is not set")
