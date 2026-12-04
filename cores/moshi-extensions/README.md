# moshi-extensions

Gradle `ValueSource` and `Provider` extensions for reading JSON, backed by [Moshi](https://github.com/square/moshi)
through [kotlin-tools `moshi-extensions`](https://github.com/kelvSYC/kotlin-tools), which provides the JSON tree API,
JSON path queries and streaming extensions. Part of the
[configuration file formats](../../README.md#configuration-file-formats) family.

## Reading a file

Use `ProviderFactory.jsonFile()` to parse a JSON file into a `Provider<JsonValue>` tree, or `ProviderFactory.jsonPath()`
to read one scalar from it as a `Provider<String>`. Both are evaluated lazily and are configuration-cache safe.

```kotlin
val config: Provider<JsonValue> = providers.jsonFile(layout.projectDirectory.file("config.json"))
val version: Provider<String> = providers.jsonPath(layout.projectDirectory.file("package.json"), "$.version")
```

`jsonFile` takes a `RegularFile` or a `Provider<RegularFile>`; `jsonPath` takes either, with the expression as a
`String` or a `Provider<String>`.

## Reading a string

Use `Provider<String>.parseJson()` to parse a string. It is absent when the string provider is absent.

```kotlin
val parsed: Provider<JsonValue> = providers.fileContents(layout.projectDirectory.file("data.json")).asText.parseJson()
```

## Reading values

From a `JsonValue`, use kotlin-tools' typed accessors (`stringAt`, `objectAt`, `at`, and so on):

```kotlin
val name: Provider<String> = config.map { it.stringAt("project", "name") }
```

`jsonPath` evaluates a JSON path expression and returns the single scalar it matches as text: strings as written,
numbers and booleans via `toString()`. It is absent when the expression matches no node, several nodes, `null` or a
non-scalar.

The JSON path implementation in kotlin-tools is a partial implementation of
[RFC 9535](https://www.rfc-editor.org/rfc/rfc9535.html): it supports the root (`$`), child access (`.key`, `['key']`,
`[0]`), wildcards (`.*`, `[*]`) and recursive descent (`..key`), but not array slices (`[start:end:step]`), filter
expressions (`[?expression]`) or function extensions.

## Missing and malformed input

| Input | Result |
|-------|--------|
| File missing | absent |
| File present but malformed (including an empty file, or content after the JSON value) | build fails |
| File present but unreadable (a directory, permissions) | build fails |
| `jsonPath` expression malformed | build fails |
| Path does not resolve to a single scalar | absent |

Failures are an `InvalidUserDataException` naming the file (or the expression) and Moshi's message. A malformed string
passed to `parseJson()` fails the same way when the provider is queried.

A malformed `jsonPath` expression fails even when the file is missing, since the expression is checked first.

## Configuration cache

Each `jsonFile` or `jsonPath` parses its file once; accessors on the result are lazy `map`s. `obtain()` runs again
whenever a cached configuration is reused, so edits to the file are picked up.

The result is stored in the configuration cache only if something reads it during configuration. For a file with
sensitive values, follow [Sensitive values](../../docs/sensitive-values.md): wire the provider into an `@Internal`
task property or a worker parameter, read it only during execution, and never make it a task `@Input`.

## Groovy migration helpers

The `com.kelvsyc.gradle.moshi.groovy` package provides operator extensions on `JsonValue` that
mimic Groovy's `JsonSlurper` dynamic property access. These are intended as a **temporary migration
aid** for codebases transitioning from Groovy to Kotlin — once the migration is complete, replace
usages with the typed accessors from kotlin-tools (`stringAt`, `objectAt`, `at`, etc.) and remove
the import.

```kotlin
import com.kelvsyc.gradle.moshi.groovy.*

val json = """{"users": [{"name": "Alice"}]}""".parseJson()

// Groovy-style chained navigation
val name = json["users"]?.get(0)?.get("name")?.asString()  // "Alice"
```

- `operator fun JsonValue.get(key: String): JsonValue?` — navigates by object key; returns `null`
  on type mismatch or missing key
- `operator fun JsonValue.get(index: Int): JsonValue?` — navigates by array index; returns `null`
  on type mismatch or out-of-bounds index

## Gradle type adapters

`Moshi.Builder.addGradleTypeAdapters()` registers adapters for common types:

- `UriAdapter` — serializes `java.net.URI` as a string
- `FileAdapter` — serializes `java.io.File` as an absolute path string

## Installation

```kotlin
dependencies {
    implementation("com.kelvsyc.gradle:moshi-extensions")
}
```
