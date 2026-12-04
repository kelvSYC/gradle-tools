package com.kelvsyc.gradle.azure.containerapp

import com.kelvsyc.gradle.azure.containerapp.actions.UpdateContainerAppAction
import com.kelvsyc.gradle.azure.containerapp.tasks.UpdateContainerApp
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import org.gradle.kotlin.dsl.newInstance
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.registerIfAbsent
import org.gradle.testfixtures.ProjectBuilder

class UpdateContainerAppSpec : FunSpec() {
    init {
        test("configure - passes the task's own values to the worker parameters") {
            val project = ProjectBuilder.builder().build()
            val service = project.gradle.sharedServices.registerIfAbsent(
                "containerApp",
                MockContainerAppBuildService::class,
            ) {}
            val task = project.tasks.register<UpdateContainerApp>("updateContainerApp") {
                containerAppService.set(service)
                imageUri.set("example.azurecr.io/app:2.0")
                envVars.set(mapOf("KEY" to "value"))
            }.get()

            val params = project.objects.newInstance<UpdateContainerAppAction.Parameters>()
            task.configure(params)

            params.service.get() shouldBeSameInstanceAs service.get()
            params.imageUri.get() shouldBe "example.azurecr.io/app:2.0"
            params.envVars.get() shouldBe mapOf("KEY" to "value")
        }
    }
}
