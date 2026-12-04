package com.kelvsyc.gradle.artifactory

import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempfile
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.maps.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import org.gradle.kotlin.dsl.newInstance
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.registerIfAbsent
import org.gradle.testfixtures.ProjectBuilder

class AbstractBatchUploadToArtifactorySpec : FunSpec() {
    init {
        test("registerArtifact - single artifact") {
            val project = ProjectBuilder.builder().build()
            val file = tempfile()

            val task = project.tasks.register<AbstractBatchUploadToArtifactory>("myTask") {
                registerArtifact("artifact1") {
                    this.repository.set("my-repo")
                    this.path.set("my/path")
                    this.inputFile.set(file)
                }
            }

            val artifacts = task.get().artifacts.get()
            artifacts shouldHaveSize 1
            artifacts["artifact1"]!!.repository.get() shouldBe "my-repo"
            artifacts["artifact1"]!!.path.get() shouldBe "my/path"
        }

        test("registerArtifact - multiple artifacts") {
            val project = ProjectBuilder.builder().build()
            val file1 = tempfile()
            val file2 = tempfile()

            val task = project.tasks.register<AbstractBatchUploadToArtifactory>("myTask") {
                registerArtifact("first") {
                    this.repository.set("repo-a")
                    this.path.set("path/a")
                    this.inputFile.set(file1)
                }
                registerArtifact("second") {
                    this.repository.set("repo-b")
                    this.path.set("path/b")
                    this.inputFile.set(file2)
                }
            }

            val artifacts = task.get().artifacts.get()
            artifacts shouldHaveSize 2
            artifacts.keys shouldContainExactly setOf("first", "second")
        }

        test("inputFiles - maps artifact names to input file locations") {
            val project = ProjectBuilder.builder().build()
            val file = tempfile()

            val task = project.tasks.register<AbstractBatchUploadToArtifactory>("myTask") {
                registerArtifact("artifact1") {
                    this.repository.set("my-repo")
                    this.path.set("my/path")
                    this.inputFile.set(file)
                }
            }

            val inputFiles = task.get().inputFiles.get()
            inputFiles shouldHaveSize 1
            inputFiles["artifact1"]!!.asFile.name shouldBe file.name
        }

        test("configure - passes the task's service and the artifact's values to the worker parameters") {
            val project = ProjectBuilder.builder().build()
            val service = project.gradle.sharedServices.registerIfAbsent(
                "artifactory",
                MockArtifactoryClientBuildService::class,
            ) {}
            val file = tempfile()

            val task = project.tasks.register<AbstractBatchUploadToArtifactory>("myTask") {
                this.service.set(service)
                registerArtifact("artifact1") {
                    this.repository.set("my-repo")
                    this.path.set("my/path")
                    this.inputFile.set(file)
                }
            }.get()

            val params = project.objects.newInstance<UploadArtifactAction.Parameters>()
            task.configure(params, task.artifacts.get().getValue("artifact1"))

            params.service.get() shouldBeSameInstanceAs service.get()
            params.repository.get() shouldBe "my-repo"
            params.path.get() shouldBe "my/path"
            params.inputFile.get().asFile shouldBe file
        }
    }
}
