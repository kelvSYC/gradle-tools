# jdbc

Run your own SQL from Gradle tasks. The plugin loads JDBC drivers from a dependency configuration in an isolated class
loader and hands your code a `java.sql.Connection`, with no driver on the build script classpath, no class loader hacks
and full configuration cache support. `RunSqlScripts` runs `.sql` files; `AbstractJdbcWorkAction` and
`AbstractJdbcTask` are the bases for your own JDBC tasks. `jdbc.query { }` reads values from a database into the
build, lazily (see [Reading values into the build](#reading-values-into-the-build)).

It fixes driver loading and nothing else that JDBC already does: there is no connection pool, no migration history and
no query API (see [What this is not](#what-this-is-not)).

## Supported Gradle versions

Gradle 8.14 and later, running on JDK 21 or newer. Drivers must be JDBC 4 (every driver since Java 6 is).

## Applying the plugin and adding a driver

```kotlin
plugins {
    id("com.kelvsyc.gradle.jdbc")
}

dependencies {
    jdbcDriver("org.postgresql:postgresql:42.7.4")
}
```

The plugin creates the `jdbcDriver` dependency scope, where drivers are declared, and the resolvable
`jdbcDriverClasspath` configuration, which it adds to `driverClasspath` of every JDBC task. Repositories come from the
project's own `repositories { }`. A task that needs a different set of drivers replaces the default:
`driverClasspath.setFrom(configurations.named("otherDrivers"))`.

### Why drivers need this

`java.sql.DriverManager` only hands out drivers whose class its caller's class loader can see, which in Gradle's
layered class loaders is rarely the one holding the driver. Build scripts used to work around that by adding the driver
jar to the system class loader (`ClassLoader.systemClassLoader.addURL(...)`, broken since Java 9), to
`buildscript.classLoader` or to `GroovyObject.class.classLoader`. This plugin does not use `DriverManager`: each action
loads the drivers in a class loader of its own, finds them through `META-INF/services/java.sql.Driver` and connects to
the one that accepts the URL. Each run cleans up after itself; see
[Memory in long-lived daemons](#memory-in-long-lived-daemons).

## Connection settings

Every JDBC task, and the parameters of every JDBC action, have:

| Property | Type | Notes |
|---|---|---|
| `driverClasspath` | `ConfigurableFileCollection` | The driver and anything it needs; defaults to `jdbcDriverClasspath` |
| `url` | `Property<String>` | The JDBC URL |
| `user` | `Property<String>` | Optional |
| `passwordRef` | `Property<CredentialReference>` | Optional; read when the task runs (see below) |
| `connectionProperties` | `MapProperty<String, String>` | Optional further driver properties; `user` and `password` keys are rejected |

### Credentials

`passwordRef` takes a `CredentialReference` from `clients-base`, which names where the password is, not the password:

```kotlin
passwordRef.set(CredentialReference.EnvironmentVariable("DB_PASSWORD"))
passwordRef.set(CredentialReference.SystemProperty("db.password")) // e.g. systemProp.db.password in gradle.properties
```

The password is read when the action runs, so it never enters the configuration cache, and a different password does
not invalidate the cache. Keep secrets out of the other settings:

- `CredentialReference.Literal("...")` set during configuration stores the password itself in the configuration cache
  in plaintext, and needs the `@StoredCredential` opt-in. Use it only for local, throwaway databases. For a password in a secret store or `gradle.properties`,
  use a lazy provider instead: `passwordRef.set(providers.gradleProperty("dbPassword").asCredentialReference())`.
- `url`, `user` and `connectionProperties` are task inputs: their values are stored in the configuration cache and
  are part of build cache keys. A password in the URL is stored with it. `connectionProperties` rejects the keys `user`
  and `password` (in any case) when the task runs, but cannot recognize other secret-bearing driver properties.

## Running scripts: `RunSqlScripts`

```kotlin
tasks.register<RunSqlScripts>("resetTestDatabase") {
    url = "jdbc:postgresql://localhost/test"
    user = "app"
    passwordRef = CredentialReference.EnvironmentVariable("DB_PASSWORD")
    scripts.from("db/reset.sql", "db/seed.sql")
    delimiter = "/"
}
```

| Property | Default | Notes |
|---|---|---|
| `scripts` | | Run in the collection's order |
| `delimiter` | none | A line consisting solely of it (ignoring case and surrounding whitespace) ends a statement |
| `autoCommit` | `true` | `true`: each statement commits as it runs. `false`: each file is one transaction, rolled back if a statement fails |
| `encoding` | `UTF-8` | The scripts' character encoding |

Without `delimiter`, each file is sent to the driver as one statement: fine for drivers that accept several statements
in one call (H2, MySQL with `allowMultiQueries=true`, PostgreSQL), not for others. With it, `select 1 / 2` stays one
statement and only a line holding just `/` splits. SQL is never parsed, so semicolons, `$$`-quoted bodies and PL/SQL
blocks are not understood: write one statement per delimited block, or use Flyway or Liquibase. Statements made only of
blank lines and `--` comment lines are skipped, since several databases reject an empty query, and a leading UTF-8
byte order mark is removed. `autoCommit = true` is the default because DDL is not transactional on several databases
(MySQL, Oracle).

A failing statement fails the task with `SqlScriptException`, naming the file, the statement's position and its first
line. The task declares no outputs, so it runs every time, and it is never cached.

## Your own JDBC tasks

Extend `AbstractJdbcWorkAction` for the work and `AbstractJdbcTask` for the task. The action receives an open
connection that is closed when `execute` returns or throws; do not keep it, or anything obtained from it, beyond the
call.

```kotlin
abstract class CountBooksAction : AbstractJdbcWorkAction<CountBooksAction.Parameters>() {
    interface Parameters : AbstractJdbcWorkAction.Parameters {
        val author: Property<String>
        val outputFile: RegularFileProperty
    }

    override fun execute(connection: Connection) {
        connection.prepareStatement("select count(*) from books where author = ?").use { statement ->
            statement.setString(1, parameters.author.get())
            statement.executeQuery().use { rows ->
                rows.next()
                parameters.outputFile.get().asFile.writeText(rows.getInt(1).toString())
            }
        }
    }
}

abstract class CountBooks : AbstractJdbcTask() {
    @get:Input
    abstract val author: Property<String>

    @get:OutputFile
    abstract val outputFile: RegularFileProperty

    init {
        outputs.upToDateWhen { false } // the count depends on the database
    }

    @TaskAction
    fun count() {
        workerExecutor.noIsolation().submit(CountBooksAction::class.java) {
            connectionFrom(this@CountBooks)
            author.set(this@CountBooks.author)
            outputFile.set(this@CountBooks.outputFile)
        }
    }
}
```

`connectionFrom(task)` copies the connection settings into the action's parameters. `workerExecutor` is injected into
`AbstractJdbcTask` for subclasses. Any work queue works: the action isolates the driver itself, so the queue's
isolation mode only decides where it runs (`processIsolation()` runs it in a worker process, which reads
`passwordRef`'s environment variable or system property from its own environment), and the queue's classpath needs
nothing.

A task without outputs runs every time. A task with outputs, like `CountBooks`, is up to date when its inputs and
outputs are unchanged, but Gradle cannot see the database: if the outputs depend on its state, add
`outputs.upToDateWhen { false }` to the task's `init` block, as `CountBooks` does.

### Keep values out of the SQL text

Task properties often come from outside the build script (`-P` properties, environment variables, files), so treat
them as untrusted. Bind every value with a `?` placeholder and `setString`/`setInt`/`setObject`, as `CountBooksAction`
does; never build SQL with a string template such as `"... where author = '${author}'"`.

Placeholders cannot stand for identifiers (table and column names). When one must vary, check it against a fixed set
of the names the task supports, and only then put it into the SQL text:

```kotlin
val table = parameters.table.get()
require(table in setOf("books", "authors")) { "Unsupported table: $table" }
connection.prepareStatement("select count(*) from $table").use { /* ... */ }
```

Use the connection with plain JDBC or a library of your choice (Exposed, jOOQ, kotliquery): add the library to your
build logic's dependencies, as usual.

## Reading values into the build

Some builds take values from a database: a version, a list of tenants, feature flags. Read them lazily, so that the
query runs when a task needs the value, not while Gradle configures the build.

### The lazy way: `jdbc.query { }`

```kotlin
val releaseVersion = jdbc.query {
    url = "jdbc:postgresql://db/releases"
    user = "reader"
    passwordRef = CredentialReference.EnvironmentVariable("DB_PASSWORD")
    query = "select version from releases where name = ?"
    parameters.add("app")
}.map { rows -> rows.firstOrNull()?.get("version") ?: error("No release named app") }

tasks.named<Jar>("jar") {
    manifest.attributes("Release-Version" to releaseVersion)
}
```

`jdbc.query { }` returns a `Provider` of the query's rows: one map per row, from column label to the value as a string
(SQL `NULL` as `null`), and an empty list when there are no rows, so prefer `firstOrNull()` to `first()`. The
connection settings are those of [Connection settings](#connection-settings), with `jdbcDriverClasspath` already set
as the driver classpath. Wired into a task input like this, the query runs when the task runs, and the configuration
cache is reused from build to build.

- **Bind every value.** Write `?` in `query` and add the values to `parameters`, in order; never paste them into the
  query text. Accepted value types: `String`, `Int`, `Long`, `Short`, `Byte`, `Double`, `Float`, `BigDecimal` and
  `Boolean`; another type fails when the value is read, before connecting. Gradle does not accept `null` elements:
  write `is null` in the query.
- **Column labels are what the driver reports.** PostgreSQL reports unquoted identifiers in lower case (`version`);
  H2 and Oracle in upper case (`VERSION`). A quoted alias gives an exact label everywhere:
  `select version as "version" from releases`.
- **Two columns with the same label** fail the read; alias them apart.

### `providers.of(JdbcQuery::class)` and your own value sources

For uses that `jdbc.query { }` does not fit, use the value sources directly and wire the driver classpath yourself:
build logic where the plugin is on the classpath but not applied (`id("com.kelvsyc.gradle.jdbc") apply false`), a
driver set of your own instead of `jdbcDriver`, or a value type other than rows of strings (your own value source,
below):

```kotlin
val reportingDriver = configurations.dependencyScope("reportingDriver")
val reportingDriverClasspath = configurations.resolvable("reportingDriverClasspath") {
    extendsFrom(reportingDriver.get())
}
dependencies {
    "reportingDriver"("com.h2database:h2:2.5.252")
}

val rows = providers.of(JdbcQuery::class) {
    parameters {
        driverClasspath.from(reportingDriverClasspath)
        url = "jdbc:h2:file:/srv/reports/db"
        query = "select count(*) as n from releases"
    }
}
```

With the plugin applied, a different driver set can also go through `jdbc.query { }`: `driverClasspath.setFrom(...)`
inside the block replaces `jdbcDriverClasspath`.

To read another type, extend `AbstractJdbcValueSource<T, P>` and implement `obtain(connection: Connection): T?`. Check
your parameters in `validate()`, which runs before connecting. The same rules apply: bind values, and read lazily.

### Reading at configuration time

Calling `get()` on the provider during configuration (in a build script or a plugin's `apply`) works, but is not
recommended:

| Use of the provider | Query runs | Configuration cache |
|---|---|---|
| Wired into a task input | once, when the task is about to run (also for its up-to-date check) | reused |
| `get()` during configuration, value unchanged | once on every build, to check the cache | reused |
| `get()` during configuration, value changed | twice: the check, then again while the build is configured again | discarded and rebuilt |

Every build then depends on the database, including `./gradlew help` and builds that never use the value, and an
unreachable database fails them all. There is no caching of results to soften this: a cached value would hide a
changed one.

### Moving off configuration-time reads

When a value really must shape the build (which projects or tasks exist), take the query out of configuration: a task
writes the value to a file, run when the value should be refreshed, and configuration reads the file.

```kotlin
// A JDBC task of your own (see "Your own JDBC tasks") that writes the version to release-version.txt.
tasks.register<WriteReleaseVersion>("refreshReleaseVersion") {
    url = "jdbc:postgresql://db/releases"
    outputFile = layout.projectDirectory.file("release-version.txt")
    outputs.upToDateWhen { false } // the value is in the database, which Gradle cannot see
}

// A default until the file exists, so that the build, and refreshReleaseVersion itself, still configures.
val releaseVersion = providers.fileContents(layout.projectDirectory.file("release-version.txt")).asText
    .map { it.trim() }
    .orElse("unknown")
```

Run `./gradlew refreshReleaseVersion` when the value should change. Configuration then reads a file, which is cheap,
works offline, and invalidates the configuration cache exactly when the file changes. Commit the file, or produce it
in CI before the build, depending on whether the value belongs in version control.

Two details make the recipe work:

- **The refresh task must always run.** It has an output file, so without `outputs.upToDateWhen { false }` Gradle would
  consider it up to date while its settings and the file are unchanged, and skip the query, keeping the old value.
- **Configuration must not fail without the file.** Gradle configures the build before running any task, including
  `refreshReleaseVersion`, so an error when the file is missing would stop the one command that creates it. Use a
  default, and make the build logic that the value shapes handle it (skip, or fail only in the tasks that need the
  real value).

### Secrets

Do not read secrets this way. A value read during configuration is stored in the configuration cache, and a value wired
into a task input is stored in Gradle's task history; both are files on disk. `passwordRef` keeps the connection
password out of them, not the values the query returns. Read secrets inside a task action (see
[Your own JDBC tasks](#your-own-jdbc-tasks)) and pass them on without making them task inputs.

## Memory in long-lived daemons

Every JDBC action and value source loads its drivers in a fresh class loader, so a Gradle daemon that runs many JDBC
tasks or reads loads the driver many times. A value read during configuration does so on every build, including
`./gradlew help`. A class loader is freed only once nothing global refers to it, and drivers leave such references
behind. When an action or value source finishes, the plugin removes the ones it knows of, with nothing for you to
configure:

- **`DriverManager` registrations.** Every JDBC 4 driver registers itself with `java.sql.DriverManager` when it is
  loaded, and `DriverManager` keeps it for the life of the JVM. The plugin deregisters every driver its class loader
  loaded.
- **MySQL Connector/J's cleanup thread.** Loading Connector/J (8.0 and later, and 5.1) starts its
  `mysql-cj-abandoned-connection-cleanup` thread, which would keep running. The plugin stops it. Each action and value
  source has its own copy of the driver, so this does not affect other tasks or builds.

Other drivers that start threads, keep `ThreadLocal`s on Gradle's worker threads or register JMX beans can still keep
one copy of themselves in memory per run. The symptom is a daemon whose memory grows over many runs, ending in
`OutOfMemoryError: Metaspace`. Stopping the daemon (`./gradlew --stop`) frees it. If a driver you use does this, please
report it, so that it can be handled like Connector/J. How the cleanup works is described in
[INTERNALS.md](INTERNALS.md).

## Migration recipes

### `groovy.sql.Sql` with a class loader hack

Before:

```groovy
configurations { driver }
dependencies { driver 'org.postgresql:postgresql:42.7.4' }

tasks.register('seed') {
    doLast {
        configurations.driver.each { ClassLoader.systemClassLoader.addURL(it.toURI().toURL()) }
        def sql = Sql.newInstance(url, user, password, 'org.postgresql.Driver')
        sql.execute("insert into ...")
    }
}
```

If the code is fixed SQL, `RunSqlScripts` replaces it. If it has logic (reading rows, branching on them), move it into
an `AbstractJdbcWorkAction`. To keep Groovy's `Sql` API, wrap the connection with kotlin-tools'
[`groovy-sql-extensions`](https://github.com/kelvSYC/kotlin-tools) (`com.kelvsyc.kotlin:groovy-sql-extensions`, 0.8.0
or later), which binds every query value as a parameter:

```kotlin
override fun execute(connection: Connection) {
    val db = SqlDatabase.borrowing(connection) // the connection stays owned by the action, which closes it
    db.rows { "select * from books where author = ${param(parameters.author.get())}" }
}
```

Gradle does not bundle `groovy-sql` (Gradle 9.9 ships Groovy 4.0.33 without it), so add `groovy-sql` to your build
logic's dependencies yourself, at the version of the Groovy line your Gradle runs, next to `groovy-sql-extensions`.
This keeps Groovy opt-in; nothing in this plugin needs it.

### `Class.forName` and `DriverManager` in build logic

Code that registers a driver with `Class.forName("...")` and calls `DriverManager.getConnection(...)` belongs in an
`AbstractJdbcWorkAction`: declare the driver in `jdbcDriver`, set the same URL and user on the task, and use the
connection the action receives.

### Ant `<sql>`

`<sql src="..." delimiter="/" delimitertype="row">`, and `<sql>` with one statement per file, map to `RunSqlScripts`,
with these differences:

- **Transactions.** Ant's `autocommit` defaults to `false`, running each source file in one transaction;
  `RunSqlScripts` defaults to `autoCommit = true`. Set `autoCommit = false` for Ant's behaviour.
- **Comments.** Ant (with the default `keepformat="false"`) drops lines starting with `--`, `//` or `REM`.
  `RunSqlScripts` drops only statements made entirely of `--` lines and sends other comment lines to the driver with
  the statement; `//` and `REM` lines are sent as they are.
- **Delimiter case.** Ant matches a row delimiter case-sensitively; `RunSqlScripts` ignores case.
- **Default delimiter.** Ant splits on `;` at the end of a line by default (`delimitertype="normal"`). `RunSqlScripts`
  has no such mode: without `delimiter`, each file is one statement.

Until a build can move, ant-bridge keeps an existing `<sql>` running; see its
[`<sql>` recipe](../ant-bridge/README.md#ant-sql).

## What this is not

- **A connection pool or shared connection.** Each action opens one connection and closes it.
- **A migration tool.** For versioned schema changes, use Flyway or Liquibase.
- **A query API.** Use plain JDBC, a query library, or `groovy-sql-extensions` over the connection.
- **A cache for configuration-time reads.** Values read during configuration are read again on every build; see
  [Reading at configuration time](#reading-at-configuration-time).
