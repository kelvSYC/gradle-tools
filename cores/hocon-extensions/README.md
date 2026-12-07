# hocon-extensions

Gradle `ValueSource` and `Provider` extensions for reading HOCON (`application.conf` and friends), backed by
[Typesafe Config](https://github.com/lightbend/config), the reference implementation. Part of the
[configuration file formats](../../README.md#configuration-file-formats) family.

## Reading a file

Use `ProviderFactory.hoconFile()` to parse a HOCON file into a `Provider<HoconObject>`, with its `include`s and
`${...}` substitutions resolved. The provider is evaluated lazily and is configuration-cache safe.

```kotlin
val config: Provider<HoconObject> = providers.hoconFile(layout.projectDirectory.file("application.conf"))
```

Both a `RegularFile` and a `Provider<RegularFile>` are accepted. A second argument configures the read:

```kotlin
val config = providers.hoconFile(layout.projectDirectory.file("conf/prod.conf")) {
    allowedEnvironmentVariables.addAll("PORT", "DB_HOST") // environment variables substitutions may read
    includeRoot.set(layout.projectDirectory.dir("conf"))   // where includes may resolve (default: the file's directory)
}
```

### Includes

Only file includes are allowed, so that what a HOCON file can pull into the build is limited to files you can see:

| Include | Result |
|---------|--------|
| `include "x.conf"`, `include file("x.conf")` | resolved against the including file's directory |
| `include file("/abs/x.conf")` | that file |
| a file that does not exist | ignored; `include required(...)` fails the build |
| a file outside `includeRoot` (`../x.conf`, an absolute path, a symbolic link out) | build fails |
| `include url(...)`, `include classpath(...)` | build fails |

A missing relative include is never looked up on the classpath, as Typesafe Config would otherwise do. Include cycles
and very deep nesting fail, as Typesafe Config already ensures.

### Environment variables

`${VAR}` and `${?VAR}` substitutions read only the variables in `allowedEnvironmentVariables`, which is empty by
default, so every environment variable a build reads through HOCON is named in the build script.

| Substitution | Result |
|--------------|--------|
| defined in the file itself (`b = ${a}`) | resolved as usual; the environment is not consulted |
| allowed variable, set | its value |
| allowed variable, not set | `${?VAR}` drops the key; `${VAR}` fails the build |
| variable not allowed, set | build fails, naming the variable |
| variable not allowed, not set | treated as not set |

A set variable outside the list fails even through `${?VAR}`, rather than silently disappearing. An unset one is
treated as not set, so optional references to keys of the file (`a = ${?override.a}`) keep working.

## Reading a string

Use `Provider<String>.parseHocon()` to parse a string. It is absent when the string provider is absent. A string has no
directory and no allowlist: any `include` fails, and so does a substitution that would read an environment variable
that is set. Use `hoconFile` for either.

```kotlin
val config: Provider<HoconObject> = someStringProvider.parseHocon()
```

## Reading values

Each accessor takes one segment per level of nesting and is absent when the path does not resolve, the value is
`null`, or it has another type.

```kotlin
val host: Provider<String>   = config.stringAt("server", "host")
val port: Provider<Int>      = config.intAt("server", "port")
val size: Provider<Long>     = config.longAt("server", "maxBytes")
val ratio: Provider<Double>  = config.doubleAt("server", "ratio")
val debug: Provider<Boolean> = config.booleanAt("server", "debug")
val server: Provider<HoconObject> = config.objectAt("server")
val items: Provider<List<Any?>>   = config.listAt("items")
```

- List elements are addressed by their index as a segment: `stringAt("items", "0")`.
- A quoted key containing dots is one segment: for `"a.b" = 1`, use `intAt("a.b")`.
- `objectAt` returns a `HoconObject`, so accessors chain below it: `config.objectAt("server").stringAt("host")`.
- HOCON's automatic type conversions apply: a string holding a number is read by `intAt`, `longAt` and `doubleAt`, and
  the strings `true`, `yes`, `on`, `false`, `no` and `off` are read by `booleanAt`. `stringAt` returns the text of any
  scalar.
- `intAt` is absent for an integer outside the `Int` range; use `longAt`. `doubleAt` also accepts integers.
- Durations and sizes (`10s`, `512M`) are not converted; read them with `stringAt`.

`HoconObject.values` holds the whole object as plain Kotlin types: `Map<String, Any?>` for objects, `List<Any?>` for
lists, and `String`, `Long`, `Double`, `Boolean` or `null` for scalars. A number whose text does not survive conversion
(`1.10`, `007`) is kept as its text, a `String`, so `stringAt` returns it as written, like Typesafe's `getString`; the
numeric accessors still read it. Keys are sorted by name: HOCON objects are unordered, and includes, merges and
substitutions leave no single document order. The maps and lists are read-only.

## Missing and malformed input

| Input | Result |
|-------|--------|
| File missing | absent |
| File present but malformed | build fails |
| File present but unreadable (a directory, permissions) | build fails |
| An include or substitution the guardrails refuse (see [Includes](#includes) and [Environment variables](#environment-variables)) | build fails |
| `${VAR}` that cannot be resolved | build fails |
| `${?VAR}` that cannot be resolved | the key is dropped |
| Path does not resolve, the value is `null`, or it has another type | absent |

Failures are an `InvalidUserDataException` naming the file and Typesafe Config's message. A malformed string passed to
`parseHocon()` fails the same way when the provider is queried. An empty file gives an empty object.

## Configuration cache

The file is parsed once; every accessor is a lazy `map` on the result. `obtain()` runs again whenever a cached
configuration is reused, so edits to the file, to its includes, or to the allowed environment variables are picked
up: Gradle compares the result, not a list of files, so includes need no declaring.

The result is stored in the configuration cache only if something reads it during configuration. For a file with
sensitive values, follow [Sensitive values](../../docs/sensitive-values.md): wire the provider into an `@Internal`
task property or a worker parameter, read it only during execution, and never make it a task `@Input`.

## Installation

```kotlin
dependencies {
    implementation("com.kelvsyc.gradle:hocon-extensions")
}
```
