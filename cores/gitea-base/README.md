# Gitea Base

A Kotlin library providing managed Gitea/Forgejo REST API client integration using Retrofit, built on
`clients-base`.

## Dependency

```kotlin
dependencies {
    implementation("com.kelvsyc.gradle:gitea-base")
}
```

## Build Services

| Class | Client type | Auth |
|---|---|---|
| `GiteaBearerClientBuildService` | `GiteaService` (Retrofit interface) | Bearer token |
| `GiteaBasicClientBuildService` | `GiteaService` (Retrofit interface) | Basic auth |

### Bearer Token

```kotlin
val gitea = gradle.sharedServices.registerIfAbsent("gitea", GiteaBearerClientBuildService::class) {
    parameters.baseUrl.set("https://git.example.com/")
    parameters.tokenRef.set(CredentialReference.EnvironmentVariable("GITEA_TOKEN"))
}
```

Convenience extension:

```kotlin
val gitea = gradle.sharedServices.registerIfAbsent("gitea", GiteaBearerClientBuildService::class) {
    parameters.baseUrl.set("https://git.example.com/")
    parameters.bearerToken()  // reads the GITEA_TOKEN env var at execution time
}
```

| Parameter | Type | Description |
|---|---|---|
| `baseUrl` | `Property<String>` | Base URL of the Gitea or Forgejo instance (e.g., `https://git.example.com/`) |
| `tokenRef` | `Property<CredentialReference>` | Where to find the API access token |

### Basic Auth

```kotlin
val gitea = gradle.sharedServices.registerIfAbsent("gitea", GiteaBasicClientBuildService::class) {
    parameters.baseUrl.set("https://git.example.com/")
    parameters.username.set("myuser")
    parameters.passwordRef.set(CredentialReference.EnvironmentVariable("GITEA_PASSWORD"))
}
```

Convenience extension:

```kotlin
val gitea = gradle.sharedServices.registerIfAbsent("gitea", GiteaBasicClientBuildService::class) {
    parameters.baseUrl.set("https://git.example.com/")
    parameters.basicAuth("myuser")  // password from the GITEA_PASSWORD env var at execution time
}
```

| Parameter | Type | Description |
|---|---|---|
| `baseUrl` | `Property<String>` | Base URL of the Gitea or Forgejo instance (e.g., `https://git.example.com/`) |
| `username` | `Property<String>` | Gitea/Forgejo username |
| `passwordRef` | `Property<CredentialReference>` | Where to find the password or personal access token |

Credentials are `CredentialReference`s (from `clients-base`): only the environment variable or system property
name enters the configuration cache, and the value is resolved when the client is created.

## Value Sources

- `GetRepositoryValueSource` — fetches repository metadata
- `GetPullRequestValueSource` — fetches a single pull request by index
- `GetPullRequestsValueSource` — fetches all pull requests (auto-paginates)
- `GetCommitStatusesValueSource` — fetches all commit statuses for a SHA (auto-paginates)

### Custom Paginated Value Sources

For implementing custom paginated queries, extend one of the abstract bases:

- `AbstractPaginatedValueSource<T>` — for single-result or early-termination queries
- `AbstractCollectedPaginatedValueSource<T>` — for collecting all paginated results

Both support early-termination via a predicate, avoiding unnecessary API calls.

## WorkActions

- `PostCommitStatusAction` — posts a build status to a commit
- `CreatePullRequestCommentAction` — creates a comment on a pull request
- `GetGiteaRepoArchiveAction` — downloads a repository archive (used by `GetGiteaRepoArchive`)
- `DownloadGiteaReleaseArtifactAction` — downloads a release asset (used by `DownloadGiteaReleaseArtifact`)

## Tasks

- `GetGiteaRepoArchive` — downloads a repository archive (format inferred from output file extension: `.tar.gz`, `.zip`, etc.)
- `DownloadGiteaReleaseArtifact` — downloads release assets by name

## Supported Platforms

- **Gitea** 1.0+
- **Forgejo** (compatible API subset)

## See Also

- [clients-base](../clients-base) — The underlying service client infrastructure
