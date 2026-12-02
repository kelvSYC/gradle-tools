package com.kelvsyc.gradle.jdbc

import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import org.gradle.testkit.runner.BuildResult
import java.io.File

private const val STORED = "Configuration cache entry stored"
private const val REUSED = "Configuration cache entry reused"

private val h2Literal: String =
    System.getProperty("jdbc.test.h2Classpath").split(File.pathSeparator).filter { it.isNotEmpty() }
        .joinToString(", ") { "\"" + it.replace("\\", "/") + "\"" }

/** A build applying the plugin with H2 as its driver, `dbUrl` pointing at [db], and [body]. */
private fun project(name: String, db: File, body: String): File {
    val dir = IntegrationTestSupport.newProjectDir("jdbc-vs-$name")
    File(dir, "settings.gradle.kts").writeText("")
    File(dir, "build.gradle.kts").writeText(
        IntegrationTestSupport.buildscriptBlock() + "\n\n" + """
            import com.kelvsyc.gradle.jdbc.JdbcExtension
            import com.kelvsyc.gradle.jdbc.JdbcQuery
            import com.kelvsyc.gradle.jdbc.RunSqlScripts
            import com.kelvsyc.gradle.jdbc.fixtures.PrintValue
            import com.kelvsyc.gradle.jdbc.fixtures.WriteQueryValue

            apply(plugin = "com.kelvsyc.gradle.jdbc")

            dependencies { "jdbcDriver"(files($h2Literal)) }

            val jdbc = the<JdbcExtension>()
            val dbUrl = "jdbc:h2:file:${db.absolutePath.replace("\\", "/")}"
        """.trimIndent() + "\n\n" + body.trimIndent() + "\n"
    )
    return dir
}

/** A separate build that sets `kv.version` in [db] to a value, so that the build under test never has to. */
private class Seeder(db: File) {
    private val dir = project(
        "seed",
        db,
        """
        tasks.register<RunSqlScripts>("setValue") {
            url.set(dbUrl)
            scripts.from("value.sql")
            delimiter.set("/")
        }
        """
    )

    fun set(value: String) {
        File(dir, "value.sql").writeText(
            "create table if not exists kv (k varchar(20) primary key, v varchar(20))\n/\n" +
                "merge into kv key (k) values ('version', '$value')\n"
        )
        IntegrationTestSupport.run(dir, "setValue")
    }
}

private fun cc(dir: File, vararg args: String): BuildResult =
    IntegrationTestSupport.run(dir, *args, "--configuration-cache")

private const val VERSION_QUERY = """
    jdbc.query {
        url.set(dbUrl)
        query.set("select v from kv where k = ?")
        parameters.add("version")
    }
"""

class JdbcValueSourceConfigurationCacheSpec : FunSpec({
    test("lazy: the task sees a changed value while the cache is reused") {
        val db = tempdir().resolve("db")
        val seeder = Seeder(db)
        val dir = project(
            "lazy",
            db,
            """
            val version = $VERSION_QUERY.map { it.first()["V"]!! }
            tasks.register<PrintValue>("print") { value.set(version) }
            """
        )
        seeder.set("1.0")
        cc(dir, "print").output.let {
            it shouldContain STORED
            it shouldContain "VALUE=1.0"
        }
        seeder.set("2.0")
        cc(dir, "print").output.let {
            it shouldContain REUSED
            it shouldContain "VALUE=2.0"
        }
    }

    test("eager: an unchanged value reuses the cache") {
        val db = tempdir().resolve("db")
        val seeder = Seeder(db)
        val dir = project(
            "eager-same",
            db,
            """
            val version = $VERSION_QUERY.get().first()["V"]!!
            tasks.register<PrintValue>("print") { value.set(version) }
            """
        )
        seeder.set("1.0")
        cc(dir, "print").output shouldContain STORED
        cc(dir, "print").output.let {
            it shouldContain REUSED
            it shouldContain "VALUE=1.0"
        }
    }

    test("eager: a changed value invalidates the cache") {
        val db = tempdir().resolve("db")
        val seeder = Seeder(db)
        val dir = project(
            "eager-changed",
            db,
            """
            val version = $VERSION_QUERY.get().first()["V"]!!
            tasks.register<PrintValue>("print") { value.set(version) }
            """
        )
        seeder.set("1.0")
        cc(dir, "print").output shouldContain "VALUE=1.0"
        seeder.set("2.0")
        cc(dir, "print").output.let {
            it shouldNotContain REUSED
            it shouldContain "VALUE=2.0"
        }
    }

    test("providers.of with manual wiring works") {
        val dir = project(
            "providers-of",
            tempdir().resolve("db"),
            """
            val rows = providers.of(JdbcQuery::class) {
                parameters {
                    driverClasspath.from(configurations.named("jdbcDriverClasspath"))
                    url.set(dbUrl)
                    query.set("select 3 as n")
                }
            }
            tasks.register<PrintValue>("print") { value.set(rows.map { it.first()["N"]!! }) }
            """
        )
        cc(dir, "print").output shouldContain "VALUE=3"
    }

    test("exit recipe: refresh works on a fresh checkout and picks up a changed value") {
        val db = tempdir().resolve("db")
        val seeder = Seeder(db)
        // The README's "Moving off configuration-time reads" recipe, with this repository's fixture as the refresh task.
        val dir = project(
            "exit-recipe",
            db,
            """
            tasks.register<WriteQueryValue>("refreshReleaseVersion") {
                url.set(dbUrl)
                query.set("select v from kv where k = 'version'")
                outputFile.set(layout.projectDirectory.file("release-version.txt"))
                outputs.upToDateWhen { false } // the value is in the database, which Gradle cannot see
            }

            // A default until the file exists, so that the build (and refreshReleaseVersion itself) still configures.
            val releaseVersion = providers.fileContents(layout.projectDirectory.file("release-version.txt")).asText
                .map { it.trim() }
                .orElse("unknown")

            // Read at the top level, as a value that shapes the build would be.
            val version = releaseVersion.get()
            tasks.register<PrintValue>("print") { value.set(version) }
            """
        )
        cc(dir, "print").output shouldContain "VALUE=unknown"
        seeder.set("1.0")
        cc(dir, "refreshReleaseVersion")
        cc(dir, "print").output shouldContain "VALUE=1.0"
        seeder.set("2.0")
        cc(dir, "refreshReleaseVersion")
        cc(dir, "print").output shouldContain "VALUE=2.0"
    }
})
