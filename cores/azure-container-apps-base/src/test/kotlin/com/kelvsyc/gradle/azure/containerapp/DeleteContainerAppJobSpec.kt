package com.kelvsyc.gradle.azure.containerapp

import com.kelvsyc.gradle.azure.containerapp.actions.DeleteContainerAppJobAction
import com.kelvsyc.gradle.azure.containerapp.tasks.DeleteContainerAppJob
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.types.shouldBeSameInstanceAs
import org.gradle.kotlin.dsl.newInstance
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.registerIfAbsent
import org.gradle.testfixtures.ProjectBuilder

class DeleteContainerAppJobSpec : FunSpec() {
    init {
        test("configure - passes the task's own values to the worker parameters") {
            val project = ProjectBuilder.builder().build()
            val service = project.gradle.sharedServices.registerIfAbsent(
                "containerAppJob",
                MockContainerAppJobBuildService::class,
            ) {}
            val task = project.tasks.register<DeleteContainerAppJob>("deleteContainerAppJob") {
                jobService.set(service)
            }.get()

            val params = project.objects.newInstance<DeleteContainerAppJobAction.Parameters>()
            task.configure(params)

            params.service.get() shouldBeSameInstanceAs service.get()
        }
    }
}
