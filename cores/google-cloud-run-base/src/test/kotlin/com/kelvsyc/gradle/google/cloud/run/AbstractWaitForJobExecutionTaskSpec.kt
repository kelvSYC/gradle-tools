package com.kelvsyc.gradle.google.cloud.run

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import org.gradle.kotlin.dsl.newInstance
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.registerIfAbsent
import org.gradle.testfixtures.ProjectBuilder

class AbstractWaitForJobExecutionTaskSpec : FunSpec() {
    init {
        test("configure - passes the task's service and the execution name to the worker parameters") {
            val project = ProjectBuilder.builder().build()
            val executionsServiceProvider = project.gradle.sharedServices.registerIfAbsent(
                "executionsWait",
                MockCloudRunExecutionsClientBuildService::class,
            ) {}
            val task = project.tasks.register<AbstractWaitForJobExecutionTask>("waitForExecution") {
                service.set(executionsServiceProvider)
            }.get()
            val executionName = "projects/p/locations/us-central1/jobs/my-job/executions/my-job-xyz"

            val params = project.objects.newInstance<WaitForExecutionAction.Parameters>()
            task.configure(params, executionName)

            params.service.get() shouldBeSameInstanceAs executionsServiceProvider.get()
            params.executionName.get() shouldBe executionName
        }
    }
}
