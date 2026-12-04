package com.kelvsyc.gradle.karakum

import com.kelvsyc.gradle.karakum.actions.RunKarakumAction
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import org.gradle.kotlin.dsl.newInstance
import org.gradle.kotlin.dsl.register
import org.gradle.testfixtures.ProjectBuilder

class KarakumTaskSpec : FunSpec() {
    init {
        context("KarakumTask - property configuration") {
            test("karakumCommand can be set and retrieved") {
                val project = ProjectBuilder.builder().build()
                val task = project.tasks.register<KarakumTask>("gen").get()

                task.karakumCommand.set(listOf("npx", "karakum@1.0.0"))

                task.karakumCommand.get() shouldBe listOf("npx", "karakum@1.0.0")
            }

            test("outputDirectory can be set and retrieved") {
                val project = ProjectBuilder.builder().build()
                val task = project.tasks.register<KarakumTask>("gen").get()
                val dir = project.layout.buildDirectory.dir("generated/karakum").get()

                task.outputDirectory.set(dir)

                task.outputDirectory.get() shouldBe dir
            }

            test("configFile is absent by default") {
                val project = ProjectBuilder.builder().build()
                val task = project.tasks.register<KarakumTask>("gen").get()

                task.configFile.isPresent shouldBe false
            }

            test("configFile can be set and retrieved") {
                val project = ProjectBuilder.builder().build()
                val task = project.tasks.register<KarakumTask>("gen").get()
                val cfg = project.layout.projectDirectory.file("karakum.config.json")

                task.configFile.set(cfg)

                task.configFile.get() shouldBe cfg
            }
        }

        context("KarakumTask - worker wiring") {
            test("configure - direct mode passes the task's inputs, output and command, and no config file") {
                val project = ProjectBuilder.builder().build()
                val input = project.file("types/api.d.ts")
                val dir = project.layout.buildDirectory.dir("generated/karakum").get()
                val task = project.tasks.register<KarakumTask>("gen") {
                    karakumCommand.set(listOf("npx", "karakum@1.2.3"))
                    inputFiles.from(input)
                    outputDirectory.set(dir)
                }.get()

                val params = project.objects.newInstance<RunKarakumAction.Parameters>()
                task.configure(params)

                params.karakumCommand.get() shouldBe listOf("npx", "karakum@1.2.3")
                params.inputFiles.files shouldBe setOf(input)
                params.outputDirectory.get() shouldBe dir.asFile.absolutePath
                params.configFile.isPresent shouldBe false
            }

            test("configure - config mode passes the config file as an absolute path") {
                val project = ProjectBuilder.builder().build()
                val config = project.layout.projectDirectory.file("karakum.config.json")
                val dir = project.layout.buildDirectory.dir("generated/karakum").get()
                val task = project.tasks.register<KarakumTask>("gen") {
                    configFile.set(config)
                    outputDirectory.set(dir)
                }.get()

                val params = project.objects.newInstance<RunKarakumAction.Parameters>()
                task.configure(params)

                params.configFile.get() shouldBe config.asFile.absolutePath
                params.outputDirectory.get() shouldBe dir.asFile.absolutePath
            }
        }
    }
}
