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
| A literal set during configuration: `.set("…")`, `System.getenv(…)`, `CredentialReference.Literal` | during configuration | stored | — |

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
  to ask for it explicitly with `CredentialReference.Literal`.

Its limit: it can only name an environment variable or system property. A secret held in a secret store (AWS Secrets
Manager, Azure Key Vault, Google Secret Manager) reaches a `CredentialReference` parameter only by being put into
one of those first. A reference to a secret-store value, resolved by a build service during execution, would close
that gap; it does not exist yet.

## For contributors

- Every value source's KDoc carries the same "Configuration cache and sensitive values" paragraph, linking here.
- A new credential parameter on build service parameters is a `Property<CredentialReference>` named with a `Ref`
  suffix, resolved in `createClient()`.
- A `WorkAction` that fetches a secret keeps it inside its own execution: not in a task input or output, a file, or a
  static field.
