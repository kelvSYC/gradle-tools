package com.kelvsyc.gradle.azure.containerapp

import com.kelvsyc.gradle.azure.containerapp.actions.DeleteContainerAppAction
import com.kelvsyc.gradle.azure.containerapp.tasks.DeleteContainerApp
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.types.shouldBeSameInstanceAs
import org.gradle.kotlin.dsl.newInstance
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.registerIfAbsent
import org.gradle.testfixtures.ProjectBuilder

class DeleteContainerAppSpec : FunSpec() {
    init {
        test("configure - passes the task's own values to the worker parameters") {
            val project = ProjectBuilder.builder().build()
            val service = project.gradle.sharedServices.registerIfAbsent(
                "containerApp",
                MockContainerAppBuildService::class,
            ) {}
            val task = project.tasks.register<DeleteContainerApp>("deleteContainerApp") {
                containerAppService.set(service)
            }.get()

            val params = project.objects.newInstance<DeleteContainerAppAction.Parameters>()
            task.configure(params)

            params.service.get() shouldBeSameInstanceAs service.get()
        }
    }
}
