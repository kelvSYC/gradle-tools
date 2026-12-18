@file:JvmName("AwsCredentialGuards")

package com.kelvsyc.gradle.aws.kotlin

import org.gradle.api.provider.Provider
import org.gradle.api.provider.ProviderFactory
import org.gradle.api.services.BuildService

/**
 * Returns the guard of a credential chain link that reads through the AWS build service [service]: the reason the
 * link does not apply on this machine, or absent when it does, decided at execution from the service's credential
 * mode without reading a secret.
 *
 * | Credential mode | Guard |
 * |---|---|
 * | unset | fails: choose a credential mode explicitly |
 * | anonymous, default chain | applies |
 * | static or session credentials | applies when every configured reference is set and non-empty |
 * | profile | applies when the profile is defined in the config or credentials file |
 *
 * @param service the registered build service, from `gradle.sharedServices.registerIfAbsent`
 */
fun ProviderFactory.awsCredentialGuard(service: Provider<out BuildService<out AwsBuildServiceParams>>): Provider<String> =
    of(AwsCredentialGuardValueSource::class.java) { parameters.service.set(service) }
