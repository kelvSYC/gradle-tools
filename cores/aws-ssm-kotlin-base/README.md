# AWS SSM Kotlin Base

A Kotlin library providing managed AWS Systems Manager (SSM) Parameter Store client integration using the AWS
SDK for Kotlin, built on `clients-base`.

## Dependency

```kotlin
dependencies {
    implementation("com.kelvsyc.gradle:aws-ssm-kotlin-base")
}
```

## Build Service

| Class | Client type |
|---|---|
| `SsmClientBuildService` | `SsmClient` (AWS SDK for Kotlin) |

```kotlin
val ssm = gradle.sharedServices.registerIfAbsent("ssm", SsmClientBuildService::class) {
    parameters {
        region.set("us-east-1")
        from(providers.credentials(AwsCredentials::class.java, "ssm"))
    }
}
```

Both `region` and the credentials extension call are optional. Leave `region` unset to use the AWS SDK for Kotlin
default region provider chain. Omit the credentials call to skip the `credentialsProvider` assignment, in which
case the SDK applies its own default behavior. See [aws-kotlin-extensions](../aws-kotlin-extensions) for the full
set of credential configuration functions.

## Value Sources

**Missing parameters and errors:** the value sources follow the
[secret-store read contract](../../docs/secret-stores.md). A parameter, or a requested version (`name:version`), that
does not exist is absent, so the provider has no value and `.orElse(...)` applies. Every other failure (access denied,
throttling, network, missing credentials) fails the build with a `GradleException` naming the parameter or path.

### `GetParameterValueSource`

Retrieves a single parameter value from SSM Parameter Store:

```kotlin
val parameter: Provider<String> = providers.of(GetParameterValueSource::class) {
    parameters {
        service.set(ssm)
        parameterName.set("/my/app/db-host")
        withDecryption.set(true) // required for SecureString parameters
    }
}
```

Absent when the parameter or version does not exist; every other failure fails the build.

### `GetParametersByPathValueSource`

Retrieves all parameters under a hierarchy path using the paginated API, returning a `Map<String, String>` keyed
by parameter name:

```kotlin
val parameters: Provider<Map<String, String>> = providers.of(GetParametersByPathValueSource::class) {
    parameters {
        service.set(ssm)
        path.set("/my/app/")
        recursive.set(true)
        withDecryption.set(true)
    }
}
```

| Parameter | Type | Description |
|---|---|---|
| `service` | `Property<SsmClientBuildService>` | Build service supplying the SSM client |
| `path` | `Property<String>` | Hierarchy path (e.g. `/my/app/`) |
| `recursive` | `Property<Boolean>` | Whether to recurse into sub-paths (defaults to `false`) |
| `withDecryption` | `Property<Boolean>` | Whether to decrypt `SecureString` values (defaults to `false`) |

A path with no parameters gives an empty map; a failed request fails the build naming the path.

## In a Credential Chain

`providers.ssmParameterLink(service, parameterName, withDecryption = true)` is a link for a credential chain of
[credentials-core](../credentials-core/README.md). Its value is `GetParameterValueSource`, so a parameter that does not
exist is not found and the chain moves on. It is skipped when the service's credentials are not set up on this machine,
as decided by [`awsCredentialGuard`](../aws-kotlin-extensions/README.md#credential-chain-guards). From Groovy, call
`SsmLinks.ssmParameterLink(providers, service, parameterName)`.

## Tasks

### `PutParameter`

Creates or updates a parameter in SSM Parameter Store:

```kotlin
tasks.register("updateParameter", PutParameter::class) {
    service.set(ssm)
    parameterName.set("/my/app/feature-flag")
    parameterValue.set("enabled")
    parameterType.set("String") // String, StringList, or SecureString
    overwrite.set(true)
}
```

| Property | Type | Description |
|---|---|---|
| `service` | `Property<SsmClientBuildService>` | Build service supplying the SSM client |
| `parameterName` | `Property<String>` | Name of the parameter to create or update |
| `parameterValue` | `Property<String>` | New parameter value |
| `parameterType` | `Property<String>` | One of `String`, `StringList`, `SecureString`; required when creating |
| `overwrite` | `Property<Boolean>` | Whether to overwrite an existing parameter (defaults to `false`) |

## Why no WorkActions

The AWS Kotlin SDK exposes all service calls as `suspend` functions. A `WorkAction` that wraps a single suspend call reduces to:

```kotlin
override fun execute() {
    runBlocking { singleSuspendCall() }
}
```

This adds ceremony with no benefit: no return values, no isolation beyond what coroutines already provide, and no concurrency advantage (Gradle's task graph handles cross-task concurrency; coroutines handle within-task concurrency). WorkActions were designed for blocking Java SDK calls to avoid tying up Gradle's worker thread pool — that problem doesn't exist with a coroutine-based SDK.

Accordingly, this component exposes `DefaultTask` subclasses instead. Plugin authors needing compound operations should compose via Gradle task dependencies (sequential) or call `service.get().getClient()` directly inside a `runBlocking { coroutineScope { } }` block (parallel).

## See Also

- [clients-base](../clients-base) — The underlying service client infrastructure
- [aws-ssm-java-base](../aws-ssm-java-base) — Java SDK variant
