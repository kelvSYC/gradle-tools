package com.kelvsyc.gradle.ant

import com.kelvsyc.gradle.ant.internal.AntTargetAction
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import org.gradle.kotlin.dsl.newInstance
import org.gradle.kotlin.dsl.register
import org.gradle.testfixtures.ProjectBuilder

class AntImportedTargetSpec : FunSpec({
    test("configure - sends the top-level build files, not every input file") {
        val project = ProjectBuilder.builder().build()
        val topLevel = project.file("build.xml")
        val imported = project.file("common.xml")
        val upstream = project.file("upstream.properties")
        val ant = project.file("ant.jar")
        val task = project.tasks.register<AntImportedTarget>("ant") {
            target.set("compile")
            buildFiles.from(topLevel, imported)
            topLevelBuildFiles.set(listOf(topLevel))
            baseDirectories.set(listOf(project.projectDir.absolutePath))
            seeds.set(mapOf("version" to "1.0"))
            upstreamExports.set(listOf(project.layout.projectDirectory.file("upstream.properties")))
            antClasspath.from(ant)
        }.get()

        val params = project.objects.newInstance(AntTargetAction.Parameters::class.java)
        task.configure(params)

        params.buildFiles.get() shouldBe listOf(topLevel)
        params.baseDirectories.get() shouldBe listOf(project.projectDir.absolutePath)
        params.seeds.get() shouldBe mapOf("version" to "1.0")
        params.upstreamExports.get().map { it.asFile } shouldBe listOf(upstream)
        params.target.get() shouldBe "compile"
        params.antClasspath.files shouldBe setOf(ant)
    }

    test("configure - the export file is the task's default export file") {
        val project = ProjectBuilder.builder().build()
        val task = project.tasks.register<AntImportedTarget>("ant").get()

        val params = project.objects.newInstance(AntTargetAction.Parameters::class.java)
        task.configure(params)

        params.exportFile.get().asFile shouldBe
            project.layout.buildDirectory.file("ant-bridge/import/ant.properties").get().asFile
    }
})
