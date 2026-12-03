package com.kelvsyc.gradle.jdbc

import com.kelvsyc.gradle.clients.CredentialReference
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.gradle.testfixtures.ProjectBuilder
import java.sql.Connection

class AbstractJdbcValueSourceSpec : FunSpec({
    fun parameters(url: String): AbstractJdbcValueSource.Parameters {
        val p = ProjectBuilder.builder().build().objects.newInstance(AbstractJdbcValueSource.Parameters::class.java)
        p.driverClasspath.from(TestH2.classpath)
        p.url.set(url)
        return p
    }

    fun <T : Any> source(
        params: AbstractJdbcValueSource.Parameters,
        check: () -> Unit = {},
        body: (Connection) -> T?
    ): AbstractJdbcValueSource<T, AbstractJdbcValueSource.Parameters> =
        object : AbstractJdbcValueSource<T, AbstractJdbcValueSource.Parameters>() {
            override fun getParameters() = params
            override fun validate() = check()
            override fun obtain(connection: Connection): T? = body(connection)
        }

    test("obtains a value from an open connection") {
        source(parameters("jdbc:h2:mem:vs1")) { c ->
            val rs = c.createStatement().executeQuery("select 42")
            rs.next()
            rs.getInt(1)
        }.obtain() shouldBe 42
    }

    test("closes the connection after obtaining") {
        var seen: Connection? = null
        source(parameters("jdbc:h2:mem:vs2")) { seen = it; 1 }.obtain()
        requireNotNull(seen).isClosed.shouldBeTrue()
    }

    test("closes the connection when obtaining throws") {
        var seen: Connection? = null
        shouldThrow<IllegalStateException> {
            source<Int>(parameters("jdbc:h2:mem:vs3")) { seen = it; error("boom") }.obtain()
        }
        requireNotNull(seen).isClosed.shouldBeTrue()
    }

    test("resolves the password at obtain time") {
        val p = parameters("jdbc:h2:mem:vs4")
        p.user.set("sa")
        p.passwordRef.set(CredentialReference.SystemProperty("jdbc.test.vs.pw"))
        val vs = source(p) { it.metaData.userName }
        System.setProperty("jdbc.test.vs.pw", "secret")
        try {
            vs.obtain() shouldBe "SA"
        } finally {
            System.clearProperty("jdbc.test.vs.pw")
        }
    }

    test("returns null when obtain(connection) does") {
        source<String>(parameters("jdbc:h2:mem:vs5")) { null }.obtain().shouldBeNull()
    }

    test("validate runs before connecting") {
        shouldThrow<IllegalStateException> {
            source(parameters("jdbc:nosuch:x"), check = { error("invalid") }) { 1 }.obtain()
        }
    }
})
