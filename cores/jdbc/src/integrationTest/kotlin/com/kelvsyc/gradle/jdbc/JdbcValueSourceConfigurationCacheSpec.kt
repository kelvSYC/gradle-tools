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
})
