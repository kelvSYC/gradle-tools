package com.kelvsyc.gradle.aws.java

import com.kelvsyc.gradle.clients.CredentialReference
import com.kelvsyc.gradle.clients.StoredCredential
import org.gradle.api.credentials.PasswordCredentials
import org.gradle.api.provider.Provider
import org.gradle.api.credentials.AwsCredentials as GradleAwsCredentials

/**
 * Configures these parameters to use
 * [AnonymousCredentialsProvider][software.amazon.awssdk.auth.credentials.AnonymousCredentialsProvider].
 */
fun AwsBuildServiceParams.anonymous() {
    credentialSource.set(AwsCredentialSource.ANONYMOUS)
}

/**
 * Configures these parameters to use
 * [DefaultCredentialsProvider][software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider],
 * which resolves credentials from environment variables, `~/.aws/credentials`, EC2/ECS/EKS
 * instance metadata, and other standard sources.
 */
fun AwsBuildServiceParams.defaultCredentials() {
    credentialSource.set(AwsCredentialSource.DEFAULT_CHAIN)
}

/**
 * Configures these parameters to use a
 * [StaticCredentialsProvider][software.amazon.awssdk.auth.credentials.StaticCredentialsProvider]
 * with [AwsBasicCredentials][software.amazon.awssdk.auth.credentials.AwsBasicCredentials].
 *
 * By default, credentials are resolved from the standard AWS environment variables. Callers may
 * provide explicit [CredentialReference] instances to override this behavior.
 */
fun AwsBuildServiceParams.staticCredentials(
    accessKey: CredentialReference = CredentialReference.EnvironmentVariable("AWS_ACCESS_KEY_ID"),
    secretKey: CredentialReference = CredentialReference.EnvironmentVariable("AWS_SECRET_ACCESS_KEY"),
) {
    credentialSource.set(AwsCredentialSource.STATIC)
    accessKeyIdRef.set(accessKey)
    secretAccessKeyRef.set(secretKey)
}

/**
 * Configures these parameters to use a
 * [StaticCredentialsProvider][software.amazon.awssdk.auth.credentials.StaticCredentialsProvider]
 * with [AwsSessionCredentials][software.amazon.awssdk.auth.credentials.AwsSessionCredentials].
 *
 * By default, credentials are resolved from the standard AWS environment variables. Callers may
 * provide explicit [CredentialReference] instances to override this behavior.
 */
fun AwsBuildServiceParams.sessionCredentials(
    accessKey: CredentialReference = CredentialReference.EnvironmentVariable("AWS_ACCESS_KEY_ID"),
    secretKey: CredentialReference = CredentialReference.EnvironmentVariable("AWS_SECRET_ACCESS_KEY"),
    token: CredentialReference = CredentialReference.EnvironmentVariable("AWS_SESSION_TOKEN"),
) {
    credentialSource.set(AwsCredentialSource.STATIC)
    accessKeyIdRef.set(accessKey)
    secretAccessKeyRef.set(secretKey)
    sessionTokenRef.set(token)
}

/**
 * Configures these parameters to use a
 * [ProfileCredentialsProvider][software.amazon.awssdk.auth.credentials.ProfileCredentialsProvider]
 * for the named profile.
 */
fun AwsBuildServiceParams.profileCredentials(profile: String) {
    credentialSource.set(AwsCredentialSource.PROFILE)
    credentialsProfile.set(profile)
}

/**
 * Configures these parameters to use a
 * [StaticCredentialsProvider][software.amazon.awssdk.auth.credentials.StaticCredentialsProvider]
 * sourced from Gradle [PasswordCredentials], mapping [PasswordCredentials.getUsername] to the
 * access key ID and [PasswordCredentials.getPassword] to the secret access key.
 *
 * **Deprecated — configuration cache unsafe.** Gradle reads [PasswordCredentials] providers during
 * configuration, however they are used, and this function puts the values into the parameters
 * during configuration, so the Gradle configuration cache stores them in plaintext.
 *
 * **Prefer** [staticCredentials] with [CredentialReference.EnvironmentVariable] or
 * [CredentialReference.SystemProperty]. For a value in `gradle.properties` or a secret store, set
 * the parameters to a lazy provider with
 * [asCredentialReference][com.kelvsyc.gradle.clients.asCredentialReference], which keeps it out of the cache:
 *
 * ```kotlin
 * credentialSource.set(AwsCredentialSource.STATIC)
 * accessKeyIdRef.set(providers.gradleProperty("awsAccessKeyId").asCredentialReference())
 * secretAccessKeyRef.set(providers.gradleProperty("awsSecretAccessKey").asCredentialReference())
 * ```
 */
