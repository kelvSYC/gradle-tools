package com.kelvsyc.gradle.nexus

import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempfile
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import org.gradle.kotlin.dsl.newInstance
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.registerIfAbsent
import org.gradle.testfixtures.ProjectBuilder

class AbstractBatchUploadToNexusSpec : FunSpec() {
    init {
        test("configure - passes the task's service and the artifact's values to the worker parameters") {
            val project = ProjectBuilder.builder().build()
            val service = project.gradle.sharedServices.registerIfAbsent(
                "nexus",
                MockNexusClientBuildService::class,
            ) {}
            val file = tempfile()

            val task = project.tasks.register<AbstractBatchUploadToNexus>("myTask") {
                this.service.set(service)
                registerArtifact("artifact1") {
                    this.repository.set("raw-repo")
                    this.path.set("com/example/1.0/artifact-1.0.jar")
                    this.inputFile.set(file)
                }
            }.get()

            val params = project.objects.newInstance<UploadArtifactAction.Parameters>()
            task.configure(params, task.artifacts.get().getValue("artifact1"))

            params.service.get() shouldBeSameInstanceAs service.get()
            params.repository.get() shouldBe "raw-repo"
            params.path.get() shouldBe "com/example/1.0/artifact-1.0.jar"
            params.inputFile.get().asFile shouldBe file
        }
    }
}
