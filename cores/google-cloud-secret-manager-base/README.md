# google-cloud-secret-manager-base

A Kotlin library providing managed Google Cloud Secret Manager client integration, built on `clients-base`.

## Dependency

```kotlin
dependencies {
    implementation("com.kelvsyc.gradle:google-cloud-secret-manager-base")
}
```

## Build Service

| Class | Client type |
|---|---|
| `SecretManagerServiceClientBuildService` | `SecretManagerServiceClient` |

Register the build service from a plugin or `build.gradle.kts`:

```kotlin
val sm = gradle.sharedServices.registerIfAbsent("sm", SecretManagerServiceClientBuildService::class) {
    parameters {
        applicationDefault()
        // serviceAccount(providers.provider { layout.projectDirectory.file("service-account.json") })
        // noCredentials()
    }
}
```

The parameter shape is provided by `GcpBuildServiceParams` from
[google-cloud-extensions](../google-cloud-extensions); use the extension functions on
`GcpBuildServiceParams` to configure credentials atomically. Leave `credentialSource` unset to fall
back to the SDK's default application-default-credential resolution.

The GCP project ID is not part of the build service — each value source and action takes its own `projectId`
parameter, so a single client can serve calls against multiple projects.

## Value Source: `SecretManagerValueSource`

**Configuration cache and sensitive values:** a value source's result is computed when it is first needed and is
not stored in the configuration cache unless something reads it during configuration. For a sensitive value, wire the
provider into an `@Internal` task property, a worker parameter or a build service parameter, read it only during
execution, and never make it a task `@Input`, which records it in plaintext in Gradle's execution history. See
[Sensitive values](../../docs/sensitive-values.md).

Retrieves a secret version payload as a UTF-8 string.

```kotlin
val secret: Provider<String> = providers.of(SecretManagerValueSource::class) {
    parameters {
        service.set(sm)
        projectId.set("my-gcp-project")
        secretId.set("my-secret")
        versionId.set("1")   // optional; defaults to "latest"
    }
}
```

Follows the [secret-store read contract](../../docs/secret-stores.md): a secret or version that does not exist
(`NOT_FOUND`) is absent, so the provider has no value and `.orElse(...)` applies. Every other failure (access denied,
a disabled or destroyed version, throttling, network, missing credentials) fails the build with a `GradleException`
naming the secret, as does a payload that is not valid UTF-8.

| Parameter | Type | Description |
|---|---|---|
| `service` | `Property<SecretManagerServiceClientBuildService>` | The shared build service |
| `projectId` | `Property<String>` | GCP project ID |
| `secretId` | `Property<String>` | Secret ID |
| `versionId` | `Property<String>` | Secret version; defaults to `"latest"` |

## Value Source: `ListSecretsValueSource`

Returns the fully-qualified resource names of every secret in a project
(`projects/{project}/secrets/{secret}`). Pagination is handled internally.

```kotlin
val secretNames: Provider<List<String>> = providers.of(ListSecretsValueSource::class) {
    parameters {
        service.set(sm)
        projectId.set("my-gcp-project")
    }
}
```

A project with no secrets gives an empty list; a failed request fails the build naming the project.

## In a Credential Chain

`providers.secretManagerLink(service, projectId, secretId, versionId = "latest")` is a link for a credential chain of
[credentials-core](../credentials-core/README.md). Its value is `SecretManagerValueSource`, so a secret or version that
does not exist is not found and the chain moves on. It is skipped when the service's credentials are not set up on this
machine, as decided by [`gcpCredentialGuard`](../google-cloud-extensions/README.md#credential-chain-guards). From
Groovy, call `SecretManagerLinks.secretManagerLink(providers, service, projectId, secretId)`.

## WorkAction: `AddSecretVersionAction`

Adds a new version to an existing secret. Only string (UTF-8) payloads are supported.

```kotlin
workerExecutor.noIsolation().submit(AddSecretVersionAction::class) {
    service.set(sm)
    projectId.set("my-gcp-project")
    secretId.set("my-secret")
    payload.set("new-secret-value")
}
```

## See Also

- [clients-base](../clients-base) — The underlying service client infrastructure
