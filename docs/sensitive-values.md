# Sensitive values

How passwords, tokens and other secrets reach a gradle-tools build without being written to disk, and the one rule
that follows. Every value source, credential parameter and `WorkAction` that handles a secret points here.

## Where a value ends up

Gradle stores a provider in the configuration cache, not its value. A value ends up on disk only in the cases below.
Verified on Gradle 8.14 and 9.9 with a value source, `providers.environmentVariable` and a mapped provider, by
logging each `obtain()` call against the task action and by reading `.gradle/` after the build.

| How the value reaches the build | When it is computed | Configuration cache | Elsewhere on disk |
|---|---|---|---|
| Provider wired into an `@Internal` task property, a plain task field, a worker parameter or a build service parameter | when first needed during execution; again on every build, including a reused configuration cache | not stored | nowhere |
| The same provider on a task `@Input` | just before the task runs (for its up-to-date check) | not stored | in plaintext in `.gradle/<version>/executionHistory/`, and part of build cache keys |
| Read during configuration: `get()`, `orNull`, or a branch on it in a build script or a plugin's `apply` | during configuration; again on every build, to check the cache | stored | — |
| Gradle credentials, `providers.credentials(…)`, however they are wired | during configuration; again on every build, to check the cache | a configuration input; treat as stored | — |
| A literal set during configuration: `.set("…")`, `System.getenv(…)`, `CredentialReference.Literal(…)` | during configuration | stored | — |

## The rule: keep it lazy

For a sensitive value:

- Wire the provider (a value source, `providers.environmentVariable`, a `CredentialReference`) into an `@Internal`
  task property, a worker parameter or a build service parameter.
- Read it only during execution: in a task action, a `WorkAction`, or a build service's client creation.
- Never read it during configuration, never make it a task `@Input`, and never write it as a literal.

Value sources are therefore fine for secrets, as is fetching them inside a `WorkAction`: both keep the value out of
the configuration cache when used this way, and the value sources are the simpler of the two. Repository
`credentials { }` are the exception: their fields are plain strings set during configuration, so a token placed there
is always stored. Generate such a token before Gradle runs and pass it through an environment variable.

## `CredentialReference`

`CredentialReference` (in `clients-base`) is how build service parameters take credentials. It does not exist
because Gradle would store a lazily wired `Property<String>`; it would not. It exists to make the safe path the only
one:

- A `Property<String>` credential parameter cannot tell a lazy provider from an eager value. `set(System.getenv("X"))`
  or a `get()` during configuration stores the secret, and nothing flags it.
- A `CredentialReference` holds only the name of an environment variable or JVM system property. The build service
  resolves it in `createClient()`, during execution, and only the name is stored. The one way to store a secret is
  to create a `CredentialReference.Literal` during configuration.

A secret held elsewhere, such as a secret-store value source or a Gradle property, reaches a `CredentialReference`
parameter through `Provider<String>.asCredentialReference()`: a provider of a `CredentialReference.Literal`, computed
during execution like any other lazily wired provider, so the value is not stored. A `Literal` is stored only when it
is created during configuration. `Literal.toString()` hides the value, and creating a `Literal` by hand needs the
`@StoredCredential` opt-in, so Kotlin code (build scripts included) that does so gets a compiler warning unless it opts
in.

Gradle credentials (`providers.credentials(PasswordCredentials::class, "name")`) are the exception: Gradle reads them
during configuration however they are wired, so a changed password invalidates the configuration cache entry. Read
the underlying Gradle properties (`nameUsername`, `namePassword`) with `providers.gradleProperty` instead.

These behaviours are covered by `clients-base`'s `LazyCredentialReferenceSpec`.

## For contributors

- Every value source's KDoc carries the same "Configuration cache and sensitive values" paragraph, linking here.
- A new credential parameter on build service parameters is a `Property<CredentialReference>` named with a `Ref`
  suffix, resolved in `createClient()`.
- Tests that create a `CredentialReference.Literal` opt in with `@file:OptIn(StoredCredential::class)`; production
  code bridges providers with `asCredentialReference()` instead.
- A `WorkAction` that fetches a secret keeps it inside its own execution: not in a task input or output, a file, or a
  static field.
