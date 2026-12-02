package com.kelvsyc.gradle.plugins

import com.kelvsyc.gradle.jdbc.RecordingJdbcTask
import com.kelvsyc.gradle.jdbc.TestH2
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import org.gradle.api.Project
import org.gradle.testfixtures.ProjectBuilder
import java.io.File

class JdbcPluginSpec : FunSpec({
    fun project(): Project = ProjectBuilder.builder().build().also {
        it.pluginManager.apply("com.kelvsyc.gradle.jdbc")
    }

    test("creates the driver configurations") {
        val p = project()
        val scope = p.configurations.getByName("jdbcDriver")
        val classpath = p.configurations.getByName("jdbcDriverClasspath")
        scope.isCanBeResolved shouldBe false
        scope.isCanBeConsumed shouldBe false
        classpath.isCanBeResolved shouldBe true
        classpath.isCanBeConsumed shouldBe false
        classpath.extendsFrom shouldContain scope
    }

    test("wires the driver classpath into JDBC tasks") {
        val p = project()
        p.dependencies.add("jdbcDriver", p.files(TestH2.classpath))
        val t = p.tasks.register("t", RecordingJdbcTask::class.java).get()
        t.driverClasspath.files shouldBe TestH2.classpath.toSet()
    }

    test("setFrom replaces the default") {
        val p = project()
        p.dependencies.add("jdbcDriver", p.files(TestH2.classpath))
        val other = File("other.jar").absoluteFile
        val t = p.tasks.register("t", RecordingJdbcTask::class.java).get()
        t.driverClasspath.setFrom(other)
        t.driverClasspath.files shouldBe setOf(other)
    }
})
