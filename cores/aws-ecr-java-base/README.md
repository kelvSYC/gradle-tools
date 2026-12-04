# AWS ECR Java Base

A Kotlin library providing managed AWS Elastic Container Registry (ECR) client integration using the AWS SDK for
Java, built on `clients-base`.

## Dependency

```kotlin
dependencies {
    implementation("com.kelvsyc.gradle:aws-ecr-java-base")
}
```

## Build Service

| Class | Client type |
|---|---|
| `EcrClientBuildService` | `EcrClient` (AWS SDK for Java) |

Register the build service from a plugin or `build.gradle.kts`:

```kotlin
val ecr = gradle.sharedServices.registerIfAbsent("ecr", EcrClientBuildService::class) {
    parameters {
        regionId.set("us-east-1")
        defaultCredentials()
    }
}
```

Both `regionId` and the credentials extension call are optional. Leave `regionId` unset to fall back to the SDK's
`DefaultAwsRegionProviderChain`, and omit the credentials call to fall back to anonymous credentials. See
[aws-java-extensions](../aws-java-extensions) for the full set of credential configuration functions.

## Value Sources

### `GetAuthorizationTokenValueSource`

Returns the base64-encoded `user:password` ECR authorization token for the caller's default registry.

**Configuration cache and sensitive values:** a value source's result is computed when it is first needed and is
not stored in the configuration cache unless something reads it during configuration. For a sensitive value, wire the
provider into an `@Internal` task property, a worker parameter or a build service parameter, read it only during
execution, and never make it a task `@Input`, which records it in plaintext in Gradle's execution history. See
[Sensitive values](../../docs/sensitive-values.md).

**Repository authentication** is the common use case, but Gradle resolves `maven { credentials { } }` blocks at configuration time — any token obtained here will be stored in the cache regardless of how it was fetched. There is no deferred-credential mechanism. The pre-generation pattern avoids this ValueSource entirely:

1. Obtain the token before Gradle runs, in a CI startup step or pipeline script:
   ```bash
   export ECR_TOKEN=$(aws ecr get-authorization-token \
     --output text \
     --query 'authorizationData[0].authorizationToken')
   ```

2. Reference it via `providers.environmentVariable()` in the credentials block. Gradle stores the env var _name_ in the config cache and re-reads the value on every build — the token itself is never cached:
   ```kotlin
   maven {
       url = uri("https://<account>.dkr.ecr.<region>.amazonaws.com")
       credentials {
           username = "AWS"
           password = providers.environmentVariable("ECR_TOKEN").get()
       }
   }
   ```

ECR tokens are valid for up to 12 hours. The threat model of the pre-generation pattern is equivalent to the CI environment variable attack surface — no new exposure.

**Task-execution use cases** (e.g. running `docker login` as a build step): use the `EcrClientBuildService` client directly inside a `WorkAction.execute()` body instead. The `ValueSource` abstraction adds no value there.

### `DescribeRepositoriesValueSource`

Returns a `Map<String, String>` keyed by repository name with the corresponding repository URI as the value:

```kotlin
val repos: Provider<Map<String, String>> = providers.of(DescribeRepositoriesValueSource::class) {
    parameters {
        service.set(ecr)
    }
}
```

## WorkAction: `AbstractGetAuthorizationTokenWorkAction`

Retrieves an ECR authorization token inside a `WorkAction`, keeping the token out of the Gradle
configuration cache. Subclass and implement `doExecute` to use the token:

```kotlin
abstract class DockerLoginAction : AbstractGetAuthorizationTokenWorkAction() {
    override fun doExecute(token: String) {
        // token is the base64-encoded "AWS:password" string suitable for docker login
    }
}

// Submit:
workerExecutor.noIsolation().submit(DockerLoginAction::class) {
    service.set(ecr)
}
```

ECR tokens are valid for up to 12 hours and have no explicit revocation API — `doExecute` provides
the correct execution-time scope. The token must not escape `doExecute`: storing it in a
WorkParameters property (even `@get:Internal`), a task input, or a shared file writes it to
`.gradle/configuration-cache/` in plaintext.

## WorkAction: `BatchDeleteImageAction`

Deletes a set of images by tag from an ECR repository:

```kotlin
workerExecutor.noIsolation().submit(BatchDeleteImageAction::class) {
    service.set(ecr)
    repositoryName.set("my-repo")
    imageTags.set(setOf("v1.0", "v1.1"))
}
```

To delete by digest instead of tag, use the underlying SDK directly.

## See Also

- [clients-base](../clients-base) — The underlying service client infrastructure
- [aws-ecr-kotlin-base](../aws-ecr-kotlin-base) — Kotlin SDK variant
