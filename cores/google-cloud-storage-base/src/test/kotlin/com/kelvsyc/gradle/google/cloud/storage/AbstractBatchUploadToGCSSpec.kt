package com.kelvsyc.gradle.google.cloud.storage

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import org.gradle.kotlin.dsl.newInstance
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.registerIfAbsent
import org.gradle.testfixtures.ProjectBuilder

class AbstractBatchUploadToGCSSpec : FunSpec() {
    init {
        test("configure - passes the task's service and the artifact's values to the worker parameters") {
            val project = ProjectBuilder.builder().build()
            val storageService = project.gradle.sharedServices.registerIfAbsent(
                "storageUpload",
                MockStorageClientBuildService::class,
            ) {}
            val task = project.tasks.register<AbstractBatchUploadToGCS>("uploadArtifacts") {
                service.set(storageService)
            }.get()

            val inputFile = project.layout.projectDirectory.file("build/libs/app.jar")
            val artifact = project.objects.newInstance<AbstractBatchUploadToGCS.Artifact>("app")
            artifact.bucket.set("my-bucket")
            artifact.blobName.set("releases/app.jar")
            artifact.inputFile.set(inputFile)

            val params = project.objects.newInstance<UploadFileAction.Parameters>()
            task.configure(params, artifact)

            params.service.get() shouldBeSameInstanceAs storageService.get()
            params.bucket.get() shouldBe "my-bucket"
            params.blobName.get() shouldBe "releases/app.jar"
            params.inputFile.get().asFile shouldBe inputFile.asFile
        }
    }
}
