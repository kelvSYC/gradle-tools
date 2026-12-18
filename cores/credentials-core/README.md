# Credentials Core

A Gradle plugin that declares **credential chains**: the places a credential may come from, in order. The first
link that holds the credential wins; links that do not apply on this machine, or whose conditions are false, are
skipped; a link that is present but broken fails the build.

The same credential often comes from different places depending on where the build runs: the 1Password desktop app or
a personal cloud identity on a developer's machine, an injected environment variable or a service account on CI. A
chain states that once, instead of `if (CI) … else …` and `.orElse` in every build script, and it is safe to write
without knowing each source's hidden costs: a source that cannot work here keeps itself out (the 1Password link, for
example, never waits for a desktop approval on CI).

Maintainers: see [INTERNALS.md](INTERNALS.md).

## Applying the Plugin

```kotlin
plugins {
    id("com.kelvsyc.gradle.credentials-core")
    id("com.kelvsyc.gradle.onepassword-cli-core") // for onePassword.source(...)
}
```

This adds the `credentialChains { }` extension.

## Declaring a Chain

```kotlin
val publishToken = credentialChains.register("publishToken") {
    from(onePassword.source("op://Build/Publishing/token"))
    from(credentialChains.environmentVariable("PUBLISH_TOKEN")) {
        onlyIf(credentialChains.environment.ci)
    }
}

tasks.named<PublishTask>("publish") {
    accessTokenRef.set(publishToken.flatMap { it.reference })
}
```

- `credentialChains.register(name) { … }` declares a chain; a chain exposes `value: Provider<String>` and
  `reference: Provider<CredentialReference>`, for `*Ref` parameters of tasks and build services, including another
  store's credential parameters that accept a provider-backed reference (a chain feeding a cloud store's access key).
  `onePassword.tokenRef` does not: it is read during configuration and must name an environment variable or system
  property.
- `from(link)` adds a link; `from(link) { onlyIf(condition) }` adds it with conditions (repeatable; all must be true;
  a condition with no value counts as false).
- Links come from each source's own core (`onePassword.source(…)`), from this core (below), or from any provider:
  `from("description", provider)` wraps a provider that follows the
  [read contract](../../docs/secret-stores.md) (present when found, absent when not found, a failure otherwise).

### Links in this core

| Link | Applies | Not found when |
|---|---|---|
| `credentialChains.environmentVariable(name)` | always | unset or empty |
| `credentialChains.systemProperty(name)` | always | unset or empty |
| `credentialChains.gradleProperty(name)` | always | unset or empty |
| `from(description, provider)` | always | the provider is absent |

### Conditions

`credentialChains.environment` offers lazy predicates for `onlyIf`:

- `ci`: the `credentialChains.ci` Gradle property (`true` or `false`) when set, for a CI system that is not detected
  or a machine that is wrongly detected as CI (any other value fails the build); otherwise gradle-extensions'
  `ContinuousIntegrationProviders.detected`, which recognises the common CI platforms from their environment variables.
  The store cores' guards use the same predicate.
- `macOs`, `linux`, `windows`: from the `os.name` system property.

Any `Provider<Boolean>` works, for example `credentialChains.environment.ci.map { !it }` for "not on CI".

## Failure Semantics

| Situation | Result |
|---|---|
| The link does not apply here (its own guard, such as `op` not installed) | Skipped: `not applicable: <reason>` |
| A condition is false | Skipped: `condition false` |
| The link answers "not found" | Skipped: `not found` |
| The link fails (a store error, or a link set up wrongly) | The build fails, naming the link; later links are not tried |
| Every link is skipped | The build fails with `chain '<name>' has no value:` and one line per link with its reason |

Later links are not read once a link wins, and a skipped link's value is never read.

## Configuration Cache and Sensitive Values

Nothing about a chain is evaluated during configuration. Guards, conditions and values are all read during execution,
when the chain's value is first read, and again on every build, including one that reuses the configuration cache: a
cached build decides the chain again. Wire `value` or `reference` into an `@Internal` task property or a build service
parameter. Reading it during configuration (`get()`, `orNull`) computes the secret then and stores it in the cache
entry. See [Sensitive values](../../docs/sensitive-values.md).

## Writing a store link

A store core offers a link as a `CredentialLink(description, value, notApplicable)`: `value` follows the read contract
in [`docs/secret-stores.md`](../../docs/secret-stores.md), and `notApplicable` is a guard value source, obtained at
execution, that returns the reason the link does not apply on this machine (or nothing when it does). The guard decides
without reading a secret; `GuardEnvironment.SYSTEM` answers whether the variables and properties that credential
references name are set and non-empty, and whether credential files exist (one that
exists but cannot be read fails the build). See [INTERNALS.md](INTERNALS.md) for the
laziness rules a link must follow.
