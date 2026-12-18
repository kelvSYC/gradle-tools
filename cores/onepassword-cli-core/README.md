# 1Password CLI Core

A Gradle plugin that reads 1Password secrets and items as lazy providers through the
[1Password CLI (`op`)](https://developer.1password.com/docs/cli/). 1Password ships no JVM SDK, so the core drives
`op`; every authentication mode `op` supports works.

Tested with `op` 2.43.0; the minimum is 2.18.0 (service accounts need it). There is no runtime version check.

Maintainers: see [INTERNALS.md](INTERNALS.md).

## Applying the Plugin

```kotlin
plugins {
    id("com.kelvsyc.gradle.onepassword-cli-core")
}
```

This adds the `onePassword { }` extension.

## Reading Secrets

```kotlin
import com.kelvsyc.gradle.clients.asCredentialReference

// A field reference: op://vault/item/[section/]field[?attribute=otp|type]
val token: Provider<String> = onePassword.secret("op://Build/Publishing/token")

// Reach an existing *Ref parameter lazily
publishTask.accessTokenRef.set(token.asCredentialReference())

// A whole item, for fields used together
val login: Provider<OnePasswordItem> = onePassword.item("op://Build/Publishing")
val user: Provider<String> = login.map { it["username"] }
```

- `secret(reference)` returns a `Provider<String>` with the value exactly as 1Password stores it (no trimming; an
  empty field is `""`). `?attribute=type` gives the field type as `op` reports it (`concealed`, `string`, `menu`,
  `date`, but `OTP`).
- `?attribute=otp` gives a one-time password, which is valid for about 30 seconds. The service never batches or
  keeps it and runs `op read` for each provider that asks, but Gradle computes a provider only once, so a reused
  provider returns the same, possibly expired, code. Create one `secret(otp)` provider per use and read it just
  before the code is used.
- `item(reference)` returns a `Provider<OnePasswordItem>` (`op://vault/item`). `item["label"]` finds a field by ID,
  else by label (case-insensitive); `item.field("label", section = "section")` narrows to a section and returns
  `null` when absent. An ambiguous name fails. The item's `toString()` never shows values.
- Nothing runs until a provider is read. An item, or a field of an existing item, that does not exist makes the
  provider absent (`secret()` and `item()` alike), so `.orElse(...)` applies; this follows the
  [secret-store read contract](../../docs/secret-stores.md). Every other failure (a vault that does not exist, which is
  also what an account without access to it sees, `op` not installed, a lockout, an ambiguous field) is raised when
  the provider is read, naming the reference and carrying `op`'s message.

### Configuration

| Property | Type | Description |
|---|---|---|
| `opCommand` | `Property<String>` | The `op` executable; unset finds `op` on the `PATH` (`which op`). |
| `account` | `Property<String>` | The account passed as `op --account`; unset uses `op`'s default. |
| `tokenRef` | `Property<CredentialReference>` | Service account token, given to `op` as `OP_SERVICE_ACCOUNT_TOKEN`; unset lets `op` inherit the build's environment. |

`opCommand`, `account` and `tokenRef` are finalized by the first `secret()` or `item()` call.

The service that talks to `op` is chosen by these three values, so they are computed during configuration: an
explicitly set provider for `opCommand` or `account` is read then. `tokenRef` must be a
`CredentialReference.EnvironmentVariable` or `CredentialReference.SystemProperty`, which names where the token lives
without reading it. A `Literal` (for example from `asCredentialReference()`) is rejected with a clear error, after
being computed. The token itself is resolved only when `op` runs.

```kotlin
onePassword {
    tokenRef.set(CredentialReference.EnvironmentVariable("OP_SERVICE_ACCOUNT_TOKEN"))
}
```

Projects configured identically share one service and one `op` call; projects configured differently get separate
services, so one project's references are never fetched with another's token. Configure every project the same way
(for example in a convention plugin) to get one connection.

## In a Credential Chain

`onePassword.source(reference)` is a link for a credential chain of
[credentials-core](../credentials-core/README.md):

```kotlin
val publishToken = credentialChains.register("publishToken") {
    from(onePassword.source("op://Build/Publishing/token"))
    from(credentialChains.environmentVariable("PUBLISH_TOKEN"))
}
```

Its value is `secret(reference)`, read through the same service and batch, so a missing item or field is not found and
the chain moves on. The link does not apply, and the chain skips it without running `op`, when:

- the `op` command is not found (`opCommand`, or `op` on the `PATH`);
- `tokenRef` is set and the variable or property it names is unset or empty;
- neither a token (`tokenRef`, or `OP_SERVICE_ACCOUNT_TOKEN` inherited from the environment) nor a 1Password Connect
  environment (`OP_CONNECT_HOST` and `OP_CONNECT_TOKEN`) is configured, so `op` would run in desktop-app mode, and the
  build runs on CI, where no one approves the app's prompt (credentials-core's `ci` predicate, which the
  `credentialChains.ci` Gradle property overrides).

Once the link applies, every other `op` failure (authorization, an invalid token, an unreachable account) fails the
build. The guard is evaluated during execution, on every build.

## Authentication

