package com.kelvsyc.gradle.jdbc

import com.kelvsyc.gradle.jdbc.internal.IsolatedJdbcConnector
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.datatest.withData
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.gradle.testfixtures.ProjectBuilder
import java.lang.reflect.Modifier
import java.math.BigDecimal
import java.sql.Connection
import java.time.LocalDate
import java.util.Properties

class JdbcQuerySpec : FunSpec({
    // A file database: each isolated connector loads its own H2, so an in-memory database would not be shared.
    fun newUrl() = "jdbc:h2:file:${tempdir().resolve("db").absolutePath}"

    fun <T> withConnection(url: String, block: (Connection) -> T): T =
        IsolatedJdbcConnector(TestH2.classpath).use { it.connect(url, Properties()).use(block) }

    fun seed(url: String, vararg statements: String) = withConnection(url) { conn ->
        statements.forEach { sql -> conn.createStatement().use { it.execute(sql) } }
    }

    fun query(url: String, sql: String, vararg params: Any): List<Map<String, String?>>? {
        val p = ProjectBuilder.builder().build().objects.newInstance(JdbcQuery.Parameters::class.java)
        p.driverClasspath.from(TestH2.classpath)
        p.url.set(url)
        p.query.set(sql)
        params.forEach { p.parameters.add(it) }
        return object : JdbcQuery() {
            override fun getParameters() = p
        }.obtain()
    }

    test("returns rows in order as column-to-string maps") {
        val url = newUrl()
        seed(url, "create table t (id int, name varchar(10))", "insert into t values (1, 'a'), (2, 'b')")
        query(url, "select id, name from t order by id") shouldBe
            listOf(mapOf("ID" to "1", "NAME" to "a"), mapOf("ID" to "2", "NAME" to "b"))
    }

    test("keys rows by column label as the driver reports it") {
        val url = newUrl()
        seed(url, "create table t (id int, name varchar(10))", "insert into t values (1, 'a')")
        requireNotNull(query(url, "select name as \"version\" from t where id = 1")).single().keys shouldBe setOf("version")
        requireNotNull(query(url, "select name as v from t")).single().keys shouldBe setOf("V")
    }

    test("keeps SQL NULL as null") {
        val url = newUrl()
        seed(url, "create table t (name varchar(10))", "insert into t values (null)")
        query(url, "select name from t") shouldBe listOf(mapOf("NAME" to null))
    }

    test("returns an empty list for no rows") {
        val url = newUrl()
        seed(url, "create table t (name varchar(10))")
        requireNotNull(query(url, "select name from t")).shouldBeEmpty()
    }

    context("binds each accepted parameter type") {
        withData(
            nameFn = { (value, type) -> "${value::class.simpleName} against $type" },
            "a" to "varchar(10)",
            1 to "int",
            3_000_000_000L to "bigint",
            1.toShort() to "smallint",
            1.toByte() to "tinyint",
            1.5 to "double precision",
            1.5f to "real",
            BigDecimal("1.50") to "decimal(5,2)",
            true to "boolean",
        ) { (value, type) ->
            val url = newUrl()
            seed(url, "create table t (c $type)")
            withConnection(url) { conn ->
                conn.prepareStatement("insert into t values (?)").use { it.setObject(1, value); it.executeUpdate() }
            }
            requireNotNull(query(url, "select c from t where c = ?", value)) shouldHaveSize 1
        }
    }

    test("rejects an unsupported parameter type before connecting") {
        val e = shouldThrow<IllegalArgumentException> { query("jdbc:nosuch:x", "select 1", LocalDate.now()) }
        e.message shouldContain "parameters[0]"
        e.message shouldContain "LocalDate"
    }

    test("rejects duplicate column labels") {
        val e = shouldThrow<IllegalStateException> { query(newUrl(), "select 1 as a, 2 as a") }
        e.message shouldContain "A"
    }

    test("cannot be customised by overriding validate or obtain") {
        Modifier.isFinal(JdbcQuery::class.java.getDeclaredMethod("validate").modifiers) shouldBe true
        Modifier.isFinal(JdbcQuery::class.java.getDeclaredMethod("obtain", Connection::class.java).modifiers) shouldBe true
    }
})
