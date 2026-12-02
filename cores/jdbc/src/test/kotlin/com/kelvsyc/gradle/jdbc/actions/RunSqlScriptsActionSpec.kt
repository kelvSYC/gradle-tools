package com.kelvsyc.gradle.jdbc.actions

import com.kelvsyc.gradle.jdbc.SqlScriptException
import com.kelvsyc.gradle.jdbc.TestH2
import com.kelvsyc.gradle.jdbc.internal.IsolatedJdbcConnector
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.gradle.testfixtures.ProjectBuilder
import java.io.File
import java.nio.charset.Charset
import java.util.Properties

class RunSqlScriptsActionSpec : FunSpec({
    // A file database: each isolated connector loads its own H2, so an in-memory database would not be shared.
    fun newUrl() = "jdbc:h2:file:${tempdir().resolve("db").absolutePath}"

    fun run(url: String, files: List<File>, delimiter: String? = null, autoCommit: Boolean = true, encoding: String = "UTF-8") {
        val project = ProjectBuilder.builder().build()
        val params = project.objects.newInstance(RunSqlScriptsAction.Parameters::class.java)
        params.driverClasspath.from(TestH2.classpath)
        params.url.set(url)
        params.scripts.set(files.map { project.layout.projectDirectory.file(it.absolutePath) })
        params.delimiter.set(delimiter)
        params.autoCommit.set(autoCommit)
        params.encoding.set(encoding)
        object : RunSqlScriptsAction() {
            override fun getParameters() = params
        }.execute()
    }

    fun count(url: String, table: String): Int = IsolatedJdbcConnector(TestH2.classpath).use { c ->
        c.connect(url, Properties()).use { conn ->
            val rs = conn.createStatement().executeQuery("select count(*) from $table")
            rs.next()
            rs.getInt(1)
        }
    }

    fun script(name: String, text: String, charset: Charset = Charsets.UTF_8): File =
        tempdir().resolve(name).apply { writeText(text, charset) }

    test("runs files in order") {
        val url = newUrl()
        run(url, listOf(script("1.sql", "create table t (x int)"), script("2.sql", "insert into t values (1)")))
        count(url, "t") shouldBe 1
    }

    test("delimiter mode runs each statement") {
        val url = newUrl()
        run(url, listOf(script("a.sql", "create table t (x int)\n/\ninsert into t values (1)\n/\ninsert into t values (2)\n")), "/")
        count(url, "t") shouldBe 2
    }

    test("reports the failing file, statement and line") {
        val url = newUrl()
        val file = script("bad.sql", "create table t (x int)\n/\n\nnot sql at all\n")
        val e = shouldThrow<SqlScriptException> { run(url, listOf(file), "/") }
        e.statementIndex shouldBe 2
        e.startLine shouldBe 4
        e.message shouldContain "bad.sql"
    }

    test("autoCommit false rolls back the failing file") {
        val url = newUrl()
        run(url, listOf(script("ddl.sql", "create table t (x int)")))
        shouldThrow<SqlScriptException> {
            run(url, listOf(script("f.sql", "insert into t values (1)\n/\nnot sql\n")), "/", autoCommit = false)
        }
        count(url, "t") shouldBe 0
    }

    test("autoCommit true keeps statements before the failure") {
        val url = newUrl()
        run(url, listOf(script("ddl.sql", "create table t (x int)")))
        shouldThrow<SqlScriptException> {
            run(url, listOf(script("f.sql", "insert into t values (1)\n/\nnot sql\n")), "/")
        }
        count(url, "t") shouldBe 1
    }

    test("reads files with the given encoding") {
        val url = newUrl()
        run(url, listOf(script("ddl.sql", "create table t (x varchar(10))")))
        run(url, listOf(script("e.sql", "insert into t values ('é')", Charsets.ISO_8859_1)), encoding = "ISO-8859-1")
        val value = IsolatedJdbcConnector(TestH2.classpath).use { c ->
            c.connect(url, Properties()).use { conn ->
                val rs = conn.createStatement().executeQuery("select x from t")
                rs.next()
                rs.getString(1)
            }
        }
        value shouldBe "é"
    }
})
