package com.kelvsyc.gradle.azure.containerapp

import com.kelvsyc.gradle.azure.containerapp.actions.UpdateContainerAppJobAction
import com.kelvsyc.gradle.azure.containerapp.tasks.UpdateContainerAppJob
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import org.gradle.kotlin.dsl.newInstance
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.registerIfAbsent
import org.gradle.testfixtures.ProjectBuilder

class UpdateContainerAppJobSpec : FunSpec() {
    init {
        test("configure - passes the task's own values to the worker parameters") {
            val project = ProjectBuilder.builder().build()
            val service = project.gradle.sharedServices.registerIfAbsent(
                "containerAppJob",
                MockContainerAppJobBuildService::class,
            ) {}
            val task = project.tasks.register<UpdateContainerAppJob>("updateContainerAppJob") {
                jobService.set(service)
                imageUri.set("example.azurecr.io/job:2.0")
                envVars.set(mapOf("KEY" to "value"))
            }.get()

            val params = project.objects.newInstance<UpdateContainerAppJobAction.Parameters>()
            task.configure(params)

            params.service.get() shouldBeSameInstanceAs service.get()
            params.imageUri.get() shouldBe "example.azurecr.io/job:2.0"
            params.envVars.get() shouldBe mapOf("KEY" to "value")
        }
    }
}
