package com.kelvsyc.gradle.azure.functions

import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempfile
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import org.gradle.kotlin.dsl.newInstance
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.registerIfAbsent
import org.gradle.testfixtures.ProjectBuilder

class AbstractDeployFunctionAppFromZipSpec : FunSpec() {
    init {
        test("configure - passes the task's service, name and zip file to the worker parameters") {
            val project = ProjectBuilder.builder().build()
            val service = project.gradle.sharedServices.registerIfAbsent(
                "functions",
                MockFunctionAppClientBuildService::class,
            ) {
                this.parameters.resourceGroup.set("test-rg")
            }
            val zip = tempfile()

            val task = project.tasks.register<DeployFunctionAppFromZip>("myTask") {
                this.appService.set(service)
                this.appName.set("my-function-app")
                this.zipFile.set(zip)
            }.get()

            val params = project.objects.newInstance<ZipDeployFunctionAppAction.Parameters>()
            task.configure(params)

            params.appService.get() shouldBeSameInstanceAs service.get()
            params.appName.get() shouldBe "my-function-app"
            params.zipFile.get().asFile shouldBe zip
        }
    }
}
