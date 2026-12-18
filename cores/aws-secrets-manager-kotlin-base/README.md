# AWS Secrets Manager Kotlin Base

A Kotlin library providing managed AWS Secrets Manager client integration using the AWS SDK for Kotlin, built
on `clients-base`.

## Dependency

```kotlin
dependencies {
    implementation("com.kelvsyc.gradle:aws-secrets-manager-kotlin-base")
}
```

## Build Service

| Class | Client type |
|---|---|
| `SecretsManagerClientBuildService` | `SecretsManagerClient` (AWS SDK for Kotlin) |

```kotlin
val sm = gradle.sharedServices.registerIfAbsent("sm", SecretsManagerClientBuildService::class) {
    parameters {
        region.set("us-east-1")
        defaultCredentials()
    }
}
```

Both `region` and the credentials extension call are optional. Leave `region` unset to use the AWS SDK for Kotlin
default region provider chain. Omit the credentials call to skip the `credentialsProvider` assignment, in which
case the SDK applies its own default behavior. See [aws-kotlin-extensions](../aws-kotlin-extensions) for the full
set of credential configuration functions.

## Value Sources

**Configuration cache and sensitive values:** a value source's result is computed when it is first needed and is
not stored in the configuration cache unless something reads it during configuration. For a sensitive value, wire the
provider into an `@Internal` task property, a worker parameter or a build service parameter, read it only during
execution, and never make it a task `@Input`, which records it in plaintext in Gradle's execution history. See
[Sensitive values](../../docs/sensitive-values.md).

**Missing secrets and errors:** the value sources follow the [secret-store read contract](../../docs/secret-stores.md).
A secret that does not exist (`ResourceNotFoundException`) is absent, so the provider has no value and `.orElse(...)`
applies. Every other failure (access denied, a secret scheduled for deletion, throttling, network, missing
credentials) fails the build with a `GradleException` naming the secret, as does a secret stored as binary.

### `SecretsManagerValueSource`

Retrieves a single string secret from Secrets Manager:

```kotlin
val secret: Provider<String> = providers.of(SecretsManagerValueSource::class) {
    parameters {
        service.set(sm)
        secretName.set("my/secret/name")
    }
}
```

Only string secrets are supported. The `secretString` field of the response is returned directly; absent when the
secret does not exist.

### `SecretBatchValueSource`

Retrieves multiple secrets using the paginated batch API, returning a `Map<String, String>` keyed by secret name:

```kotlin
val secrets: Provider<Map<String, String>> = providers.of(SecretBatchValueSource::class) {
    parameters {
        service.set(sm)
        secretIds.addAll("secret/one", "secret/two")
    }
}
```

Only string secrets are supported. A secret that does not exist is left out of the map, and nothing found gives an
empty map. Any other per-secret error, or a binary secret, fails the build naming the secrets concerned.

## In a Credential Chain

`providers.secretsManagerLink(service, secretName)` is a link for a credential chain of
[credentials-core](../credentials-core/README.md). Its value is `SecretsManagerValueSource`, so a secret that does not
exist is not found and the chain moves on. It is skipped when the service's credentials are not set up on this machine,
as decided by [`awsCredentialGuard`](../aws-kotlin-extensions/README.md#credential-chain-guards):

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

## Tasks

### `PutSecretValue`

Stores a new value in an existing Secrets Manager secret:

```kotlin
tasks.register("updateSecret", PutSecretValue::class) {
    service.set(sm)
    secretId.set("my/secret/name")
    secretString.set(providers.environmentVariable("NEW_SECRET_VALUE"))
}
```

| Property | Type | Description |
|---|---|---|
| `service` | `Property<SecretsManagerClientBuildService>` | Build service supplying the Secrets Manager client |
| `secretId` | `Property<String>` | Name or ARN of the secret to update |
| `secretString` | `Property<String>` | New secret value (string). `@Internal`, not a task input |

`secretString` is not a task input, so the value stays out of Gradle's execution history and build cache keys. Wire
it lazily, as above, so that it stays out of the configuration cache too (see
[Sensitive values](../../docs/sensitive-values.md)).

Only string secrets are supported. The secret must already exist — use `CreateSecret` via the AWS CLI or console
to create new secrets.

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
- [aws-secrets-manager-java-base](../aws-secrets-manager-java-base) — Java SDK variant with async client and secret cache support
