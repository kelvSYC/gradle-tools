@file:JvmName("SecretManagerLinks")

package com.kelvsyc.gradle.google.cloud.secretmanager

import com.kelvsyc.gradle.credentials.CredentialLink
import com.kelvsyc.gradle.google.cloud.gcpCredentialGuard
import org.gradle.api.provider.Provider
import org.gradle.api.provider.ProviderFactory

/**
 * Returns a credential chain link to the secret [secretId] in [projectId], read through [service] with
 * [SecretManagerValueSource]: absent when the secret or version does not exist, so the chain moves on. It does not
 * apply when the service's credentials are not set up on this machine (see [gcpCredentialGuard]).
 *
 * @param service the registered build service, from `gradle.sharedServices.registerIfAbsent`
 * @param projectId the project that holds the secret
 * @param secretId the secret's ID
 * @param versionId the version to read
 */
@JvmOverloads
fun ProviderFactory.secretManagerLink(
    service: Provider<SecretManagerServiceClientBuildService>,
    projectId: String,
    secretId: String,
    versionId: String = "latest",
): CredentialLink {
    val value = of(SecretManagerValueSource::class.java) {
        parameters.service.set(service)
        parameters.projectId.set(projectId)
        parameters.secretId.set(secretId)
        parameters.versionId.set(versionId)
    }
    return CredentialLink(
        "Google Secret Manager secret '$secretId' in project '$projectId'",
        value,
        gcpCredentialGuard(service),
    )
}
