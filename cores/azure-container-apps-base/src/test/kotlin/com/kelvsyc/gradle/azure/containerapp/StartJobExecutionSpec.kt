package com.kelvsyc.gradle.azure.containerapp

import com.kelvsyc.gradle.azure.containerapp.actions.StartJobExecutionAction
import com.kelvsyc.gradle.azure.containerapp.tasks.StartJobExecution
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import org.gradle.kotlin.dsl.newInstance
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.registerIfAbsent
import org.gradle.testfixtures.ProjectBuilder

class StartJobExecutionSpec : FunSpec() {
    init {
        test("configure - passes the task's own values to the worker parameters") {
            val project = ProjectBuilder.builder().build()
            val service = project.gradle.sharedServices.registerIfAbsent(
                "containerAppJob",
                MockContainerAppJobBuildService::class,
            ) {}
            val outputFile = project.file("execution-name.txt")
            val task = project.tasks.register<StartJobExecution>("startJobExecution") {
                jobService.set(service)
                executionNameFile.set(outputFile)
            }.get()

            val params = project.objects.newInstance<StartJobExecutionAction.Parameters>()
            task.configure(params)

            params.service.get() shouldBeSameInstanceAs service.get()
            params.executionNameFile.get().asFile shouldBe outputFile
        }
    }
}
