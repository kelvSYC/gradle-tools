# Azure Key Vault Base

A Kotlin library providing managed Azure Key Vault client integration using the Azure SDK for Java, built on
`clients-base`.

## Dependency

```kotlin
dependencies {
    implementation("com.kelvsyc.gradle:azure-key-vault-base")
}
```

## Build Services

| Class | Client type | Use case |
|---|---|---|
| `SecretClientBuildService` | `SecretClient` | Synchronous Key Vault secret operations |
| `SecretAsyncClientBuildService` | `SecretAsyncClient` | Asynchronous Key Vault secret operations |

Register a build service from a plugin or `build.gradle.kts`:

```kotlin
val kv = gradle.sharedServices.registerIfAbsent("kv", SecretClientBuildService::class) {
    parameters {
        vaultUrl.set("https://my-vault.vault.azure.net")
        defaultCredential()
        // managedIdentity()
        // clientSecret(tenantId, clientId, clientSecret)
    }
}
```

The parameter shape extends `AzureBuildServiceParams` from
[azure-extensions](../azure-extensions); use the extension functions on `AzureBuildServiceParams`
to configure credentials atomically. Key Vault only accepts `TokenCredential`-shaped credentials —
attempting to configure with `sasToken()` or `sharedKey()` throws `IllegalArgumentException` at
client construction time.

| Parameter | Type | Description |
|---|---|---|
| `vaultUrl` | `Property<String>` | Vault URL, e.g. `https://{vaultName}.vault.azure.net` |
| `credentialSource` | `Property<AzureCredentialSource>` | Which credential to construct. Set via the extension functions. Leave unset to skip credential configuration. |

## Value Source: `KeyVaultSecretValueSource`

**Configuration cache and sensitive values:** a value source's result is computed when it is first needed and is
not stored in the configuration cache unless something reads it during configuration. For a sensitive value, wire the
provider into an `@Internal` task property, a worker parameter or a build service parameter, read it only during
execution, and never make it a task `@Input`, which records it in plaintext in Gradle's execution history. See
[Sensitive values](../../docs/sensitive-values.md).

```kotlin
val secret: Provider<String> = providers.of(KeyVaultSecretValueSource::class) {
    parameters {
        service.set(kv)
        secretName.set("my-secret")
        version.set("abc123")   // optional; defaults to latest
    }
}
```

Follows the [secret-store read contract](../../docs/secret-stores.md): a secret, or a requested version, that does not
exist (`ResourceNotFoundException`) is absent, so the provider has no value and `.orElse(...)` applies. Key Vault
answers a soft-deleted secret the same way, so it is absent too. Every other failure (access denied, a disabled
secret, throttling, authentication) fails the build with a `GradleException` naming the secret.

## In a Credential Chain

`providers.keyVaultSecretLink(service, secretName, version = null)` is a link for a credential chain of
[credentials-core](../credentials-core/README.md). Its value is `KeyVaultSecretValueSource`, so a secret that does not
exist is not found and the chain moves on. It is skipped when the service's credentials are not set up on this machine,
as decided by [`azureCredentialGuard`](../azure-extensions/README.md#credential-chain-guards). From Groovy, call
`KeyVaultLinks.keyVaultSecretLink(providers, service, secretName)`.

## WorkAction: `SetSecretAction`

Stores a secret in Azure Key Vault. If the secret already exists, a new version is created.

```kotlin
workerExecutor.noIsolation().submit(SetSecretAction::class) {
    service.set(kv)
    secretName.set("my-secret")
    secretValue.set("new-value")
}
```

## See Also

- [clients-base](../clients-base) — The underlying service client infrastructure
- [azure-blob-storage-base](../azure-blob-storage-base) — Azure Blob Storage variant