@Deprecated(
    "Gradle reads PasswordCredentials during configuration, so the configuration cache stores " +
        "the credential values. Prefer staticCredentials() with CredentialReference.EnvironmentVariable " +
        "or CredentialReference.SystemProperty, or set accessKeyIdRef and secretAccessKeyRef to a lazy " +
        "provider with asCredentialReference().",
    level = DeprecationLevel.WARNING,
)
@OptIn(StoredCredential::class)
@JvmName("fromPasswordCredentials")
fun AwsBuildServiceParams.from(credentials: Provider<PasswordCredentials>) {
    credentialSource.set(AwsCredentialSource.STATIC)
    accessKeyIdRef.set(credentials.map { CredentialReference.Literal(it.username ?: "") }.get())
    secretAccessKeyRef.set(credentials.map { CredentialReference.Literal(it.password ?: "") }.get())
}

/**
 * Configures these parameters to use a
 * [StaticCredentialsProvider][software.amazon.awssdk.auth.credentials.StaticCredentialsProvider]
 * sourced from Gradle [AwsCredentials][GradleAwsCredentials]. When
 * [AwsCredentials.getSessionToken][GradleAwsCredentials.getSessionToken] is non-null,
 * [AwsSessionCredentials][software.amazon.awssdk.auth.credentials.AwsSessionCredentials] are
 * used; otherwise [AwsBasicCredentials][software.amazon.awssdk.auth.credentials.AwsBasicCredentials].
 *
 * **Deprecated — configuration cache unsafe.** Gradle reads [GradleAwsCredentials] providers during
 * configuration, however they are used, and this function puts the values into the parameters
 * during configuration, so the Gradle configuration cache stores them in plaintext.
 *
 * **Prefer** [staticCredentials] or [sessionCredentials] with [CredentialReference.EnvironmentVariable] or
 * [CredentialReference.SystemProperty]. For a value in `gradle.properties` or a secret store, set
 * the parameters to a lazy provider with
 * [asCredentialReference][com.kelvsyc.gradle.clients.asCredentialReference], which keeps it out of the cache:
 *
 * ```kotlin
 * credentialSource.set(AwsCredentialSource.STATIC)
 * accessKeyIdRef.set(providers.gradleProperty("awsAccessKeyId").asCredentialReference())
 * secretAccessKeyRef.set(providers.gradleProperty("awsSecretAccessKey").asCredentialReference())
 * ```
 */
@Deprecated(
    "Gradle reads AwsCredentials during configuration, so the configuration cache stores the " +
        "credential values. Prefer staticCredentials() or sessionCredentials() with " +
        "CredentialReference.EnvironmentVariable or CredentialReference.SystemProperty, or set the " +
        "*Ref parameters to a lazy provider with asCredentialReference().",
    level = DeprecationLevel.WARNING,
)
@OptIn(StoredCredential::class)
@JvmName("fromAwsCredentials")
fun AwsBuildServiceParams.from(credentials: Provider<GradleAwsCredentials>) {
    credentialSource.set(AwsCredentialSource.STATIC)
    val creds = credentials.get()
    accessKeyIdRef.set(CredentialReference.Literal(creds.accessKey ?: ""))
    secretAccessKeyRef.set(CredentialReference.Literal(creds.secretKey ?: ""))
    val token = creds.sessionToken
    if (token != null && token.isNotEmpty()) {
        sessionTokenRef.set(CredentialReference.Literal(token))
    }
}
