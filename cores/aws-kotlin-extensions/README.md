# AWS Kotlin Extensions

A Gradle library providing config-cache-safe build service infrastructure and Gradle credential adapters for the AWS
SDK for Kotlin.

## Dependency

This library is a transitive dependency of the AWS Kotlin Base plugins (`aws-s3-kotlin-base`,
`aws-codeartifact-kotlin-base`, etc.). Direct use is only needed when building plugins that define new AWS Kotlin
client build services or client info types.

```kotlin
dependencies {
    implementation("com.kelvsyc.gradle:aws-kotlin-extensions")
}
```

## `AwsBuildServiceParams`

Config-cache-safe `BuildServiceParameters` interface for AWS Kotlin SDK client build services. All fields are
serializable values; credential fields hold a `CredentialReference` (from `clients-base`), so only the lookup metadata,
not the secret, is stored in the configuration cache. Use the extension functions below to configure them rather than
setting fields directly.

| Property | Type | Description |
|---|---|---|
| `region` | `Property<String>` | AWS region identifier (e.g. `"us-east-1"`). Leave unset to delegate region resolution to the AWS SDK for Kotlin's default region provider chain. |
| `credentialSource` | `Property<AwsCredentialSource>` | Which credentials provider to construct. Leave unset for anonymous mode (no `credentialsProvider` is assigned to the client). |
| `accessKeyIdRef` | `Property<CredentialReference>` | Reference to the access key ID, resolved at execution time. Used when `credentialSource` is `STATIC`. |
| `secretAccessKeyRef` | `Property<CredentialReference>` | Reference to the secret access key, resolved at execution time. Used when `credentialSource` is `STATIC`. |
| `sessionTokenRef` | `Property<CredentialReference>` | Reference to the session token for temporary credentials. Optional; used when `credentialSource` is `STATIC`. |
| `credentialsProfile` | `Property<String>` | Named credentials profile. Used when `credentialSource` is `PROFILE`. |

### Extension functions

Configure an `AwsBuildServiceParams` instance atomically using one of these functions:

```kotlin
gradle.sharedServices.registerIfAbsent("s3", S3ClientBuildService::class) {
    parameters {
        region.set("us-east-1")
        defaultCredentials()               // DefaultChainCredentialsProvider
        // anonymous()                     // No credentialsProvider assigned (default)
        // staticCredentials()              // StaticCredentialsProvider from AWS_ACCESS_KEY_ID / AWS_SECRET_ACCESS_KEY
        // staticCredentials(CredentialReference.SystemProperty("aws.akid"), CredentialReference.SystemProperty("aws.secret"))
        // sessionCredentials()             // StaticCredentialsProvider with session Credentials, also reading AWS_SESSION_TOKEN
        // profileCredentials("my-profile")        // ProfileCredentialsProvider
    }
}
```

| Function | Credential result |
|---|---|
| `anonymous()` | No `credentialsProvider` is assigned; the AWS SDK for Kotlin falls back to its own default. |
| `defaultCredentials()` | `DefaultChainCredentialsProvider` (env vars, `~/.aws/credentials`, EC2/ECS metadata, …) |
| `staticCredentials(accessKey, secretKey)` | `StaticCredentialsProvider` with basic `Credentials`. Both arguments are `CredentialReference`s, defaulting to the `AWS_ACCESS_KEY_ID` and `AWS_SECRET_ACCESS_KEY` environment variables. |
| `sessionCredentials(accessKey, secretKey, token)` | `StaticCredentialsProvider` with session `Credentials`. `CredentialReference` arguments, defaulting to `AWS_ACCESS_KEY_ID`, `AWS_SECRET_ACCESS_KEY` and `AWS_SESSION_TOKEN`. |
| `profileCredentials(profile)` | `ProfileCredentialsProvider` for the named profile |
| `from(Provider<PasswordCredentials>)` | **Deprecated.** `StaticCredentialsProvider`; maps `username` → `accessKeyId`, `password` → `secretAccessKey`. Gradle reads credentials providers during configuration, so their values are configuration inputs. |
| `from(Provider<AwsCredentials>)` | **Deprecated.** `StaticCredentialsProvider`; maps Gradle `AwsCredentials` fields; uses session credentials when `sessionToken` is non-null. Gradle reads credentials providers during configuration, so their values are configuration inputs. |

