package com.kelvsyc.gradle.google.cloud.run

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import org.gradle.kotlin.dsl.newInstance
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.registerIfAbsent
import org.gradle.testfixtures.ProjectBuilder

class AbstractRunJobTaskSpec : FunSpec() {
    init {
        test("configure - passes the executions service and the execution name to the worker parameters") {
            val project = ProjectBuilder.builder().build()
            val executionsServiceProvider = project.gradle.sharedServices.registerIfAbsent(
                "executionsRun",
                MockCloudRunExecutionsClientBuildService::class,
            ) {}
            val task = project.tasks.register<AbstractRunJobTask>("runJob") {
                executionsService.set(executionsServiceProvider)
                jobName.set("projects/p/locations/us-central1/jobs/my-job")
            }.get()
            val executionName = "projects/p/locations/us-central1/jobs/my-job/executions/my-job-abc"

            val params = project.objects.newInstance<WaitForExecutionAction.Parameters>()
            task.configure(params, executionName)

            params.service.get() shouldBeSameInstanceAs executionsServiceProvider.get()
            params.executionName.get() shouldBe executionName
        }
    }
}
