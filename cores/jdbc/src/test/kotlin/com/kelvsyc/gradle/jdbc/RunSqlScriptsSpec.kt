package com.kelvsyc.gradle.jdbc

import com.kelvsyc.gradle.clients.CredentialReference
import com.kelvsyc.gradle.jdbc.actions.RunSqlScriptsAction
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import org.gradle.kotlin.dsl.newInstance
import org.gradle.kotlin.dsl.register
import org.gradle.testfixtures.ProjectBuilder
import java.io.File

class RunSqlScriptsSpec : FunSpec({
    test("configure - passes the task's own values to the worker parameters") {
        val project = ProjectBuilder.builder().build()
        val driver = File("driver.jar").absoluteFile
        val task = project.tasks.register<RunSqlScripts>("runSqlScripts") {
            driverClasspath.from(driver)
            url.set("jdbc:h2:mem:t")
            user.set("sa")
            passwordRef.set(CredentialReference.EnvironmentVariable("DB_PASSWORD"))
            connectionProperties.set(mapOf("MODE" to "PostgreSQL"))
            delimiter.set("/")
            autoCommit.set(false)
            encoding.set("ISO-8859-1")
        }.get()
        val first = project.layout.projectDirectory.file("1.sql")
        val second = project.layout.projectDirectory.file("2.sql")

        val params = project.objects.newInstance<RunSqlScriptsAction.Parameters>()
        task.configure(params, listOf(first, second))

        params.driverClasspath.files shouldBe setOf(driver)
        params.url.get() shouldBe "jdbc:h2:mem:t"
        params.user.get() shouldBe "sa"
        params.passwordRef.get() shouldBe CredentialReference.EnvironmentVariable("DB_PASSWORD")
        params.connectionProperties.get() shouldBe mapOf("MODE" to "PostgreSQL")
        params.scripts.get() shouldBe listOf(first, second)
        params.delimiter.get() shouldBe "/"
        params.autoCommit.get() shouldBe false
        params.encoding.get() shouldBe "ISO-8859-1"
    }

    test("configure - leaves the delimiter unset and keeps the defaults when the task has none") {
        val project = ProjectBuilder.builder().build()
        val task = project.tasks.register<RunSqlScripts>("runSqlScripts").get()

        val params = project.objects.newInstance<RunSqlScriptsAction.Parameters>()
        task.configure(params, emptyList())

        params.delimiter.isPresent shouldBe false
        params.scripts.get() shouldBe emptyList()
        params.autoCommit.get() shouldBe true
        params.encoding.get() shouldBe "UTF-8"
    }
})
