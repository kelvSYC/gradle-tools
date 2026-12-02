package com.kelvsyc.gradle.ant.internal

import com.kelvsyc.gradle.ant.TestAnt
import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import kotlin.time.Duration.Companion.seconds

class AntRuntimeClassLoaderSpec : FunSpec({
    test("deregisters the JDBC drivers it loaded from DriverManager when closed") {
        val loader = AntRuntimeClassLoader(TestAnt.classpath + TestAnt.h2Classpath)
        Class.forName("org.h2.Driver", true, loader)
        loader.registeredDriverCount() shouldBeGreaterThan 0
        loader.close()
        loader.registeredDriverCount() shouldBe 0
    }

    test("stops MySQL Connector/J's cleanup thread when closed") {
        fun cleanupThreads() = Thread.getAllStackTraces().keys.filter {
            it.name == "mysql-cj-abandoned-connection-cleanup" && it.isAlive
        }
        val loader = AntRuntimeClassLoader(TestAnt.classpath + TestAnt.mysqlClasspath)
        Class.forName("com.mysql.cj.jdbc.Driver", true, loader)
        cleanupThreads().shouldNotBeEmpty()
        loader.close()
        eventually(5.seconds) { cleanupThreads().shouldBeEmpty() }
    }

    test("closing a loader that loaded no driver works") {
        val loader = AntRuntimeClassLoader(TestAnt.classpath)
        loader.close()
        loader.registeredDriverCount() shouldBe 0
    }
})
