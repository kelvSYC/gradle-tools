# Azure Extensions

A Gradle library providing config-cache-safe build service infrastructure for Azure SDK clients.

## Dependency

This library is a transitive dependency of the Azure base libraries (`azure-app-configuration-base`,
`azure-blob-storage-base`, `azure-container-apps-base`, `azure-container-registry-base`,
`azure-functions-base`, `azure-key-vault-base`, `azure-service-bus-base`). Direct use is only needed
when defining new Azure client build services.

```kotlin
dependencies {
    implementation("com.kelvsyc.gradle:azure-extensions")
}
```

## `AzureBuildServiceParams`

Config-cache-safe `BuildServiceParameters` interface for Azure SDK client build services. All
fields are serializable (Strings, enums, `CredentialReference`); secrets are `CredentialReference`
`*Ref` properties resolved at execution time, so they never enter the configuration cache. Use the
extension functions below to configure them rather than setting fields directly.

The service-specific endpoint (Storage account URL, Key Vault URL, etc.) is **not** part of this
interface — each service extends `AzureBuildServiceParams` with its own endpoint property because
the endpoint shape differs per service.

| Property | Type | Description |
|---|---|---|
| `credentialSource` | `Property<AzureCredentialSource>` | Which credential to construct. Leave unset to skip credential configuration. |
| `tenantId` | `Property<String>` | Azure AD tenant ID. Used by `CLIENT_SECRET`. |
| `clientId` | `Property<String>` | Azure AD application/client ID. Used by `CLIENT_SECRET` and (optionally) `MANAGED_IDENTITY`. |
| `clientSecretRef` | `Property<CredentialReference>` | Where to find the Azure AD client secret. Used by `CLIENT_SECRET`. |
| `sasTokenRef` | `Property<CredentialReference>` | Where to find the SAS token (no leading `?`). Used by `SAS_TOKEN`. |
| `accountName` | `Property<String>` | Azure Storage account name. Used by `STORAGE_ACCOUNT_KEY`. |
| `accountKeyRef` | `Property<CredentialReference>` | Where to find the Azure Storage account key. Used by `STORAGE_ACCOUNT_KEY`. |

### Extension functions

Configure an `AzureBuildServiceParams` instance atomically using one of these functions:

```kotlin
gradle.sharedServices.registerIfAbsent("blob", BlobServiceClientBuildService::class) {
    parameters {
        endpoint.set("https://myaccount.blob.core.windows.net")
        defaultCredential()                                                      // DefaultAzureCredential
        // managedIdentity()                                                     // System-assigned MI
        // managedIdentity("00000000-0000-0000-0000-000000000000")               // User-assigned MI
        // clientSecret(tenantId, clientId)                                      // Service principal (AZURE_CLIENT_SECRET)
        // sasToken()                                                            // SAS token (AZURE_STORAGE_SAS_TOKEN, Storage)
        // sharedKey("myaccount")                                                // Account key (AZURE_STORAGE_ACCOUNT_KEY, Storage)
        // noCredentials()                                                       // Skip credential configuration
    }
}
```

| Function | Credential result |
|---|---|
| `noCredentials()` | No credential configured |
| `defaultCredential()` | `DefaultAzureCredentialBuilder().build()` |
| `managedIdentity(clientId?)` | `ManagedIdentityCredentialBuilder()` (optionally with `clientId`) |
| `clientSecret(tenant, client, secret)` | `ClientSecretCredentialBuilder()` |
| `sasToken(token)` | `AzureSasCredential(token)` — Storage only |
| `sharedKey(accountName, accountKey)` | `AzureNamedKeyCredential(accountName, accountKey)` — Storage only |

The secret arguments are `CredentialReference`s and default to environment variables: `secret` to
`AZURE_CLIENT_SECRET`, `token` to `AZURE_STORAGE_SAS_TOKEN` and `accountKey` to
`AZURE_STORAGE_ACCOUNT_KEY`. For example, `sharedKey("myaccount", CredentialReference.SystemProperty("azure.accountKey"))`.

## `AbstractAzureClientBuildService<C, P>`

Abstract base class for Azure SDK client build services. Extend this and implement `createClient()`,
pattern-matching on `resolveCredential()` to apply the subset of credential types supported by the
underlying Azure client builder. For services that accept all three credential shapes (Storage):

```kotlin
abstract class BlobServiceClientBuildService : AbstractAzureClientBuildService<BlobServiceClient, BlobServiceClientBuildService.Params>() {
    interface Params : AzureBuildServiceParams {
        val endpoint: Property<String>
    }

    override fun createClient(): BlobServiceClient = BlobServiceClientBuilder().apply {
        endpoint(parameters.endpoint.get())
        when (val credential = resolveCredential()) {
            null -> {}
            is ResolvedAzureCredential.Token -> credential(credential.credential)
            is ResolvedAzureCredential.Sas -> credential(credential.credential)
            is ResolvedAzureCredential.NamedKey -> credential(credential.credential)
        }
    }.buildClient()
}
```

For services that only accept `TokenCredential` (Key Vault), `resolveTokenCredential()` throws
`IllegalArgumentException` if the parameters request a Storage-only variant:

```kotlin
abstract class SecretClientBuildService : AbstractAzureClientBuildService<SecretClient, SecretClientBuildService.Params>() {
    interface Params : AzureBuildServiceParams {
        val vaultUrl: Property<String>
    }

    override fun createClient(): SecretClient = SecretClientBuilder().apply {
        vaultUrl(parameters.vaultUrl.get())
        resolveTokenCredential()?.let(::credential)
    }.buildClient()
}
```

| Method | Description |
|---|---|
| `resolveCredential(): ResolvedAzureCredential?` | Constructs the credential from `credentialSource`. Returns `null` for `NONE` and unset. |
| `resolveTokenCredential(): TokenCredential?` | Like `resolveCredential` but unwraps to the underlying `TokenCredential`. Throws if the parameters request a Storage-only variant. |

## `ResolvedAzureCredential`

A sealed wrapper distinguishing the three concrete credential families Azure client builders
accept:

| Variant | Class |
|---|---|
| `ResolvedAzureCredential.Token` | wraps `com.azure.core.credential.TokenCredential` |
| `ResolvedAzureCredential.Sas` | wraps `com.azure.core.credential.AzureSasCredential` |
| `ResolvedAzureCredential.NamedKey` | wraps `com.azure.core.credential.AzureNamedKeyCredential` |

## Credential Chain Guards

`providers.azureCredentialGuard(service)` is the guard of a [credentials-core](../credentials-core/README.md) chain link
that reads through an Azure build service; the store cores' link factories use it. Evaluated during execution, on every
build, it decides from the service's credential mode, without reading a secret or calling Azure, whether the link
applies on this machine:

| Credential mode | Guard |
|---|---|
| unset | fails the build: choose a credential mode explicitly, never a silent default |
| `noCredentials()`, `defaultCredential()`, `managedIdentity(…)` | applies; a failure then fails the build |
| `clientSecret(…)`, `sasToken(…)`, `sharedKey(…)` | applies when the reference is set and non-empty (a `Literal` always is); otherwise skipped, naming the missing variable or property |

## See Also

- [clients-base](../clients-base) — The underlying service client infrastructure
- [Azure SDK for Java](https://learn.microsoft.com/en-us/java/api/overview/azure/)
