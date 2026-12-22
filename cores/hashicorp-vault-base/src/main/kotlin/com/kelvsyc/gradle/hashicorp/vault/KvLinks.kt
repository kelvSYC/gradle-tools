@file:JvmName("KvLinks")

package com.kelvsyc.gradle.hashicorp.vault

import com.kelvsyc.gradle.credentials.CredentialLink
import org.gradle.api.provider.Provider
import org.gradle.api.provider.ProviderFactory

/**
 * Returns a credential chain link to the field [key] of the KV secret at [path], read through [service] with
 * [KvSecretValueSource]: absent when the secret or field does not exist, so the chain moves on. It does not apply
 * when the service's credentials are not set up on this machine (see [vaultCredentialGuard]).
 *
 * @param service the registered build service, from `gradle.sharedServices.registerIfAbsent`
 * @param path the secret's path
 * @param key the field to read
 */
fun ProviderFactory.kvSecretLink(
    service: Provider<VaultClientBuildService>,
    path: String,
    key: String,
): CredentialLink {
    val value = of(KvSecretValueSource::class.java) {
        parameters.service.set(service)
        parameters.path.set(path)
        parameters.key.set(key)
    }
    return CredentialLink("Vault KV secret '$path' key '$key'", value, vaultCredentialGuard(service))
}
