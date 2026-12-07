# Clients Base

A Gradle library providing base types for managing service client lifecycles as Gradle build services.

## Overview

`clients-base` provides `AbstractClientBuildService`, an abstract base class for build services that manage a single
service client instance. Each subclass defines its client configuration as serializable `BuildServiceParameters`,
ensuring full compatibility with Gradle's configuration cache.

- **Per-client build service**: Each client registration is its own `BuildService`, allowing Gradle to serialize and
  deserialize the service reference and its parameters natively
- **Lazy instantiation**: Clients are created on first access and cached for the lifetime of the build service
- **Configuration cache safe**: Client configuration lives in `BuildServiceParameters`, surviving configuration cache
  hits. Consuming `ValueSource` and `WorkAction` parameters hold a `Property<BuildService>`, which Gradle serializes
  natively
- **Type-safe**: Each service returns its concrete client type directly

This library is the foundation for other libraries in this suite (`artifactory-base`, the AWS and GCP bases, etc.).

## Defining a Client Service

Subclass `AbstractClientBuildService` with the client type and a `BuildServiceParameters` interface containing the
serializable configuration needed to create the client:

```kotlin
abstract class MyClientBuildService :
    AbstractClientBuildService<MyClient, MyClientBuildService.Params>() {

    interface Params : BuildServiceParameters {
        val endpoint: Property<String>
    }

    override fun createClient(): MyClient = MyClient(parameters.endpoint.get())
}
```

### Registering a Client

Register the service using Gradle's `sharedServices`. Each named registration becomes an independent build service
instance with its own configuration:

```kotlin
val myClient = gradle.sharedServices.registerIfAbsent("my-client", MyClientBuildService::class) {
    parameters.endpoint.set("https://example.com")
}
```

Multiple clients of the same type can be registered with different names and configurations:

```kotlin
val prodClient = gradle.sharedServices.registerIfAbsent("my-client-prod", MyClientBuildService::class) {
    parameters.endpoint.set("https://prod.example.com")
}
val devClient = gradle.sharedServices.registerIfAbsent("my-client-dev", MyClientBuildService::class) {
    parameters.endpoint.set("https://dev.example.com")
}
```

### Using in ValueSources and WorkActions

Pass the service registration as a `Property<MyClientBuildService>` in the parameters interface. Gradle handles
serialization of the `BuildService` reference natively:

```kotlin
abstract class MyValueSource : ValueSource<String, MyValueSource.Parameters> {
    interface Parameters : ValueSourceParameters {
        val service: Property<MyClientBuildService>
        val query: Property<String>
    }

    override fun obtain(): String? {
        val client = parameters.service.get().getClient()
        return client.fetch(parameters.query.get())
    }
}
```

### `AbstractClientBuildService`

| Member | Description |
|---|---|
| `getClient()` | Returns the managed client instance, creating it lazily on first access |
| `createClient()` | Abstract; subclasses implement to create the client from `parameters` |
| `close()` | Closes the client if it implements `AutoCloseable` and was created |

## Credentials

Parameters that hold secrets are `Property<CredentialReference>` properties, named with a `Ref` suffix (e.g.
`passwordRef`, `tokenRef`). A `Property<String>` set lazily would stay out of the configuration cache too, but it
cannot tell a lazy provider from an eager value, and `set(System.getenv("TOKEN"))` stores the secret without warning.
A `CredentialReference` names where the secret is found, and `createClient()` resolves it during execution. See
[Sensitive values](../../docs/sensitive-values.md).

| Variant | Resolves from |
|---|---|
| `CredentialReference.EnvironmentVariable(name)` | `System.getenv(name)` |
| `CredentialReference.SystemProperty(name)` | `System.getProperty(name)` (a `systemProp.<name>` entry in `gradle.properties` is forwarded here) |
| `CredentialReference.Literal(value)` | The value itself. Set during configuration, it is **stored in the configuration cache in plaintext**; its `toString()` hides the value. Creating one by hand needs an opt-in (see below) |

A secret held elsewhere (a secret store's value source, a Gradle property) reaches a credential parameter through
`Provider<String>.asCredentialReference()`, a provider of a `Literal` computed during execution, which keeps the value
out of the configuration cache:

```kotlin
parameters.tokenRef.set(providers.gradleProperty("myToken").asCredentialReference())
```

Gradle credentials (`providers.credentials(PasswordCredentials::class, "name")`) are the exception: Gradle reads them
during configuration however they are wired, so their values are configuration inputs. Read the underlying Gradle
properties (`nameUsername`, `namePassword`) with `providers.gradleProperty` instead.

Creating a `Literal` by hand is marked with the `@StoredCredential` opt-in: Kotlin code, build scripts included, gets a
compiler warning unless it opts in. `asCredentialReference()` needs no opt-in. Where a stored credential is acceptable
(tests, local throwaway setups), opt in once per declaration, file or module:

```kotlin
@file:OptIn(com.kelvsyc.gradle.clients.StoredCredential::class) // first line of a file or build script
```

```kotlin
kotlin { compilerOptions { optIn.add("com.kelvsyc.gradle.clients.StoredCredential") } } // a whole module
```

```kotlin
abstract class MyClientBuildService :
    AbstractClientBuildService<MyClient, MyClientBuildService.Params>() {

    interface Params : BuildServiceParameters {
        val endpoint: Property<String>
        val tokenRef: Property<CredentialReference>
    }

    override fun createClient(): MyClient = MyClient(parameters.endpoint.get(), parameters.tokenRef.get().resolve())
}

val myClient = gradle.sharedServices.registerIfAbsent("my-client", MyClientBuildService::class) {
    parameters.endpoint.set("https://example.com")
    parameters.tokenRef.set(CredentialReference.EnvironmentVariable("MY_TOKEN"))
}
```

| Member | Description |
|---|---|
| `resolve()` | Returns the credential value; throws `IllegalStateException` if the variable or property is not set |
| `resolveOrNull()` | Returns the credential value, or `null` if the variable or property is not set |

## See Also

- [artifactory-base](../artifactory-base) — Client library built on top of `clients-base`
- [Gradle Build Services](https://docs.gradle.org/current/userguide/build_services.html) — Gradle documentation on shared build services
- [Gradle Providers](https://docs.gradle.org/current/userguide/lazy_configuration.html) — Gradle documentation on lazy evaluation
