package com.kelvsyc.gradle.jdbc

import com.kelvsyc.gradle.clients.CredentialReference
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.gradle.testfixtures.ProjectBuilder
import java.sql.Connection

class AbstractJdbcWorkActionSpec : FunSpec({
    class Recorded {
        var connection: Connection? = null
    }

    fun action(
        url: String,
        recorded: Recorded = Recorded(),
        configure: AbstractJdbcWorkAction.Parameters.() -> Unit = {},
        body: (Connection) -> Unit = {}
    ): AbstractJdbcWorkAction<AbstractJdbcWorkAction.Parameters> {
        val project = ProjectBuilder.builder().build()
        val params = project.objects.newInstance(AbstractJdbcWorkAction.Parameters::class.java)
        params.driverClasspath.from(TestH2.classpath)
        params.url.set(url)
        params.configure()
        return object : AbstractJdbcWorkAction<AbstractJdbcWorkAction.Parameters>() {
            override fun getParameters() = params
            override fun execute(connection: Connection) {
                recorded.connection = connection
                body(connection)
            }
        }
    }

    test("hands an open H2 connection to execute") {
        val recorded = Recorded()
        action("jdbc:h2:mem:wa1", recorded) { c ->
            c.createStatement().executeQuery("select 1").next().shouldBeTrue()
        }.execute()
        requireNotNull(recorded.connection).isClosed.shouldBeTrue()
    }

    test("closes the connection when execute throws") {
        val recorded = Recorded()
        shouldThrow<IllegalStateException> {
            action("jdbc:h2:mem:wa2", recorded) { error("boom") }.execute()
        }
        requireNotNull(recorded.connection).isClosed.shouldBeTrue()
    }

    test("passes user and the resolved password") {
        System.setProperty("jdbc.test.pw", "secret")
        try {
            var userName: String? = null
            action("jdbc:h2:mem:wa3", configure = {
                user.set("sa")
                passwordRef.set(CredentialReference.SystemProperty("jdbc.test.pw"))
            }) { c -> userName = c.metaData.userName }.execute()
            userName shouldBe "SA"
        } finally {
            System.clearProperty("jdbc.test.pw")
        }
    }

    test("fails with the credential error when the password reference is unset") {
        val e = shouldThrow<IllegalStateException> {
            action("jdbc:h2:mem:wa4", configure = {
                passwordRef.set(CredentialReference.EnvironmentVariable("JDBC_TEST_SURELY_UNSET"))
            }).execute()
        }
        e.message shouldContain "Credential not set"
    }

    test("rejects user and password connection properties") {
        val recorded = Recorded()
        val e = shouldThrow<IllegalArgumentException> {
            action("jdbc:h2:mem:wa5", recorded, configure = {
                connectionProperties.put("PASSWORD", "x")
            }).execute()
        }
        e.message shouldContain "passwordRef"
        recorded.connection.shouldBeNull()
    }

    test("passes connection properties to the driver") {
        var mode: String? = null
        action("jdbc:h2:mem:wa6", configure = { connectionProperties.put("MODE", "PostgreSQL") }) { c ->
            val rs = c.createStatement()
                .executeQuery("select setting_value from information_schema.settings where setting_name = 'MODE'")
            rs.next()
            mode = rs.getString(1)
        }.execute()
        mode shouldBe "PostgreSQL"
    }
})
