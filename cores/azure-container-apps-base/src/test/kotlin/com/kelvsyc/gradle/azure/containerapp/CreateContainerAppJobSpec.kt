package com.kelvsyc.gradle.azure.containerapp

import com.kelvsyc.gradle.azure.containerapp.actions.CreateContainerAppJobAction
import com.kelvsyc.gradle.azure.containerapp.tasks.CreateContainerAppJob
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import org.gradle.kotlin.dsl.newInstance
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.registerIfAbsent
import org.gradle.testfixtures.ProjectBuilder

class CreateContainerAppJobSpec : FunSpec() {
    init {
        test("configure - passes the task's own values to the worker parameters") {
            val project = ProjectBuilder.builder().build()
            val service = project.gradle.sharedServices.registerIfAbsent(
                "containerAppsEnv",
                MockContainerAppsEnvironmentBuildService::class,
            ) {}
            val task = project.tasks.register<CreateContainerAppJob>("createContainerAppJob") {
                environmentService.set(service)
                jobName.set("my-job")
                imageUri.set("example.azurecr.io/job:1.0")
                location.set("eastus")
                triggerType.set(JobTriggerType.SCHEDULED)
                cronExpression.set("0 * * * *")
                replicaCompletionCount.set(2)
                envVars.set(mapOf("KEY" to "value"))
            }.get()

            val params = project.objects.newInstance<CreateContainerAppJobAction.Parameters>()
            task.configure(params)

            params.service.get() shouldBeSameInstanceAs service.get()
            params.jobName.get() shouldBe "my-job"
            params.imageUri.get() shouldBe "example.azurecr.io/job:1.0"
            params.location.get() shouldBe "eastus"
            params.triggerType.get() shouldBe JobTriggerType.SCHEDULED
            params.cronExpression.get() shouldBe "0 * * * *"
            params.replicaCompletionCount.get() shouldBe 2
            params.envVars.get() shouldBe mapOf("KEY" to "value")
        }
    }
}
