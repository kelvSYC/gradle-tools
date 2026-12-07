# dotenv-extensions

Gradle `ValueSource` and `Provider` extensions for reading dotenv (`.env`) files, backed by
[dotenv-java](https://github.com/cdimascio/dotenv-java). Part of the
[configuration file formats](../../README.md#configuration-file-formats) family.

## Reading a file

Use `ProviderFactory.dotenvFile()` to read a `.env` file into a `Provider<Map<String, String>>`, in file order. The
provider is evaluated lazily and is configuration-cache safe.

```kotlin
val env: Provider<Map<String, String>> = providers.dotenvFile(layout.projectDirectory.file(".env"))
```

Both a `RegularFile` and a `Provider<RegularFile>` are accepted. Only the keys declared in the file are returned; the
process environment is never mixed in. The map is read-only.

## Reading a string

dotenv is file-only: there is no string variant.

## Reading values

The result is a plain `Map<String, String>`, so read one entry with `getting(key)` from
[`gradle-extensions`](../gradle-extensions), which this library brings in. It is absent when the key is not declared; a
`Provider<String>` key works too.

```kotlin
import com.kelvsyc.gradle.providers.getting

val dbUrl: Provider<String> = env.getting("DATABASE_URL")
val port: Provider<String> = env.getting("PORT").orElse("8080")
```

Values are returned as written, after dotenv-java's unquoting: `URL="http://x?a=b"` gives `http://x?a=b`, and a
double-quoted value may span several lines. An unclosed single quote is kept literally (`A='x` gives `'x`).

### No variable expansion

Values are literal: `URL=http://${HOST}` gives `http://${HOST}`, and the process environment is never read. This is
deliberate. `.env` files have no single expansion standard: Docker Compose (`${VAR}`, `$VAR`, `${VAR:-default}`,
`${VAR-default}`, `${VAR:?error}`, single-quoted values literal), python-dotenv, Node's `dotenv-expand` and the shells
each expand differently, so any one choice would silently give some files a different meaning than the tool they were
written for. Compose a value in the build script instead, where it is visible:

```kotlin
val url: Provider<String> = env.getting("HOST").zip(env.getting("PORT")) { host, port -> "http://$host:$port" }
```

## Missing and malformed input

| Input | Result |
|-------|--------|
| File missing | absent |
| File present but malformed (a line without `=`, a double-quoted value that is never closed) | build fails |
| File present but unreadable (a directory, permissions) | build fails |
| Key not declared | absent |

Failures are an `InvalidUserDataException` naming the file. An empty file gives an empty map. Blank lines and `#`
comments are ignored.

## Configuration cache

The file is parsed once; every `getting` is a lazy `map` on the result. `obtain()` runs again whenever a cached
configuration is reused, so edits to the file are picked up.

The result is stored in the configuration cache only if something reads it during configuration. For a file with
sensitive values, follow [Sensitive values](../../docs/sensitive-values.md): wire the provider into an `@Internal`
task property or a worker parameter, read it only during execution, and never make it a task `@Input`.

## Installation

```kotlin
dependencies {
    implementation("com.kelvsyc.gradle:dotenv-extensions")
}
```
