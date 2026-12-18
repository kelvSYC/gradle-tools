# AWS SSM Java Base

A Kotlin library providing managed AWS Systems Manager (SSM) Parameter Store client integration using the AWS
SDK for Java, built on `clients-base`.

## Dependency

```kotlin
dependencies {
    implementation("com.kelvsyc.gradle:aws-ssm-java-base")
}
```

## Build Service

| Class | Client type |
|---|---|
| `SsmClientBuildService` | `SsmClient` (AWS SDK for Java) |

```kotlin
val ssm = gradle.sharedServices.registerIfAbsent("ssm", SsmClientBuildService::class) {
    parameters {
        regionId.set("us-east-1")
        defaultCredentials()
    }
}
```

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
as decided by [`awsCredentialGuard`](../aws-java-extensions/README.md#credential-chain-guards). From Groovy, call
`SsmLinks.ssmParameterLink(providers, service, parameterName)`.

## WorkActions

### `PutParameterAction`

Creates or updates a parameter in SSM Parameter Store:

```kotlin
workerExecutor.noIsolation().submit(PutParameterAction::class) {
    service.set(ssm)
    parameterName.set("/my/app/feature-flag")
    parameterValue.set("enabled")
    parameterType.set("String") // String, StringList, or SecureString
    overwrite.set(true)
}
```

| Parameter | Type | Description |
|---|---|---|
| `service` | `Property<SsmClientBuildService>` | Build service supplying the SSM client |
| `parameterName` | `Property<String>` | Name of the parameter to create or update |
| `parameterValue` | `Property<String>` | New parameter value |
| `parameterType` | `Property<String>` | One of `String`, `StringList`, `SecureString`; required when creating |
| `overwrite` | `Property<Boolean>` | Whether to overwrite an existing parameter (defaults to `false`) |

## See Also

- [clients-base](../clients-base) — The underlying service client infrastructure
- [aws-ssm-kotlin-base](../aws-ssm-kotlin-base) — Kotlin SDK variant
