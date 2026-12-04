package com.kelvsyc.gradle.azure.containerapp

import com.kelvsyc.gradle.azure.containerapp.actions.StopJobExecutionAction
import com.kelvsyc.gradle.azure.containerapp.tasks.StopJobExecution
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import org.gradle.kotlin.dsl.newInstance
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.registerIfAbsent
import org.gradle.testfixtures.ProjectBuilder

class StopJobExecutionSpec : FunSpec() {
    init {
        test("configure - passes the task's own values to the worker parameters") {
            val project = ProjectBuilder.builder().build()
            val service = project.gradle.sharedServices.registerIfAbsent(
                "containerAppJob",
                MockContainerAppJobBuildService::class,
            ) {}
            val task = project.tasks.register<StopJobExecution>("stopJobExecution") {
                jobService.set(service)
                executionName.set("my-job--exec-abc123")
            }.get()

            val params = project.objects.newInstance<StopJobExecutionAction.Parameters>()
            task.configure(params)

            params.service.get() shouldBeSameInstanceAs service.get()
            params.executionName.get() shouldBe "my-job--exec-abc123"
        }
    }
}
