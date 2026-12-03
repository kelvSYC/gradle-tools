# xml-extensions

Gradle `ValueSource` and `Provider` extensions for reading XML, backed by
[kotlin-tools `xml-extensions`](https://github.com/kelvSYC/kotlin-tools), which provides the XML tree API, a StAX
parser and the XPath query engine. Part of the [configuration file formats](../../README.md#configuration-file-formats)
family.

## Reading a file

Use `ProviderFactory.xmlFile()` to parse an XML file into a `Provider<XmlElement>` tree, or `ProviderFactory.xpath()` to
read one value from it as a `Provider<String>`. Both are evaluated lazily and are configuration-cache safe.

```kotlin
val pom: Provider<XmlElement> = providers.xmlFile(layout.projectDirectory.file("pom.xml"))
val version: Provider<String> = providers.xpath(layout.projectDirectory.file("pom.xml"), "version")
```

`xmlFile` takes a `RegularFile` or a `Provider<RegularFile>`; `xpath` takes either, with the expression as a `String` or
a `Provider<String>`.

The parser is non-validating and processes no DTDs or external entities, so an XML file cannot pull other files or URLs
into the build (no XXE).

## Reading a string

Use `Provider<String>.parseXml()` to parse a string. It is absent when the string provider is absent.

```kotlin
val parsed: Provider<XmlElement> = providers.fileContents(layout.projectDirectory.file("config.xml")).asText.parseXml()
```

## Reading values

From an `XmlElement`, use kotlin-tools' accessors:

```kotlin
val artifactId: Provider<String> = pom.map { it.element("artifactId")?.stringValue }
```

`xpath` evaluates an XPath expression and returns the string value of the single node it matches. It is absent when
the expression matches no node or several nodes.

The XPath implementation in kotlin-tools is a deliberately partial implementation of XPath 1.0: it supports child
navigation (`name`, `prefix:name`), descendant search (`//`), wildcards (`*`), attribute access (`@attr`), node tests
(`text()`, `node()`) and predicates (`[n]`, `[@attr='value']`, `[child]`). It does not support axes syntax, functions,
arithmetic operators, union (`|`) or parent navigation; express such logic in Kotlin instead.

## Missing and malformed input

| Input | Result |
|-------|--------|
| File missing | absent |
| File present but malformed (including an empty file, or content after the root element) | build fails |
| File present but unreadable (a directory, permissions) | build fails |
| `xpath` expression malformed | build fails |
| Path does not resolve to a single node | absent |

Failures are an `InvalidUserDataException` naming the file (or the expression) and the parser's message. A malformed
string passed to `parseXml()` fails the same way when the provider is queried.

A malformed `xpath` expression fails even when the file is missing, since the expression is checked first. The
kotlin-tools XPath parser is lenient, though: it rejects some malformed expressions (such as `a[`) but reads others
(such as `a[1` or `a]`) as some valid expression, which then usually matches nothing and is absent.

## Configuration cache

Each `xmlFile` or `xpath` parses its file once; accessors on the result are lazy `map`s. `obtain()` runs again whenever
a cached configuration is reused, so edits to the file are picked up.

Gradle stores the result in the configuration cache in plaintext. Do not read secrets this way: read a file containing
sensitive data inside a `@TaskAction` or `WorkAction` instead.

## Groovy migration helpers

The `com.kelvsyc.gradle.xml.groovy` package provides operator extensions on `XmlElement` that
mimic Groovy's `XmlSlurper` GPathResult navigation. These are intended as a **temporary migration
aid** — once the migration is complete, replace usages with the direct accessors from kotlin-tools
(`element`, `elements`, `attr`, `query`, etc.) and remove the import.

```kotlin
import com.kelvsyc.gradle.xml.groovy.*

val pom = providers.xmlFile(layout.projectDirectory.file("pom.xml")).get()

// GPathResult-style chained navigation
val groupId = pom["dependencies"]?.get("dependency")?.get("groupId")?.stringValue
```

- `operator fun XmlElement.get(name: String): XmlElement?` — navigates to the first child element
  with the given name; returns `null` if no such child exists
- `operator fun XmlElement.get(index: Int): XmlElement?` — navigates to the child element at the
  given position; returns `null` if the index is out of bounds

## Installation

```kotlin
dependencies {
    implementation("com.kelvsyc.gradle:xml-extensions")
}
```
