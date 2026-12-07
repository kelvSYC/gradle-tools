# toml-extensions

Gradle `ValueSource` and `Provider` extensions for reading TOML 1.0, backed by [tomlj](https://github.com/tomlj/tomlj)
2.x, the parser library Gradle itself uses for version catalogs (Gradle bundles its own 1.x copy). Part of the
[configuration file formats](../../README.md#configuration-file-formats) family.

## Reading a file

Use `ProviderFactory.tomlFile()` to parse a TOML file into a `Provider<TomlTable>`. The provider is evaluated lazily and
is configuration-cache safe.

```kotlin
val config: Provider<TomlTable> = providers.tomlFile(layout.projectDirectory.file("config.toml"))
```

Both a `RegularFile` and a `Provider<RegularFile>` are accepted.

## Reading a string

Use `Provider<String>.parseToml()` to parse a string. It is absent when the string provider is absent.

```kotlin
val config: Provider<TomlTable> = someStringProvider.parseToml()
```

## Reading values

Each accessor takes one segment per level of nesting and is absent when the path does not resolve or the value has
another type.

```kotlin
val host: Provider<String>   = config.stringAt("server", "host")
val port: Provider<Int>      = config.intAt("server", "port")
val size: Provider<Long>     = config.longAt("server", "maxBytes")
val ratio: Provider<Double>  = config.doubleAt("server", "ratio")
val debug: Provider<Boolean> = config.booleanAt("server", "debug")
val server: Provider<TomlTable> = config.tableAt("server")
val items: Provider<List<Any?>> = config.arrayAt("items")
```

- Array elements are addressed by their index as a segment: `stringAt("items", "0")`.
- A quoted key containing dots is one segment: for `"a.b" = 1`, use `intAt("a.b")`.
- `tableAt` returns a `TomlTable`, so accessors chain below it: `config.tableAt("server").stringAt("host")`.
- `stringAt` returns the text of any scalar: strings as written, numbers and booleans as text, dates and times in
  ISO-8601 form.
- `intAt` is absent for an integer outside the `Int` range; use `longAt`. `doubleAt` also accepts integers. There is no
  conversion from strings to numbers or booleans.

`TomlTable.values` holds the whole table as plain Kotlin types: `Map<String, Any?>` for tables, `List<Any?>` for arrays,
and `String`, `Long`, `Double`, `Boolean`, `OffsetDateTime`, `LocalDateTime`, `LocalDate` or `LocalTime` for scalars.
Keys keep their document order. The maps and lists are read-only.

## Missing and malformed input

| Input | Result |
|-------|--------|
| File missing | absent |
| File present but malformed (syntax error, duplicate key) | build fails |
| File present but unreadable (a directory, permissions) | build fails |
| Path does not resolve, or the value has another type | absent |

Failures are an `InvalidUserDataException` naming the file and listing every error tomlj reports, each with its line
and column. A malformed string passed to `parseToml()` fails the same way when the provider is queried. An empty file
gives an empty table.

## Configuration cache

The file is parsed once; every accessor is a lazy `map` on the result. `obtain()` runs again whenever a cached
configuration is reused, so edits to the file are picked up.

The result is stored in the configuration cache only if something reads it during configuration. For a file with
sensitive values, follow [Sensitive values](../../docs/sensitive-values.md): wire the provider into an `@Internal`
task property or a worker parameter, read it only during execution, and never make it a task `@Input`.

## Installation

```kotlin
dependencies {
    implementation("com.kelvsyc.gradle:toml-extensions")
}
```
