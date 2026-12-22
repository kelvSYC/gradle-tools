# AWS Secrets Manager Java Base

A Kotlin library providing managed AWS Secrets Manager client integration using the AWS SDK for Java, built on
`clients-base`.

## Dependency

```kotlin
dependencies {
    implementation("com.kelvsyc.gradle:aws-secrets-manager-java-base")
}
```

## Build Services

| Class | Client type | Use case |
|---|---|---|
| `SecretsManagerClientBuildService` | `SecretsManagerClient` | Synchronous Secrets Manager operations |
| `SecretsManagerAsyncClientBuildService` | `SecretsManagerAsyncClient` | Asynchronous Secrets Manager operations |
| `SecretCacheBuildService` | `SecretCache` | In-memory cache backed by a `SecretsManagerClientBuildService` |

### Direct clients

```kotlin
val sm = gradle.sharedServices.registerIfAbsent("sm", SecretsManagerClientBuildService::class) {
    parameters {
        regionId.set("us-east-1")
        defaultCredentials()
    }
}

val smAsync = gradle.sharedServices.registerIfAbsent("sm-async", SecretsManagerAsyncClientBuildService::class) {
    parameters {
        regionId.set("us-east-1")
        defaultCredentials()
    }
}
```

Leave `regionId` unset to fall back to `DefaultAwsRegionProviderChain`. Leave `credentialSource` unset to fall back to
`AnonymousCredentialsProvider`.

### Secret cache (wraps a `SecretsManagerClient`)

```kotlin
val smCache = gradle.sharedServices.registerIfAbsent("sm-cache", SecretCacheBuildService::class) {
    parameters.baseService.set(sm)
    parameters.maxCacheSize.set(1000)       // optional
    parameters.cacheItemTtl.set(3_600_000L) // optional, milliseconds
}
```

`baseService` must be set to a registered `SecretsManagerClientBuildService`. The wrapped client is resolved
lazily — the underlying service is not instantiated until the cache itself is first accessed.

| Parameter | Type | Description |
|---|---|---|
| `baseService` | `Property<SecretsManagerClientBuildService>` | The build service supplying the underlying sync client |
| `maxCacheSize` | `Property<Int>` | Maximum number of cached secrets |
| `cacheItemTtl` | `Property<Long>` | Cache TTL in milliseconds |

## Value Sources

**Configuration cache and sensitive values:** a value source's result is computed when it is first needed and is
not stored in the configuration cache unless something reads it during configuration. For a sensitive value, wire the
provider into an `@Internal` task property, a worker parameter or a build service parameter, read it only during
execution, and never make it a task `@Input`, which records it in plaintext in Gradle's execution history. See
[Sensitive values](../../docs/sensitive-values.md).

**Missing secrets and errors:** the value sources follow the [secret-store read contract](../../docs/secret-stores.md).
A secret that does not exist (`ResourceNotFoundException`) is absent, so the provider has no value and `.orElse(...)`
applies. Every other failure (access denied, a secret scheduled for deletion, throttling, network, missing
credentials) fails the build with a `GradleException` naming the secret, as does a secret stored as binary: only
string secrets are supported.

### `SecretsManagerValueSource`

Retrieves a single string secret directly from Secrets Manager:

```kotlin
val secret: Provider<String> = providers.of(SecretsManagerValueSource::class) {
    parameters {
        service.set(sm)
        secretName.set("my/secret/name")
    }
}
```

Absent when the secret does not exist; every other failure fails the build.

### `SecretFromCacheValueSource`

Retrieves a single string secret from the in-memory cache:

```kotlin
val secret: Provider<String> = providers.of(SecretFromCacheValueSource::class) {
    parameters {
        service.set(smCache)
        secretName.set("my/secret/name")
    }
}
```

### `SecretBatchValueSource`

Retrieves multiple secrets in a single paginated batch call, returning a `Map<String, String>` keyed by secret
name:

```kotlin
val secrets: Provider<Map<String, String>> = providers.of(SecretBatchValueSource::class) {
    parameters {
        service.set(sm)
        secretIds.addAll("secret/one", "secret/two")
    }
}
```

A secret that does not exist is left out of the map, and nothing found gives an empty map. Any other per-secret
error, or a binary secret, fails the build naming the secrets concerned.

## In a Credential Chain

`providers.secretsManagerLink(service, secretName)` is a link for a credential chain of
[credentials-core](../credentials-core/README.md). Its value is `SecretsManagerValueSource`, so a secret that does not
exist is not found and the chain moves on. It is skipped when the service's credentials are not set up on this machine,
as decided by [`awsCredentialGuard`](../aws-java-extensions/README.md#credential-chain-guards):

```kotlin
val developer = gradle.sharedServices.registerIfAbsent("smDeveloper", SecretsManagerClientBuildService::class) {
    parameters.profileCredentials("developer")
}
val ci = gradle.sharedServices.registerIfAbsent("smCi", SecretsManagerClientBuildService::class) {
    parameters.staticCredentials()
}

val publishToken = credentialChains.register("publishToken") {
    from(providers.secretsManagerLink(developer, "publish/token"))
    from(providers.secretsManagerLink(ci, "publish/token"))
}
```

From Groovy, call `SecretsManagerLinks.secretsManagerLink(providers, service, secretName)`.

## WorkActions

### `PutSecretValueAction`

Stores a new value in an existing Secrets Manager secret:

```kotlin
workerExecutor.noIsolation().submit(PutSecretValueAction::class) {
    service.set(sm)
    secretId.set("my/secret/name")
    secretString.set("{\"username\":\"admin\",\"password\":\"newPassword\"}")
}
```

| Parameter | Type | Description |
|---|---|---|
| `service` | `Property<SecretsManagerClientBuildService>` | Build service supplying the Secrets Manager client |
| `secretId` | `Property<String>` | Name or ARN of the secret to update |
| `secretString` | `Property<String>` | New secret value (string) |

Only string secrets are supported. The secret must already exist — use `CreateSecret` via the AWS CLI or console
to create new secrets.

## See Also

- [clients-base](../clients-base) — The underlying service client infrastructure
- [aws-secrets-manager-kotlin-base](../aws-secrets-manager-kotlin-base) — Kotlin SDK variant
