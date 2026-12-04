package com.kelvsyc.gradle.azure.functions

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import org.gradle.kotlin.dsl.newInstance
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.registerIfAbsent
import org.gradle.testfixtures.ProjectBuilder

class AbstractDeployFunctionAppFromPackageSpec : FunSpec() {
    init {
        test("configure - passes the task's service and name, and the hook's URL, to the worker parameters") {
            val project = ProjectBuilder.builder().build()
            val service = project.gradle.sharedServices.registerIfAbsent(
                "functions",
                MockFunctionAppClientBuildService::class,
            ) {
                this.parameters.resourceGroup.set("test-rg")
            }

            val task = project.tasks.register<DeployFunctionAppFromPackage>("myTask") {
                this.appService.set(service)
                this.appName.set("my-function-app")
                this.packageUrl.set("https://example.blob.core.windows.net/packages/app.zip")
            }.get()

            val params = project.objects.newInstance<RunFromPackageFunctionAppAction.Parameters>()
            task.configure(params)

            params.appService.get() shouldBeSameInstanceAs service.get()
            params.appName.get() shouldBe "my-function-app"
            params.packageUrl.get() shouldBe "https://example.blob.core.windows.net/packages/app.zip"
        }
    }
}
