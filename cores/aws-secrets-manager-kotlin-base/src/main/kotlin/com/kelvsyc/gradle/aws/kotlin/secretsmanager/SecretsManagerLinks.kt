@file:JvmName("SecretsManagerLinks")

package com.kelvsyc.gradle.aws.kotlin.secretsmanager

import com.kelvsyc.gradle.aws.kotlin.awsCredentialGuard
import com.kelvsyc.gradle.credentials.CredentialLink
import org.gradle.api.provider.Provider
import org.gradle.api.provider.ProviderFactory

/**
 * Returns a credential chain link to the secret [secretName], read through [service] with [SecretsManagerValueSource]:
 * absent when the secret does not exist, so the chain moves on. It does not apply when the service's credentials are
 * not set up on this machine (see [awsCredentialGuard]).
 *
 * @param service the registered build service, from `gradle.sharedServices.registerIfAbsent`
 * @param secretName the secret's name or ARN
 */
fun ProviderFactory.secretsManagerLink(
    service: Provider<SecretsManagerClientBuildService>,
    secretName: String,
): CredentialLink {
    val value = of(SecretsManagerValueSource::class.java) {
        parameters.service.set(service)
        parameters.secretName.set(secretName)
    }
    return CredentialLink("AWS Secrets Manager secret '$secretName'", value, awsCredentialGuard(service))
}
