package com.kelvsyc.gradle.jdbc

import com.kelvsyc.gradle.clients.CredentialReference
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import org.gradle.testfixtures.ProjectBuilder
import java.io.File

class AbstractJdbcTaskSpec : FunSpec({
    fun task(): RecordingJdbcTask =
        ProjectBuilder.builder().build().tasks.register("t", RecordingJdbcTask::class.java).get()

    test("copies every connection setting into the parameters") {
        val t = task()
        val driver = File("driver.jar").absoluteFile
        t.driverClasspath.from(driver)
        t.url.set("jdbc:h2:mem:t")
        t.user.set("sa")
        t.passwordRef.set(CredentialReference.EnvironmentVariable("DB_PASSWORD"))
        t.connectionProperties.put("MODE", "PostgreSQL")
        t.record()
        val p = requireNotNull(t.recorded)
        p.driverClasspath.files shouldBe setOf(driver)
        p.url.get() shouldBe "jdbc:h2:mem:t"
        p.user.get() shouldBe "sa"
        p.passwordRef.get() shouldBe CredentialReference.EnvironmentVariable("DB_PASSWORD")
        p.connectionProperties.get() shouldBe mapOf("MODE" to "PostgreSQL")
    }

    test("adds no up-to-date predicate, so a subclass with outputs decides itself") {
        val t = task()
        t.outputs.upToDateSpec.isSatisfiedBy(t) shouldBe true
    }

    test("passwordRef is not a task input") {
        val t = task()
        t.url.set("jdbc:h2:mem:t")
        t.passwordRef.set(CredentialReference.EnvironmentVariable("DB_PASSWORD"))
        t.inputs.properties.keys shouldNotContain "passwordRef"
    }
})
