package com.kelvsyc.gradle.aws.kotlin

import com.kelvsyc.gradle.credentials.GuardEnvironment
import org.gradle.api.GradleException
import org.gradle.api.provider.Property
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import org.gradle.api.services.BuildService

/**
 * The guard of a credential chain link that reads through an AWS build service: the reason the link does not apply on
 * this machine, or absent when it does. Decided from the service's credential mode, without reading a secret (see
 * [awsGuardReason]). The service is started, which builds no client, so no AWS call is made.
 *
 * ## Configuration cache and sensitive values
 *
 * This value source never returns a secret: it reads only whether credential references are set and whether a profile
 * is defined, during execution, when the chain's value is read. See
 * [Sensitive values](https://github.com/kelvSYC/gradle-tools/blob/main/docs/sensitive-values.md).
 */
internal abstract class AwsCredentialGuardValueSource :
    ValueSource<String, AwsCredentialGuardValueSource.Parameters> {
    /**
     * Parameters of [AwsCredentialGuardValueSource].
     */
    interface Parameters : ValueSourceParameters {
        /** The build service the link reads through; its parameters must be [AwsBuildServiceParams]. */
        val service: Property<BuildService<*>>
    }

    override fun obtain(): String? {
        val environment = GuardEnvironment.SYSTEM
        val home = awsHome(environment)
        return awsGuardReason(parameters.service.get().parameters as AwsBuildServiceParams, environment) {
            awsProfileDefined(it, environment, home, ::readProfileFile)
        }
    }
}

/**
 * The rule of [AwsCredentialGuardValueSource]: an unset credential source fails, as does a mode whose required
 * reference is not configured; anonymous and the default chain apply; static credentials apply when every configured
 * reference is set; a profile applies when [profileDefined], which fails when a profile file exists but cannot be read.
 *
 * @throws GradleException when the credential mode is not configured
 */
internal fun awsGuardReason(
    params: AwsBuildServiceParams,
    environment: GuardEnvironment,
    profileDefined: (String) -> Boolean,
): String? = when (params.credentialSource.orNull) {
    null -> throw GradleException(
        "The AWS build service has no credential source: choose one explicitly (anonymous(), defaultCredentials(), " +
            "staticCredentials(…), sessionCredentials(…) or profileCredentials(…))",
    )
    AwsCredentialSource.ANONYMOUS, AwsCredentialSource.DEFAULT_CHAIN -> null
    AwsCredentialSource.STATIC -> environment.missingAll(
        listOfNotNull(
            required(params.accessKeyIdRef.orNull, "accessKeyIdRef"),
            required(params.secretAccessKeyRef.orNull, "secretAccessKeyRef"),
            params.sessionTokenRef.orNull,
        ),
    )
    AwsCredentialSource.PROFILE -> required(params.credentialsProfile.orNull, "credentialsProfile").let { profile ->
        "AWS profile '$profile' is not defined".takeIf { !profileDefined(profile) }
    }
}

private fun <T : Any> required(value: T?, name: String): T = value
    ?: throw GradleException("The AWS build service's credential source needs $name, which is not set")

