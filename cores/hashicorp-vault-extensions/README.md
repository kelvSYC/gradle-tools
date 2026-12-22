# HashiCorp Vault Extensions

Kotlin extension library for HashiCorp Vault integrations in Gradle build services. Provides type-safe configuration, automatic token renewal, and secure credential lease management.

## Dependency

```kotlin
dependencies {
    implementation("com.kelvsyc.gradle:hashicorp-vault-extensions")
}
```

## Design Note

**Configuration-time credential access is not supported.** All credential retrieval must occur at task execution time (inside `@TaskAction` or `WorkAction.execute()`). This is an intentional security design: credentials are fetched only when absolutely needed, and sensitive values never enter the Gradle configuration cache.

## Authentication Methods

| Method | Extension Function | Required Fields |
|--------|-------------------|-----------------|
| Pre-issued Token | `tokenAuth()` | Token reference (env var: `VAULT_TOKEN`) |
| AppRole | `appRoleAuth(roleId)` | Role ID, secret ID reference (env var: `VAULT_SECRET_ID`) |
| Kubernetes | `kubernetesAuth(role)` | Role name, JWT path (default: `/var/run/secrets/kubernetes.io/serviceaccount/token`) |
| AWS IAM | `awsIamAuth()` | **(not supported)** — log in outside Gradle and use `tokenAuth()`; see [AWS IAM](#aws-iam) |
| Google Cloud | `gcpAuth()` or `gcpAuth(role)` | GCP JWT reference; Vault GCP auth role (default: `gcp`) |
| Azure Managed Identity | `azureMsiAuth()` | **(not supported)** |

Azure Managed Identity authentication (`AZURE_MSI`) is defined for future compatibility but is not supported by vault-java-driver. Attempting to use it will throw an `UnsupportedOperationException` at build execution time.

For AppRole, Kubernetes and Google Cloud, the build service logs in when it creates its client and uses the token Vault issues for every later request, renewing it while the build runs.

### AWS IAM

Vault's AWS IAM login needs a signed AWS STS `GetCallerIdentity` request, which vault-java-driver cannot produce, so `awsIamAuth()` fails with an `UnsupportedOperationException` when the client is created. Log in with the Vault CLI before the build instead, and pass the token in:

```bash
export VAULT_TOKEN="$(vault login -method=aws -token-only role=my-role)"
./gradlew publish
```

```kotlin
parameters {
    endpoint.set("https://vault.example.com:8200")
    tokenAuth()  // VAULT_TOKEN
}
```

The Vault CLI signs the request with the AWS default credential chain (environment variables, shared profile, instance or container role), the same sources the AWS cores' `DEFAULT_CHAIN` credential source uses, so it works wherever those cores can authenticate. The build service renews the token while the build runs if it is renewable; its lifetime is the Vault role's `token_ttl`.

Logging in from inside the build is possible but untested: a `ValueSource` would sign the STS request with the AWS SDK (`AwsV4HttpSigner`), call `loginByAwsIam` on a token-less `Vault` client, and return the client token, wired in with `credentialSource.set(VaultCredentialSource.TOKEN)` and `tokenRef.set(provider.asCredentialReference())`.

## Credential Chain Guards

`providers.vaultCredentialGuard(service)` is the guard of a [credentials-core](../credentials-core/README.md) chain link
that reads through a Vault build service; `hashicorp-vault-base`'s link factory uses it. Evaluated during execution, on
every build, it decides from the service's authentication method, without reading a secret or calling Vault, whether
the link applies on this machine:

| Authentication method | Guard |
|---|---|
| unset | fails the build: choose a method explicitly, never a silent default |
| `tokenAuth(…)`, `appRoleAuth(…)`, `gcpAuth(…)` | applies when the token, secret ID or JWT reference is set and non-empty (a `Literal` always is); otherwise skipped, naming the missing variable or property |
| `kubernetesAuth(…)` | applies when the service account token file exists; otherwise skipped. A file that cannot be read fails the build |
| `azureMsiAuth()`, `awsIamAuth()` | applies, and then always fails the build: neither is supported in the build (log in outside Gradle and use `tokenAuth(…)`) |

## Build Service Registration

### Token Authentication

```kotlin
gradle.sharedServices.registerIfAbsent("vaultToken", MyVaultBuildService::class) {
    parameters {
        endpoint.set("https://vault.example.com:8200")
        tokenAuth()  // Uses VAULT_TOKEN env var
    }
}
```

### AppRole Authentication

```kotlin
gradle.sharedServices.registerIfAbsent("vaultAppRole", MyVaultBuildService::class) {
    parameters {
        endpoint.set("https://vault.example.com:8200")
        appRoleAuth(
            roleId = "my-role",
            secretId = CredentialReference.EnvironmentVariable("MY_SECRET_ID")
        )
    }
}
```

## Primary Usage Pattern

Define your own `WorkAction` with a `VaultClientBuildService` injected as a parameter:

```kotlin
abstract class FetchDatabaseCredentialsAction : WorkAction<FetchDatabaseCredentialsAction.Params> {
    interface Params : WorkParameters {
        val vault: Property<MyVaultBuildService>
        val role: Property<String>
        val outputFile: RegularFileProperty
    }

    override fun execute() {
        val vaultService = parameters.vault.get()
        val credential = vaultService.issueDatabaseCredential(parameters.role.get())
        
        // Use credential: pass to next tool, write to file, etc.
        parameters.outputFile.get().asFile.writeText(
            "USERNAME=${credential.username}\nPASSWORD=${credential.password}"
        )
        // Credential is NOT automatically revoked here — see withDatabaseCredential below.
    }
}
```

Submit this action from a task that injects `WorkerExecutor`:

```kotlin
abstract class FetchDbCreds @Inject constructor(
    private val workerExecutor: WorkerExecutor,
) : DefaultTask() {
    @get:Internal
    abstract val vault: Property<MyVaultBuildService>

    @get:Input
    abstract val role: Property<String>

    @get:OutputFile
    abstract val outputFile: RegularFileProperty

    @TaskAction
    fun fetch() {
        workerExecutor.noIsolation().submit(FetchDatabaseCredentialsAction::class) {
            vault.set(this@FetchDbCreds.vault)
            role.set(this@FetchDbCreds.role)
            outputFile.set(this@FetchDbCreds.outputFile)
        }
    }
}

val vaultService = gradle.sharedServices.registerIfAbsent("vault", MyVaultBuildService::class) {
    parameters {
        endpoint.set("https://vault.example.com:8200")
        tokenAuth()
    }
}

tasks.register<FetchDbCreds>("fetchDbCreds") {
    vault.set(vaultService)
    usesService(vaultService)
    role.set("my-db-role")
    outputFile.set(layout.buildDirectory.file("secrets/db.env"))
}
```

## Reading KV Secrets

`getKvSecretMap(path)` returns every key-value pair at a KV path and `getKvSecret(path, key)` one value. Both follow
the [secret-store read contract](../../docs/secret-stores.md): `null` when the path does not exist (HTTP 404, which
Vault also answers for a KV v2 soft-deleted or destroyed version) or, for `getKvSecret`, when the key is not present;
a `GradleException` naming the path for every other answer (for example 403 when the token may not read the path) and
when Vault cannot be reached. `hashicorp-vault-base` wraps `getKvSecret` as a lazy provider, `KvSecretValueSource`.

## Scoped Credential Access

For simpler cases, use the `with*Credential` helpers for ergonomic credential issuance with immediate revocation:

```kotlin
abstract class MyVaultBuildService : AbstractVaultClientBuildService<MyVaultBuildService.Params>() {
    interface Params : VaultBuildServiceParams {
        // Add any custom fields here
    }
}

// Inside a task @TaskAction or WorkAction.execute():
val vaultService = // ... obtain the build service instance
vaultService.withDatabaseCredential("my-db-role") { credential ->
    // Use credential here
    println("Database user: ${credential.username}")
    // Lease is revoked in a try/finally immediately after this block
}
```

Equivalent with AWS credentials:

```kotlin
vaultService.withAwsCredential("my-aws-role") { credential ->
    val s3Client = AmazonS3ClientBuilder.standard()
        .withCredentials(AWSStaticCredentialsProvider(
            BasicAWSCredentials(credential.accessKeyId, credential.secretAccessKey)
        ))
        .build()
    // Use s3Client
    // Credential is revoked immediately after this block
}
```

## Lease Lifecycle

Dynamic credentials are revoked through a two-layer strategy:

### Layer 1: Immediate Revocation (Tight Window)

Methods like `withDatabaseCredential()` and `withAwsCredential()` revoke the lease in a `try/finally` block:

```kotlin
fun <T> withDatabaseCredential(role: String, block: (DatabaseCredential) -> T): T {
    val credential = issueDatabaseCredential(role)
    return try {
        block(credential)
    } finally {
        revokeLease(credential.leaseId)  // Revoked immediately
    }
}
```

If you call `issueDatabaseCredential()` directly (without the `with*` wrapper), the credential is issued but not immediately revoked — revocation defers to Layer 2.

### Layer 2: Safety-Net Revocation (Build Service Cleanup)

When the build service closes (at the end of the build or when garbage collected), the `close()` method revokes any leases still in the internal registry:

```kotlin
override fun close() {
    for (leaseId in leaseRegistry) {
        runCatching { getClient().leases().revoke(leaseId) }
            .onFailure { logger.warn("Failed to revoke Vault lease $leaseId during cleanup", it) }
    }
    super.close()
}
```

Revocation failures are logged as warnings and do not fail the build. This ensures that even if a task forgets to revoke a credential, Vault leases do not accumulate indefinitely.

## TLS Configuration

### Verify Using Default Trust Store

By default, the JVM's default certificate trust store is used:

```kotlin
parameters {
    endpoint.set("https://vault.example.com:8200")
    tokenAuth()
    // Default: uses JVM trust store
}
```

### Verify Using Custom CA Certificate

```kotlin
parameters {
    endpoint.set("https://vault.example.com:8200")
    tokenAuth()
    caCertFile.set(file("config/vault-ca.pem"))
}
```

### Disable Verification (Development Only)

```kotlin
parameters {
    endpoint.set("https://vault.example.com:8200")
    tokenAuth()
    skipVerify.set(true)
    // WARNING: Disables certificate verification; vulnerable to MITM attacks
    // Only use in controlled development environments with self-signed certs
}
```

## Vault Enterprise: Namespace Configuration

Vault Enterprise supports multi-tenancy via namespaces. Set the namespace if your Vault instance uses them:

```kotlin
parameters {
    endpoint.set("https://vault.example.com:8200")
    namespace.set("my-team")  // Vault Enterprise only
    tokenAuth()
}
```

For open-source Vault, omit this field — it defaults to the root namespace.
