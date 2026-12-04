# snakeyaml-extensions

Gradle `ValueSource` and `Provider` extensions for reading YAML, backed by
[kotlin-tools `snakeyaml-extensions`](https://github.com/kelvSYC/kotlin-tools) (SnakeYAML Engine). Part of the
[configuration file formats](../../README.md#configuration-file-formats) family.

## Reading a file

Use `ProviderFactory.yamlFile()` to parse a YAML file into a `Provider<YamlValue>` tree. The provider is evaluated
lazily and is configuration-cache safe.

```kotlin
val config: Provider<YamlValue> = providers.yamlFile(layout.projectDirectory.file("config.yaml"))
```

Both a `RegularFile` and a `Provider<RegularFile>` are accepted.

## Reading a string

Use `Provider<String>.parseYaml()` to parse a string. It is absent when the string provider is absent or the string is
an empty document.

```kotlin
val value: Provider<YamlValue> = someStringProvider.parseYaml()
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
val server: Provider<YamlMapping> = config.mappingAt("server")
val items: Provider<YamlSequence> = config.sequenceAt("items")
```

- Sequence elements are addressed by their index as a segment: `stringAt("items", "0")`.
- YAML scalars are text: `stringAt` returns any scalar as written, and the numeric and boolean accessors parse it.

## Missing and malformed input

| Input | Result |
|-------|--------|
| File missing | absent |
| File empty (a YAML document whose value is null) | absent |
| File present but malformed (including a duplicate mapping key) | build fails |
| File present but unreadable (a directory, permissions) | build fails |
| Path does not resolve, or the value has another type | absent |

Failures are an `InvalidUserDataException` naming the file and SnakeYAML's message. A malformed string passed to
`parseYaml()` fails the same way when the provider is queried. SnakeYAML Engine's default limits apply, including its
limit on aliases, which stops alias-expansion ("billion laughs") documents. A mapping with a duplicate key is
malformed, as YAML 1.2 requires unique keys, and fails the build; keys are compared as text, so `1` and `"1"` count as
duplicates.

## Configuration cache

The file is parsed once; every accessor is a lazy `map` on the result. `obtain()` runs again whenever a cached
configuration is reused, so edits to the file are picked up.

The result is stored in the configuration cache only if something reads it during configuration. For a file with
sensitive values, follow [Sensitive values](../../docs/sensitive-values.md): wire the provider into an `@Internal`
task property or a worker parameter, read it only during execution, and never make it a task `@Input`.

## Installation

```kotlin
dependencies {
    implementation("com.kelvsyc.gradle:snakeyaml-extensions")
}
```
