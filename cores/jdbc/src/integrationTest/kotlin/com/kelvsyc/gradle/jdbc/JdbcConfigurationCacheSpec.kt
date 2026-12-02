package com.kelvsyc.gradle.jdbc

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.gradle.testkit.runner.BuildResult
import java.io.File

private const val STORED = "Configuration cache entry stored"
private const val REUSED = "Configuration cache entry reused"

private val h2Literal: String =
    System.getProperty("jdbc.test.h2Classpath").split(File.pathSeparator).filter { it.isNotEmpty() }
        .joinToString(", ") { "\"" + it.replace("\\", "/") + "\"" }

private fun project(name: String, body: String): File {
    val dir = IntegrationTestSupport.newProjectDir("jdbc-$name")
    File(dir, "settings.gradle.kts").writeText("")
    File(dir, "build.gradle.kts").writeText(
        IntegrationTestSupport.buildscriptBlock() + "\n\n" + """
            import com.kelvsyc.gradle.clients.CredentialReference
            import com.kelvsyc.gradle.jdbc.RunSqlScripts
            import com.kelvsyc.gradle.jdbc.fixtures.CountRows

            apply(plugin = "com.kelvsyc.gradle.jdbc")

            dependencies { "jdbcDriver"(files($h2Literal)) }
        """.trimIndent() + "\n\n" + body.trimIndent() + "\n"
    )
    return dir
}

private fun cc(dir: File, vararg args: String, environment: Map<String, String> = emptyMap()): BuildResult =
    IntegrationTestSupport.run(dir, *args, "--configuration-cache", environment = environment)

private const val SEED_AND_COUNT = """
    val dbUrl = "jdbc:h2:file:" + layout.projectDirectory.file("build/db").asFile.absolutePath.replace("\\", "/")
    val seed = tasks.register<RunSqlScripts>("seed") {
        url.set(dbUrl)
        scripts.from("seed.sql")
        delimiter.set("/")
    }
    tasks.register<CountRows>("count") {
        url.set(dbUrl)
        table.set("t")
        outputFile.set(layout.buildDirectory.file("count.txt"))
        mustRunAfter(seed)
    }
"""

class JdbcConfigurationCacheSpec : FunSpec({
    test("RunSqlScripts stores and reuses the configuration cache") {
        val dir = project("scripts", SEED_AND_COUNT)
        File(dir, "seed.sql").writeText("create table if not exists t (x int)\n/\ninsert into t values (1)\n")
        cc(dir, "seed", "count").output shouldContain STORED
        File(dir, "build/count.txt").readText() shouldBe "1"
        cc(dir, "seed", "count").output shouldContain REUSED
        File(dir, "build/count.txt").readText() shouldBe "2"
    }

    test("the password is read at execution") {
        val dir = project(
            "password",
            """
            tasks.register<RunSqlScripts>("probe") {
                url.set("jdbc:h2:mem:probe")
                user.set("sa")
                passwordRef.set(CredentialReference.EnvironmentVariable("JDBC_IT_PASSWORD"))
                scripts.from("probe.sql")
            }
            """
        )
        File(dir, "probe.sql").writeText("select 1")
        cc(dir, "probe", environment = mapOf("JDBC_IT_PASSWORD" to "one")).output shouldContain STORED
        cc(dir, "probe", environment = mapOf("JDBC_IT_PASSWORD" to "two")).output shouldContain REUSED
        val failed = IntegrationTestSupport.runFailing(dir, "probe", "--configuration-cache")
        failed.output shouldContain REUSED
        failed.output shouldContain "Credential not set"
    }

    test("a subclass of the bases works") {
        val dir = project("subclass", SEED_AND_COUNT)
        File(dir, "seed.sql").writeText("create table t (x int)\n/\ninsert into t values (1)\n")
        cc(dir, "seed", "count")
        File(dir, "build/count.txt").readText() shouldBe "1"
    }
})
