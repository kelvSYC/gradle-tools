# AWS Java Extensions

A Gradle library providing config-cache-safe build service infrastructure and Gradle credential adapters for the AWS
SDK for Java.

## Dependency

This library is a transitive dependency of the AWS Java Base plugins (`aws-s3-java-base`, `aws-codeartifact-java-base`,
etc.). Direct use is only needed when building plugins that define new AWS Java client build services or client info
types.

```kotlin
dependencies {
    implementation("com.kelvsyc.gradle:aws-java-extensions")
}
```

## `AwsBuildServiceParams`

Config-cache-safe `BuildServiceParameters` interface for AWS Java SDK client build services. All fields are
serializable values; credential fields hold a `CredentialReference` (from `clients-base`), so only the lookup metadata,
not the secret, is stored in the configuration cache. Use the extension functions below to configure them rather than
setting fields directly.

| Property | Type | Description |
|---|---|---|
| `regionId` | `Property<String>` | AWS region identifier (e.g. `"us-east-1"`). Leave unset to delegate to `DefaultAwsRegionProviderChain`. |
| `credentialSource` | `Property<AwsCredentialSource>` | Which credentials provider to construct. Leave unset for `AnonymousCredentialsProvider`. |
| `accessKeyIdRef` | `Property<CredentialReference>` | Reference to the access key ID, resolved at execution time. Used when `credentialSource` is `STATIC`. |
| `secretAccessKeyRef` | `Property<CredentialReference>` | Reference to the secret access key, resolved at execution time. Used when `credentialSource` is `STATIC`. |
| `sessionTokenRef` | `Property<CredentialReference>` | Reference to the session token for temporary credentials. Optional; used when `credentialSource` is `STATIC`. |
| `credentialsProfile` | `Property<String>` | Named credentials profile. Used when `credentialSource` is `PROFILE`. |

### Extension functions

Configure an `AwsBuildServiceParams` instance atomically using one of these functions:

```kotlin
gradle.sharedServices.registerIfAbsent("s3", S3ClientBuildService::class) {
    parameters {
        regionId.set("us-east-1")
        defaultCredentials()               // DefaultCredentialsProvider
        // anonymous()                     // AnonymousCredentialsProvider (default)
        // staticCredentials()              // AwsBasicCredentials from AWS_ACCESS_KEY_ID / AWS_SECRET_ACCESS_KEY
        // staticCredentials(CredentialReference.SystemProperty("aws.akid"), CredentialReference.SystemProperty("aws.secret"))
        // sessionCredentials()             // AwsSessionCredentials, also reading AWS_SESSION_TOKEN
        // profileCredentials("my-profile")        // ProfileCredentialsProvider
    }
}
```

| Function | Credential result |
|---|---|
| `anonymous()` | `AnonymousCredentialsProvider` |
| `defaultCredentials()` | `DefaultCredentialsProvider` (env vars, `~/.aws/credentials`, EC2/ECS metadata, …) |
| `staticCredentials(accessKey, secretKey)` | `StaticCredentialsProvider` with `AwsBasicCredentials`. Both arguments are `CredentialReference`s, defaulting to the `AWS_ACCESS_KEY_ID` and `AWS_SECRET_ACCESS_KEY` environment variables. |
| `sessionCredentials(accessKey, secretKey, token)` | `StaticCredentialsProvider` with `AwsSessionCredentials`. `CredentialReference` arguments, defaulting to `AWS_ACCESS_KEY_ID`, `AWS_SECRET_ACCESS_KEY` and `AWS_SESSION_TOKEN`. |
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

## `AbstractAwsJavaClientBuildService<C, P>`

Abstract base class for AWS Java SDK client build services. Extend this and implement `createClient()`, using
`configureBuilder()` to apply region and credentials from `AwsBuildServiceParams` to any standard AWS client builder:

```kotlin
abstract class SnsClientBuildService : AbstractAwsJavaClientBuildService<SnsClient, AwsBuildServiceParams>() {
    override fun createClient(): SnsClient = configureBuilder(SnsClient.builder()).build()
}
```

| Method | Description |
|---|---|
| `resolveRegion(): Region?` | Returns the `Region` from `regionId`, or `null` if unset. |
| `resolveCredentialsProvider(): AwsCredentialsProvider` | Constructs the credentials provider from `credentialSource` and its supporting fields. |
| `configureBuilder(builder: B): B` | Calls `resolveRegion()` and `resolveCredentialsProvider()` on any `AwsClientBuilder`, then returns it. |

## Credential Adapters

These classes adapt Gradle credential providers to `AwsCredentialsProvider` for use anywhere an
`AwsCredentialsProvider` is needed directly (outside of build service parameters).

Both are **deprecated**: Gradle credentials are a configuration-phase construct for repository authentication. Prefer a
build service configured with `staticCredentials()`/`sessionCredentials()` and `CredentialReference` arguments.

### `GradleCredentialsProviders`

Adapts a `Provider<PasswordCredentials>` to an `AwsCredentialsProvider`. Maps `username` → `accessKeyId` and
`password` → `secretAccessKey`, producing `AwsBasicCredentials`.

```kotlin
class GradleCredentialsProviders(credentials: Provider<PasswordCredentials>) : AwsCredentialsProvider
```

### `GradleSessionCredentialsProvider`

Adapts a `Provider<org.gradle.api.credentials.AwsCredentials>` to an `AwsCredentialsProvider`. Maps `accessKey`,
`secretKey`, and `sessionToken`, producing `AwsSessionCredentials`.

```kotlin
class GradleSessionCredentialsProvider(credentials: Provider<AwsCredentials>) : AwsCredentialsProvider
```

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

- [AWS SDK for Java v2](https://docs.aws.amazon.com/sdk-for-java/latest/developer-guide/)
- [Gradle credential handling](https://docs.gradle.org/current/userguide/declaring_repositories.html#sec:handling_credentials)
