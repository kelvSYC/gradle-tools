# Azure Managed Identity Base

A Kotlin library providing managed Azure Managed Identity credential and Azure Instance Metadata
Service (IMDS) client integration using the Azure SDK for Java and Retrofit, built on `clients-base`.

## Dependency

```kotlin
dependencies {
    implementation("com.kelvsyc.gradle:azure-managed-identity-base")
}
```

## Build Services

| Class | Client type | Use case |
|---|---|---|
| `ManagedIdentityCredentialBuildService` | `ManagedIdentityCredential` | Obtain OAuth2 tokens for Azure resources |
| `AzureImdsClientBuildService` | `AzureImdsService` (Retrofit) | Query Azure IMDS endpoints |

### `ManagedIdentityCredentialBuildService`

Wraps the Azure Identity SDK's `ManagedIdentityCredential`. Use the extension functions on its
`Params` to select system-assigned or user-assigned identity:

```kotlin
val mi = gradle.sharedServices.registerIfAbsent("mi", ManagedIdentityCredentialBuildService::class) {
    parameters.systemAssigned()  // no-op — system-assigned is the default
    // parameters.userAssigned("00000000-0000-0000-0000-000000000000")
    // parameters.userAssignedByObjectId("...")
    // parameters.userAssignedByResourceId("/subscriptions/.../resourceGroups/.../providers/...")
}
```

### `AzureImdsClientBuildService`

Creates a Retrofit client for the Azure Instance Metadata Service. No parameters are needed;
the IMDS endpoint is fixed at `http://169.254.169.254/metadata/`.

```kotlin
val imds = gradle.sharedServices.registerIfAbsent("imds", AzureImdsClientBuildService::class) {}
```

## Value Sources

### `AccessTokenValueSource`

Retrieves a raw OAuth2 bearer token for the specified Azure scopes.

**Configuration cache and sensitive values:** a value source's result is computed when it is first needed and is
not stored in the configuration cache unless something reads it during configuration. For a sensitive value, wire the
provider into an `@Internal` task property, a worker parameter or a build service parameter, read it only during
execution, and never make it a task `@Input`, which records it in plaintext in Gradle's execution history. See
[Sensitive values](../../docs/sensitive-values.md).

**Repository authentication** (e.g. Azure Artifacts / Azure DevOps package feeds) is the common configuration-time use case, but Gradle resolves `maven { credentials { } }` blocks at configuration time — any token obtained here will be stored in the cache regardless of how it was fetched. There is no deferred-credential mechanism. The pre-generation pattern avoids this ValueSource entirely:

1. Obtain the token before Gradle runs, in a CI startup step or pipeline script. On an Azure VM or container with managed identity:
   ```bash
   export AZURE_TOKEN=$(az account get-access-token \
     --resource https://pkgs.dev.azure.com \
     --query accessToken \
     --output tsv)
   ```

2. Reference it via `providers.environmentVariable()` in the credentials block. Gradle stores the env var _name_ in the config cache and re-reads the value on every build — the token itself is never cached:
   ```kotlin
   maven {
       url = uri("https://pkgs.dev.azure.com/<org>/<project>/_packaging/<feed>/maven/v1")
       credentials {
           username = "AzureDevOps"
           password = providers.environmentVariable("AZURE_TOKEN").get()
       }
   }
   ```

Azure AD tokens are typically valid for 1 hour. The threat model of the pre-generation pattern is equivalent to the CI environment variable attack surface — no new exposure.

**Task-execution use cases**: use the `ManagedIdentityCredentialBuildService` client directly inside a `WorkAction.execute()` body instead. The `ValueSource` abstraction adds no value there.

### `AzureComputeMetadataValueSource`

Queries `/instance/compute` and returns a `Map<String, String>` of non-null compute metadata fields
(`subscriptionId`, `resourceGroupName`, `name`, `location`, `vmId`, `vmSize`, `osType`).

```kotlin
val compute: Provider<Map<String, String>> = providers.of(AzureComputeMetadataValueSource::class) {
    parameters {
        service.set(imds)
        apiVersion.set("2021-02-01")  // optional; defaults to 2021-02-01
    }
}
```

### `GetManagedIdentityInfoValueSource`

Queries `/identity/info` and returns a `Map<String, String>` with keys `clientId` and `objectId`.

```kotlin
val identityInfo: Provider<Map<String, String>> = providers.of(GetManagedIdentityInfoValueSource::class) {
    parameters {
        service.set(imds)
        apiVersion.set("2018-02-01")  // optional; defaults to 2018-02-01
    }
}
```

### `AzureAttestedDataValueSource`

Queries `/attested/document` and returns the raw `signature` string (base64-encoded PKCS#7 document).

```kotlin
val signature: Provider<String> = providers.of(AzureAttestedDataValueSource::class) {
    parameters {
        service.set(imds)
        apiVersion.set("2021-02-01")
        nonce.set("optional-nonce")  // optional
    }
}
```

## WorkActions

### `AbstractGetAccessTokenWorkAction`

Retrieves an OAuth2 access token inside a `WorkAction`, keeping the token out of the Gradle
configuration cache. Subclass and implement `doExecute` to use the token:

```kotlin
abstract class CallAzureApiAction : AbstractGetAccessTokenWorkAction() {
    override fun doExecute(token: String) {
        // token is the raw OAuth2 bearer token for the requested scopes
    }
}

workerExecutor.noIsolation().submit(CallAzureApiAction::class) {
    service.set(mi)
    scopes.add("https://management.azure.com/.default")
}
```

Azure AD access tokens are typically valid for 1 hour and **cannot be explicitly revoked** —
`doExecute` provides the correct execution-time scope. The token must not escape `doExecute`:
storing it in a WorkParameters property (even `@get:Internal`), a task input, or a shared file
writes it to `.gradle/configuration-cache/` in plaintext.

## See Also

- [clients-base](../clients-base) — The underlying service client infrastructure
- [azure-blob-storage-base](../azure-blob-storage-base) — Azure Blob Storage variant
- [azure-key-vault-base](../azure-key-vault-base) — Azure Key Vault variant
