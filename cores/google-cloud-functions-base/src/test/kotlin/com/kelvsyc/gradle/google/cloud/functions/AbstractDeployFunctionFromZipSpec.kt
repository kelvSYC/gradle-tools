package com.kelvsyc.gradle.google.cloud.functions

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import org.gradle.kotlin.dsl.newInstance
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.registerIfAbsent
import org.gradle.testfixtures.ProjectBuilder

class AbstractDeployFunctionFromZipSpec : FunSpec() {
    init {
        test("configure - passes the task's own values to the worker parameters") {
            val project = ProjectBuilder.builder().build()
            val functionService = project.gradle.sharedServices.registerIfAbsent(
                "functionsDeploy",
                MockFunctionServiceClientBuildService::class,
            ) {}
            val zip = project.layout.projectDirectory.file("build/dist/function.zip")
            val task = project.tasks.register<AbstractDeployFunctionFromZip>("deployFunction") {
                service.set(functionService)
                functionName.set("projects/p/locations/us-central1/functions/my-function")
                zipFile.set(zip)
            }.get()

            val params = project.objects.newInstance<UploadAndUpdateFunctionAction.Parameters>()
            task.configure(params)

            params.service.get() shouldBeSameInstanceAs functionService.get()
            params.functionName.get() shouldBe "projects/p/locations/us-central1/functions/my-function"
            params.zipFile.get().asFile shouldBe zip.asFile
        }
    }
}
