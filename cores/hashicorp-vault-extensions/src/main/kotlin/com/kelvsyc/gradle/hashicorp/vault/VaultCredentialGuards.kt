@file:JvmName("VaultCredentialGuards")

package com.kelvsyc.gradle.hashicorp.vault

import org.gradle.api.provider.Provider
import org.gradle.api.provider.ProviderFactory
import org.gradle.api.services.BuildService

/**
 * Returns the guard of a credential chain link that reads through the Vault build service [service]: the reason the
 * link does not apply on this machine, or absent when it does, decided at execution from the service's authentication
 * method without reading a secret.
 *
 * | Authentication method | Guard |
 * |---|---|
 * | unset | fails: choose a method explicitly |
 * | token, AppRole, GCP | applies when the token, secret ID or JWT reference is set and non-empty |
 * | Kubernetes | applies when the service account token file exists |
 * | Azure MSI, AWS IAM | applies, then always fails: neither is supported in the build |
 *
 * @param service the registered build service, from `gradle.sharedServices.registerIfAbsent`
 */
fun ProviderFactory.vaultCredentialGuard(
    service: Provider<out BuildService<out VaultBuildServiceParams>>,
): Provider<String> = of(VaultCredentialGuardValueSource::class.java) { parameters.service.set(service) }