- **Service account (CI).** Set `OP_SERVICE_ACCOUNT_TOKEN` in the environment (or point `tokenRef` at it). Service
  accounts are rate limited by 1Password: a 429 lockout can last hours and blocks every automation on the account.

  | Plan | Reads per hour per token | Reads per day per account |
  |---|---|---|
  | Families | 1,000 | 1,000 |
  | Teams | 1,000 | 5,000 |
  | Business | 10,000 | 50,000 |

  Business tokens also allow 1,000 writes per hour; this plugin only reads.

- **Desktop app (laptops).** `op` signs in through the 1Password app. It works from the Gradle daemon, with one
  approval per daemon process (reused by later builds on that daemon). Several connections share that one approval
  when their services load the plugin's classes from the same classloader: they then run one `op` process at a time,
  so the first call's prompt is answered before another connection calls `op`. Apply the plugin once at the root so
  every subproject shares its classes:

  ```kotlin
  // root build.gradle.kts
  plugins {
      id("com.kelvsyc.gradle.onepassword-cli-core") apply false
  }
  ```

  and apply it in the subprojects that use it. Included builds that use the same plugin version share its classes
  too (measured: six included builds, one prompt); a different version loads separately and may prompt. If the
  prompt is not answered, `op` fails after 60 s with `authorization timeout`; the build's error then says to approve
  the prompt or use a service account token in non-interactive builds.
- **1Password Connect.** `op` supports it through `OP_CONNECT_HOST` and `OP_CONNECT_TOKEN`, so it is expected to work.
  It is untested.

The plugin does not install `op` or sign in.

## Cost Model

Each `op` process takes about 0.6 s warm, 1 to 1.5 s cold, and spends rate-limit reads (about 1 per `op inject`, 2
for a cold `op read`, 1 to 2 per `op item get`). The plugin therefore runs at most one `op` process at a time (across
the connections that share its classes, see Authentication) and keeps every result but one-time passwords in memory
for the build.

- **References registered with `secret()` before the first read**, except one-time passwords, are resolved together
  in one `op inject` call, about one read per build, however many secrets and projects there are. "Build" means one
  Gradle build: in a composite, each included build that reads secrets has its own service and runs its own
  `op inject`, one after another (measured: six included builds, six calls, about 0.6 to 0.9 s each). Apply the
  plugin only in the builds that need secrets; a composite of many builds that all read secrets pays one call per
  build on every run.
- **Other references** cost one `op item get` per item (shared by every later reference to the same item), because
  they are not part of the batch: references registered after the service was first used (for example when a
  provider is read during configuration without the configuration cache), and `item()` calls. Such a reference with
  `?attribute=type` costs one `op read` instead, up to 2 rate-limit reads when cold.
- **One-time passwords** (`?attribute=otp`) cost one `op read` per provider, up to 2 rate-limit reads each when
  cold.
- If the batch or an item lookup fails, `op whoami` (at most once per service while it passes) tells a connection
  failure from one bad reference. A connection failure (an unanswered desktop prompt, an invalid token, a lockout)
  fails the build without more `op` calls. Otherwise a failed batch resolves each reference through its item (and each
  `?attribute=type` reference through its own `op read`), so the error names the reference that failed.

Register `secret()` calls during configuration and read their providers only during execution. With the
configuration cache on, reading a `secret()` or `item()` provider during configuration fails the build (the build
service is used at configuration time), so no cache entry is stored. Without it, the read works, but the value is
computed during configuration and later references may miss the batch.

### Rotation

Values are read once per build and kept in memory until it ends; a secret rotated in 1Password during a build is
seen by the next build (nothing is kept between builds, and a configuration cache hit fetches values again).
References resolved in the same `op inject` are read at the same moment; references read separately (`item()`,
references registered late, the per-item fallback after a failed batch) may straddle a rotation, so fields that must
match, such as a username and password, are safest registered before the first read or taken from one `item()`. A
service account token revoked during a build fails the remaining `op` calls as a connection failure. The caching is
deliberate, to keep `op` calls and rate-limit reads down; a value that must be read at the moment of use is a job for
a task that runs `op read` itself.

## Sensitive Values

Secrets stay lazy: wire them into an `@Internal` task property, a worker parameter or a build service parameter, read
them only during execution, never during configuration (with the configuration cache on, that fails the build; see
Cost Model), never as a task `@Input`. See
[docs/sensitive-values.md](../../docs/sensitive-values.md). Values never appear on a command line, in a file, in the
configuration cache or in an exception message.

## Repository Credentials

`credentials { }` and `PasswordCredentials` are not supported: Gradle reads them during configuration, so they
cannot stay lazy. Generate the token before Gradle runs (for example with `op run`, below) and pass it in an
environment variable.

## Alternatives Outside This Plugin

- **`op run --env-file=… -- ./gradlew …`** (or `op run --environment <id>` for a 1Password Environment) around the
  whole build, read with `providers.environmentVariable` and wired lazily. It suits repository credentials and builds
  whose only consumers are environment variables. Trade-offs: every listed secret is resolved on every invocation,
  and the values are visible to every process the build starts.
- **Not recommended:** wrapping individual tasks in `op run` (one `op` call per task), and reading a 1Password
  Environment's local `.env` named pipe during configuration (desktop app only, and the configuration cache cannot
  fingerprint a pipe).
