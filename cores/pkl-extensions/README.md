# pkl-extensions

Gradle `ValueSource` implementations for evaluating [Pkl](https://pkl-lang.org/), Apple's configuration language,
backed by Pkl's own `org.pkl-lang:pkl-core`. Part of the
[configuration file formats](../../README.md#configuration-file-formats) family.

## Reading a file

Use `ProviderFactory.pklPath()` to evaluate a Pkl file and read one value from it as a `Provider<String>`. The
provider is evaluated lazily and is configuration-cache safe.

```kotlin
val host: Provider<String> = providers.pklPath(layout.projectDirectory.file("config.pkl"), "database.host")
```

The file may be a `RegularFile` or a `Provider<RegularFile>`, and the path a `String` or a `Provider<String>`. A third
argument configures the evaluation:

```kotlin
// pkl/app/config.pkl imports "../shared/defaults.pkl", so the root must cover all of pkl/
val host = providers.pklPath(layout.projectDirectory.file("pkl/app/config.pkl"), "database.host") {
    includeRoot.set(layout.projectDirectory.dir("pkl")) // where file imports and reads may resolve
    allowedEnvironmentVariables.add("DB_HOST")          // environment variables read("env:…") may read
}
```

`includeRoot` must contain the input file itself. It defaults to the input file's real directory (symbolic links
followed), so a linked config file evaluates from where it really is.

### Imports and reads

Evaluation is confined, so that what a Pkl module can pull into the build is limited to what the build script allows:

| Import or `read(…)` | Result |
|---------------------|--------|
| `pkl:` standard library modules | allowed |
| `file:` modules and resources inside `includeRoot` (default: the file's directory) | allowed |
| `file:` outside `includeRoot` (`../x.pkl`, an absolute path) | build fails |
| `env:` | see [Environment variables](#environment-variables) |
| `package:` | build fails, unless `allowedSchemes` contains `package`; that also allows the `https:` reads Pkl downloads packages with |
| `https:`, `modulepath:`, `prop:` and any other scheme | build fails, unless `allowedSchemes` contains it |

`prop:` reads never see the JVM's system properties: the evaluation has none.

### Environment variables

`read("env:VAR")` and `read?("env:VAR")` read only the variables in `allowedEnvironmentVariables`, which is empty by
default, so every environment variable a build reads through Pkl is named in the build script.

| Variable | Result |
|----------|--------|
| allowed, set | its value |
| allowed, not set | `read?` gives `null`; `read` fails the build |
| not allowed, set | build fails, naming the variable |
| not allowed, not set | treated as not set |

A set variable outside the list fails even through `read?`, rather than silently falling back to a default. A glob
read of the environment (`read*("env:*")`) always fails.

## Reading a string

Pkl is file-only: there is no string variant.

## Reading values

The path is a dot-separated list of property names from the module root. Given:

```pkl
database = new {
    host = "localhost"
    port = 5432
}
```

- `"database.host"` gives `"localhost"`.
- `"database.port"` gives `"5432"`: numbers and booleans are returned as text.
- `"database"` is absent: objects, listings, mappings and `null` are not scalars.
- `"database.missing"` is absent.

## Missing and malformed input

| Input | Result |
|-------|--------|
| File missing | absent |
| File present but malformed (syntax error, evaluation error such as a failed type constraint or `throw`) | build fails |
| File present but unreadable (a directory, permissions) | build fails |
| An import or read the guardrails refuse | build fails |
| Path does not resolve, or the value is not a scalar | absent |

Failures are an `InvalidUserDataException` naming the file and Pkl's error message.

## Configuration cache

Each `pklPath` evaluates the file once. `obtain()` runs again whenever a cached configuration is reused, so edits to the
file, to the modules it imports, or to the allowed environment variables are picked up: Gradle compares the result,
not a list of files, so imports need no declaring.

Gradle stores the result in the configuration cache in plaintext. Do not read secrets this way: evaluate a module
containing sensitive data inside a `@TaskAction` or `WorkAction` instead.

## Custom value sources

`AbstractPklValueSource` is the base to extend for other results: implement `doObtain(PModule)` to turn the evaluated
module into a value. The base handles the file, the guardrails above (its `Parameters` carry `includeRoot`,
`allowedEnvironmentVariables` and `allowedSchemes`) and the missing/malformed contract. For the configuration cache,
the result type must be `java.io.Serializable`; `PModule` itself is not, so do not return it directly.

## Installation

```kotlin
dependencies {
    implementation("com.kelvsyc.gradle:pkl-extensions")
}
```
