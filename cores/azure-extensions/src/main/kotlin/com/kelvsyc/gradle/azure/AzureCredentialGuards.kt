@file:JvmName("AzureCredentialGuards")

package com.kelvsyc.gradle.azure

import org.gradle.api.provider.Provider
import org.gradle.api.provider.ProviderFactory
import org.gradle.api.services.BuildService

/**
 * Returns the guard of a credential chain link that reads through the Azure build service [service]: the reason the
 * link does not apply on this machine, or absent when it does, decided at execution from the service's credential
 * mode without reading a secret.
 *
 * | Credential mode | Guard |
 * |---|---|
 * | unset | fails: choose a credential mode explicitly |
 * | no credentials, default credential, managed identity | applies |
 * | client secret, SAS token, shared key | applies when the reference is set and non-empty |
 *
 * @param service the registered build service, from `gradle.sharedServices.registerIfAbsent`
 */
fun ProviderFactory.azureCredentialGuard(
    service: Provider<out BuildService<out AzureBuildServiceParams>>,
): Provider<String> = of(AzureCredentialGuardValueSource::class.java) { parameters.service.set(service) }