For credentials in `gradle.properties` or a secret store, set the `*Ref` parameters to a lazy provider with
`asCredentialReference()` (from `clients-base`) instead of using `from()`; it keeps the values out of the configuration
cache:

```kotlin
credentialSource.set(AwsCredentialSource.STATIC)
accessKeyIdRef.set(providers.gradleProperty("awsAccessKeyId").asCredentialReference())
secretAccessKeyRef.set(providers.gradleProperty("awsSecretAccessKey").asCredentialReference())
```

## `AbstractAwsKotlinClientBuildService<C, P>`

Abstract base class for AWS Kotlin SDK client build services. Because the AWS Kotlin SDK exposes a service-specific
DSL builder per client (rather than a shared fluent builder type), subclasses apply region and credentials by
reading `resolveRegion()` and `resolveCredentialsProvider()` from inside their DSL block:

```kotlin
abstract class SqsClientBuildService :
    AbstractAwsKotlinClientBuildService<SqsClient, AwsBuildServiceParams>() {
    override fun createClient(): SqsClient = SqsClient {
        resolveRegion()?.let { region = it }
        resolveCredentialsProvider()?.let { credentialsProvider = it }
    }
}
```

| Method | Description |
|---|---|
| `resolveRegion(): String?` | Returns the region identifier from `region`, or `null` if unset. |
| `resolveCredentialsProvider(): CredentialsProvider?` | Constructs the credentials provider from `credentialSource` and its supporting fields. Returns `null` for `ANONYMOUS`/unset, in which case the caller should skip the `credentialsProvider` assignment. |

## Credential Extensions (`CredentialsProviderExtensions`)

These extensions are for cases that need a `CredentialsProvider` outside of `BuildServiceParameters` context.

### `Provider<AwsCredentials>.asCredentialsProvider`

Converts a `Provider<org.gradle.api.credentials.AwsCredentials>` to a `Provider<CredentialsProvider>`:

```kotlin
val gradleCreds = providers.credentials(AwsCredentials::class.java, "myClient")
val sdkCreds: Provider<CredentialsProvider> = gradleCreds.asCredentialsProvider
```

The resulting `CredentialsProvider` resolves to a `StaticCredentialsProvider` backed by the Gradle credentials.

### `Provider<Credentials>.asGradleCredentials`

Converts a `Provider<aws.smithy.kotlin.runtime.auth.awscredentials.Credentials>` to a
`Provider<org.gradle.api.credentials.AwsCredentials>`:

```kotlin
val sdkCreds: Provider<Credentials> = ...
val gradleCreds: Provider<AwsCredentials> = sdkCreds.asGradleCredentials
```

The returned `AwsCredentials` is immutable — calling any setter throws `UnsupportedOperationException`.

## Credential Chain Guards

`providers.awsCredentialGuard(service)` is the guard of a [credentials-core](../credentials-core/README.md) chain link
that reads through an AWS build service; the store cores' link factories use it. Evaluated during execution, on every
build, it decides from the service's credential mode, without reading a secret or calling AWS, whether the link applies
on this machine:

| Credential mode | Guard |
|---|---|
| unset | fails the build: choose a credential mode explicitly, never a silent default |
| `anonymous()`, `defaultCredentials()` | applies; a failure then fails the build |
| `staticCredentials(…)`, `sessionCredentials(…)` | applies when every reference is set and non-empty (a `Literal` always is); otherwise skipped, naming the missing variables or properties |
| `profileCredentials(name)` | applies when the profile is defined in the config file (`[profile name]`, or `[default]`) or the credentials file (`[name]`), with the SDKs' file locations (the `aws.configFile` / `aws.sharedCredentialsFile` system properties, else `AWS_CONFIG_FILE` / `AWS_SHARED_CREDENTIALS_FILE`, else `~/.aws`); otherwise skipped. A profile file that exists but cannot be read fails the build |

## See Also

- [AWS SDK for Kotlin](https://docs.aws.amazon.com/sdk-for-kotlin/latest/developer-guide/)
- [Gradle credential handling](https://docs.gradle.org/current/userguide/declaring_repositories.html#sec:handling_credentials)
