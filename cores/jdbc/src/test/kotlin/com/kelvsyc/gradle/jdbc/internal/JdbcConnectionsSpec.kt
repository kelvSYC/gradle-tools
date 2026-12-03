package com.kelvsyc.gradle.jdbc.internal

import com.kelvsyc.gradle.jdbc.JdbcConnectionParameters
import com.kelvsyc.gradle.jdbc.TestH2
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.gradle.testfixtures.ProjectBuilder
import java.sql.Connection

class JdbcConnectionsSpec : FunSpec({
    fun settings(url: String): JdbcConnectionParameters {
        val p = ProjectBuilder.builder().build().objects.newInstance(JdbcConnectionParameters::class.java)
        p.driverClasspath.from(TestH2.classpath)
        p.url.set(url)
        return p
    }

    test("hands the block an open connection and returns its result") {
        JdbcConnections.withConnection(settings("jdbc:h2:mem:jc1")) { c ->
            val rs = c.createStatement().executeQuery("select 1")
            rs.next()
            rs.getInt(1)
        } shouldBe 1
    }

    test("closes the connection after the block") {
        var seen: Connection? = null
        JdbcConnections.withConnection(settings("jdbc:h2:mem:jc2")) { seen = it }
        requireNotNull(seen).isClosed.shouldBeTrue()
    }

    test("closes the connection when the block throws") {
        var seen: Connection? = null
        shouldThrow<IllegalStateException> {
            JdbcConnections.withConnection(settings("jdbc:h2:mem:jc3")) {
                seen = it
                error("boom")
            }
        }
        requireNotNull(seen).isClosed.shouldBeTrue()
    }

    test("rejects user and password connection properties") {
        val p = settings("jdbc:h2:mem:jc4")
        p.connectionProperties.put("User", "x")
        var ran = false
        val e = shouldThrow<IllegalArgumentException> { JdbcConnections.withConnection(p) { ran = true } }
        e.message shouldContain "passwordRef"
        ran.shouldBeFalse()
    }
})
