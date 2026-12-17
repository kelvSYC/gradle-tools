# Credentials Core — internals

For maintainers. The consumer-facing behaviour is in [README.md](README.md).

## The lazy gate

A chain is a composition of providers, never evaluated during configuration. Per link:

```kotlin
val applies = link.notApplicable.map { false }.orElse(true)
val gate = conditions.fold(applies) { a, b -> a.zip(b) { x, y -> x && y } }
val linked = gate.filter { it }.zip(link.value) { _, value -> value }
```

The links are joined with `orElse`, ending in `ChainExhaustedValueSource`. A false guard or condition makes the gate
missing, so `zip` never reads the link's value; `orElse` stops at the first present link; a guard or value that throws
fails the read during execution.

## Never `flatMap`, never a provider lambda

Use only `map`, `zip`, `filter`, `orElse` and value sources in a chain, its guards and its conditions. A spike
(Gradle 9.9.3 and 8.14) showed:

- `flatMap` is evaluated when the configuration cache entry is stored. A guard behind it runs during configuration and
  becomes a configuration-cache input; a guard that throws fails the store ("error writing value"); a credential
  parameter set from another chain is computed during configuration.
- A `providers.provider { }` lambda is also evaluated when the entry is stored, so the terminal is a value source and
  constants are `objects.property(...).value(...)`.

`ChainConfigurationCacheSpec`'s condition test fails if the gate is written with `flatMap`.

## Why the chain's value is a re-set property

`CredentialChain.value` is a `Property<String>` set to a newly composed provider on every `from`. Users can wire
`value` before adding links (or read it from a `NamedDomainObjectProvider`), and every later link still takes part.

## Store guards

A store core's link guard is a value source over the store's build service (`Property<Service>`), reading
`service.get().parameters` during execution. Starting the service is cheap: `AbstractClientBuildService` creates its
client lazily. A credential parameter set from another chain is resolved then, once, when the service's parameters
are fixed, and the link's value reuses the same service.
