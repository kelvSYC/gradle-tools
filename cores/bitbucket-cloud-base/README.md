# Bitbucket Cloud Base

A Kotlin library providing managed Bitbucket Cloud REST API client integration using Retrofit, built on
`clients-base`.

## Dependency

```kotlin
dependencies {
    implementation("com.kelvsyc.gradle:bitbucket-cloud-base")
}
```

## Build Service

| Class | Client type |
|---|---|
| `BitbucketCloudClientBuildService` | `BitbucketCloudService` (Retrofit interface) |

```kotlin
val bb = gradle.sharedServices.registerIfAbsent("bb", BitbucketCloudClientBuildService::class) {
    parameters.basicAuth("user") // app password from the BITBUCKET_APP_PASSWORD environment variable
    // or: parameters.basicAuth("user", CredentialReference.SystemProperty("bitbucket.appPassword"))
    // baseUrl defaults to https://api.bitbucket.org/2.0/
}
```

| Parameter | Type | Description |
|---|---|---|
| `baseUrl` | `Property<String>` | Base URL for the REST API; defaults to `https://api.bitbucket.org/2.0/` |
| `username` | `Property<String>` | Bitbucket Cloud username |
| `passwordRef` | `Property<CredentialReference>` | Where to find the Bitbucket Cloud app password, resolved at execution time |

`basicAuth(username, password)` sets `username` and `passwordRef`; `password` defaults to
`CredentialReference.EnvironmentVariable("BITBUCKET_APP_PASSWORD")`.

## Value Sources

- `GetPullRequestValueSource` — fetches a single pull request
- `GetRepositoryValueSource` — fetches repository metadata
- `GetCommitStatusesValueSource` — fetches all build statuses for a commit (auto-paginates)

## WorkActions

- `CreatePullRequestCommentAction` — creates a Markdown comment on a pull request
- `PutCommitStatusAction` — creates or updates a build status on a commit

## See Also

- [clients-base](../clients-base) — The underlying service client infrastructure
- [bitbucket-data-center-base](../bitbucket-data-center-base) — Bitbucket Data Center / Server variant
