@file:JvmName("GcpCredentialGuards")

package com.kelvsyc.gradle.google.cloud

import org.gradle.api.provider.Provider
import org.gradle.api.provider.ProviderFactory
import org.gradle.api.services.BuildService

/**
 * Returns the guard of a credential chain link that reads through the Google Cloud build service [service]: the
 * reason the link does not apply on this machine, or absent when it does, decided at execution from the service's
 * credential mode without reading a secret.
 *
 * | Credential mode | Guard |
 * |---|---|
 * | unset | fails: choose a credential mode explicitly |
 * | no credentials, application default | applies |
 * | service account key file, external account config file | applies when the file exists |
 * | service account JSON, access token, external account config, workload identity reference | applies when the reference is set and non-empty |
 *
 * @param service the registered build service, from `gradle.sharedServices.registerIfAbsent`
 */
fun ProviderFactory.gcpCredentialGuard(
    service: Provider<out BuildService<out GcpBuildServiceParams>>,
): Provider<String> = of(GcpCredentialGuardValueSource::class.java) { parameters.service.set(service) }
