@file:JvmName("SsmLinks")

package com.kelvsyc.gradle.aws.kotlin.ssm

import com.kelvsyc.gradle.aws.kotlin.awsCredentialGuard
import com.kelvsyc.gradle.credentials.CredentialLink
import org.gradle.api.provider.Provider
import org.gradle.api.provider.ProviderFactory

/**
 * Returns a credential chain link to the parameter [parameterName], read through [service] with
 * [GetParameterValueSource]: absent when the parameter does not exist, so the chain moves on. It does not apply when
 * the service's credentials are not set up on this machine (see [awsCredentialGuard]).
 *
 * @param service the registered build service, from `gradle.sharedServices.registerIfAbsent`
 * @param parameterName the parameter's name
 * @param withDecryption whether a `SecureString` parameter is decrypted
 */
@JvmOverloads
fun ProviderFactory.ssmParameterLink(
    service: Provider<SsmClientBuildService>,
    parameterName: String,
    withDecryption: Boolean = true,
): CredentialLink {
    val value = of(GetParameterValueSource::class.java) {
        parameters.service.set(service)
        parameters.parameterName.set(parameterName)
        parameters.withDecryption.set(withDecryption)
    }
    return CredentialLink("AWS SSM parameter '$parameterName'", value, awsCredentialGuard(service))
}
