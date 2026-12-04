package com.kelvsyc.gradle.azure.storage.blob

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import org.gradle.kotlin.dsl.newInstance
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.registerIfAbsent
import org.gradle.testfixtures.ProjectBuilder

class BatchDownloadFromAzureBlobStorageSpec : FunSpec() {
    init {
        test("configure - passes the task's service and the artifact's values to the worker parameters") {
            val project = ProjectBuilder.builder().build()
            val service = project.gradle.sharedServices.registerIfAbsent(
                "blob",
                MockBlobServiceClientBuildService::class,
            ) {}

            val task = project.tasks.register<BatchDownloadFromAzureBlobStorage>("myTask") {
                this.service.set(service)
                registerArtifact("artifact1") {
                    this.containerName.set("my-container")
                    this.blobName.set("path/to/blob.zip")
                    this.outputFile.set(project.layout.buildDirectory.file("blob.zip"))
                }
            }.get()

            val params = project.objects.newInstance<DownloadBlobAction.Parameters>()
            task.configure(params, task.artifacts.get().getValue("artifact1"))

            params.service.get() shouldBeSameInstanceAs service.get()
            params.containerName.get() shouldBe "my-container"
            params.blobName.get() shouldBe "path/to/blob.zip"
            params.outputFile.get().asFile shouldBe project.layout.buildDirectory.file("blob.zip").get().asFile
        }
    }
}
