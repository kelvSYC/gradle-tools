package com.kelvsyc.gradle.jdbc.internal

import com.kelvsyc.gradle.jdbc.JdbcDriverNotFoundException
import com.kelvsyc.gradle.jdbc.TestH2
import com.kelvsyc.gradle.jdbc.TestMySql
import io.kotest.assertions.nondeterministic.eventually
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import java.io.File
import java.sql.DriverManager
import java.sql.SQLException
import java.util.Properties
import java.util.jar.JarEntry
import java.util.jar.JarOutputStream
import kotlin.time.Duration.Companion.seconds

class IsolatedJdbcConnectorSpec : FunSpec({
    fun rejectingDriverJar(): File {
        val jar = tempdir().resolve("rejecting.jar")
        val className = RejectingDriver::class.java.name
        val classFile = className.replace('.', '/') + ".class"
        val bytes = requireNotNull(RejectingDriver::class.java.classLoader.getResourceAsStream(classFile)).use { it.readBytes() }
        JarOutputStream(jar.outputStream()).use { out ->
            out.putNextEntry(JarEntry(classFile))
            out.write(bytes)
            out.putNextEntry(JarEntry("META-INF/services/java.sql.Driver"))
            out.write("$className\n".toByteArray())
        }
        return jar
    }

    test("connects to H2 from an isolated classpath") {
        IsolatedJdbcConnector(TestH2.classpath).use { c ->
            c.connect("jdbc:h2:mem:a", Properties()).use {
                it.createStatement().executeQuery("select 1").next() shouldBe true
            }
        }
    }

    test("the test JVM's DriverManager cannot see H2") {
        shouldThrow<SQLException> { DriverManager.getConnection("jdbc:h2:mem:b") }
    }

    test("no driver accepting the URL") {
        val e = shouldThrow<JdbcDriverNotFoundException> {
            IsolatedJdbcConnector(TestH2.classpath).use { it.connect("jdbc:nosuch://x", Properties()) }
        }
        e.message shouldContain "jdbc:nosuch"
        e.message shouldContain "JDBC 4"
        e.message shouldContain TestH2.classpath.first().name
    }

    test("picks the driver that accepts the URL when several are registered") {
        IsolatedJdbcConnector(listOf(rejectingDriverJar()) + TestH2.classpath).use { c ->
            c.connect("jdbc:h2:mem:d", Properties()).use { it.metaData.driverName shouldContain "H2" }
        }
    }

    test("deregisters the drivers it loaded from DriverManager when closed") {
        val connector = IsolatedJdbcConnector(TestH2.classpath)
        connector.connect("jdbc:h2:mem:e", Properties()).close()
        connector.registeredDriverCount() shouldBeGreaterThan 0
        connector.close()
        connector.registeredDriverCount() shouldBe 0
    }

    test("stops MySQL Connector/J's cleanup thread when closed") {
        fun cleanupThreads() = Thread.getAllStackTraces().keys.filter {
            it.name == "mysql-cj-abandoned-connection-cleanup" && it.isAlive
        }
        // Connector/J first: ServiceLoader loads it, which starts its thread, before reaching H2.
        val connector = IsolatedJdbcConnector(TestMySql.classpath + TestH2.classpath)
        connector.connect("jdbc:h2:mem:g", Properties()).close()
        cleanupThreads().shouldNotBeEmpty()
        connector.close()
        eventually(5.seconds) { cleanupThreads().shouldBeEmpty() }
    }
})
