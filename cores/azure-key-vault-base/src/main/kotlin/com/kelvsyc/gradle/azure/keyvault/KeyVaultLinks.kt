@file:JvmName("KeyVaultLinks")

package com.kelvsyc.gradle.azure.keyvault

import com.kelvsyc.gradle.azure.azureCredentialGuard
import com.kelvsyc.gradle.credentials.CredentialLink
import org.gradle.api.provider.Provider
import org.gradle.api.provider.ProviderFactory

/**
 * Returns a credential chain link to the secret [secretName], read through [service] with
 * [KeyVaultSecretValueSource]: absent when the secret (or the requested [version]) does not exist, so the chain moves
 * on. It does not apply when the service's credentials are not set up on this machine (see [azureCredentialGuard]).
 *
 * @param service the registered build service, from `gradle.sharedServices.registerIfAbsent`
 * @param secretName the secret's name
 * @param version the secret's version, or `null` for the latest
 */
@JvmOverloads
fun ProviderFactory.keyVaultSecretLink(
    service: Provider<SecretClientBuildService>,
    secretName: String,
    version: String? = null,
): CredentialLink {
    val value = of(KeyVaultSecretValueSource::class.java) {
        parameters.service.set(service)
        parameters.secretName.set(secretName)
        version?.let { parameters.version.set(it) }
    }
    return CredentialLink("Azure Key Vault secret '$secretName'", value, azureCredentialGuard(service))
}
