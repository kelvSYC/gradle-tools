package com.kelvsyc.gradle.azure.containerapp

import com.kelvsyc.gradle.azure.containerapp.actions.DeleteManagedEnvironmentAction
import com.kelvsyc.gradle.azure.containerapp.tasks.DeleteManagedEnvironment
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.types.shouldBeSameInstanceAs
import org.gradle.kotlin.dsl.newInstance
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.registerIfAbsent
import org.gradle.testfixtures.ProjectBuilder

class DeleteManagedEnvironmentSpec : FunSpec() {
    init {
        test("configure - passes the task's own values to the worker parameters") {
            val project = ProjectBuilder.builder().build()
            val service = project.gradle.sharedServices.registerIfAbsent(
                "containerAppsEnv",
                MockContainerAppsEnvironmentBuildService::class,
            ) {}
            val task = project.tasks.register<DeleteManagedEnvironment>("deleteManagedEnvironment") {
                environmentService.set(service)
            }.get()

            val params = project.objects.newInstance<DeleteManagedEnvironmentAction.Parameters>()
            task.configure(params)

            params.service.get() shouldBeSameInstanceAs service.get()
        }
    }
}
