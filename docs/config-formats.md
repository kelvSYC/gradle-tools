# Configuration file format cores

Maintainer note for the cores that read configuration file formats. They are documented and behave as one family,
not as unrelated libraries.

| Format | Core | Parser |
|--------|------|--------|
| properties | `gradle-extensions` | `java.util.Properties` |
| JSON | `moshi-extensions` | Moshi (through kotlin-tools) |
| YAML | `snakeyaml-extensions` | SnakeYAML Engine (through kotlin-tools) |
| XML | `xml-extensions` | StAX (through kotlin-tools) |
| Pkl | `pkl-extensions` | pkl-core |
| dotenv | `dotenv-extensions` | dotenv-java |
| TOML | `toml-extensions` | tomlj |
| HOCON | `hocon-extensions` | Typesafe Config |

## Contract

Missing input and malformed input are separate cases:

| Input | Result |
|-------|--------|
| File missing | absent |
| File present but malformed | build fails (`InvalidUserDataException` naming the file and the parser's message) |
| File present but unreadable (a directory, permissions, I/O error) | build fails |
| Path or key does not resolve, or the value has the wrong type | absent |

- Decide "missing" with an explicit existence check before parsing, never by catching the parser's or the I/O layer's
  exception, so a malformed or unreadable file is never mistaken for a missing one.
- Parse once: one `ValueSource` per file; every accessor is a `Provider.map` on its result.
- A `Provider<String>.parseX()` string variant is a plain `map`, not a `ValueSource`: an absent string is absent, a
  malformed one fails the build.
- A structured result has a format-specific type (`YamlValue`, `JsonValue`, `XmlElement`, `TomlTable`, `HoconObject`) or
  a format-named accessor (`jsonPath`, `xpath`, `pklPath`), so accessors of two formats never clash. A flat result
  (properties, dotenv) is a plain JDK type (`Properties`, `Map<String, String>`) read with the existing JDK or
  `gradle-extensions` helpers (`getting`), not a format-specific duplicate. Parser types do not appear in the public
  API.
- The result must be configuration-cache serializable. Each `ValueSource` KDoc carries the same contract paragraph and
  the standard "Configuration cache and sensitive values" paragraph.

## Scope and guardrails

- These cores read at configuration time only. Reading at execution time (a task parsing its `@InputFile`) is out of
  scope: all a task could do with the result is hand on a heterogeneous container or write it to a file.
- Because a `ValueSource` is compared by its result whenever a cached configuration is reused, a format that pulls in
  other files (HOCON includes, Pkl imports) needs no list of those files.
- A format that can reach beyond the file it was given is confined: other files only under a root directory (default:
  the file's directory), no network or classpath sources unless the build script names both scheme and host, and
  environment variables only from an allowlist named in the build script, empty by default. A reference to a set
  variable outside the allowlist fails the build. HOCON does this through a confined includer and a substitution resolver; Pkl through its evaluator's root directory, module and
  resource allowlists (`allowedSchemes` opens more, such as `package`), a host allowlist for `http(s):`
  (`allowedHosts`, checked on every redirect) and an `env:` reader of our own.
- XML needs no guardrails: the kotlin-tools parser processes no DTDs or external entities.
- A format whose expansion syntax has no single standard stays literal rather than pick one dialect: dotenv values are
  not expanded, because Docker Compose, python-dotenv, Node's `dotenv-expand` and the shells each expand differently.
  Should expansion be added, it follows the environment-variable allowlist rule above.

## README template

Every format core's `README.md` uses these sections, in this order. The exception is properties, which is one section
of `gradle-extensions`' README (`PropertiesFromFileValueSource`) rather than a core of its own; that section states the
contract and links to the root README's family section.

1. Title and one paragraph: the format, the parser behind it, a link to the root README's "Configuration file formats"
   section.
2. `## Reading a file`: the `ProviderFactory` entry point and its overloads.
3. `## Reading a string`: `Provider<String>.parseX()`, or one line saying the format is file-only.
4. `## Reading values`: the accessors and how paths are written, or the format's own lookup.
5. `## Missing and malformed input`: the contract above, plus the format's specifics.
6. `## Configuration cache`: parse once, re-evaluated when a cached configuration is reused, and the pointer to
   [Sensitive values](sensitive-values.md) (stored only if read during configuration).
7. Format-specific sections (migration helpers, type adapters, base classes), if any.
8. `## Installation`.
