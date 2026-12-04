package com.kelvsyc.gradle.azure.containerapp

import com.kelvsyc.gradle.azure.containerapp.actions.CreateContainerAppAction
import com.kelvsyc.gradle.azure.containerapp.tasks.CreateContainerApp
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import org.gradle.kotlin.dsl.newInstance
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.registerIfAbsent
import org.gradle.testfixtures.ProjectBuilder

class CreateContainerAppSpec : FunSpec() {
    init {
        test("configure - passes the task's own values to the worker parameters") {
            val project = ProjectBuilder.builder().build()
            val service = project.gradle.sharedServices.registerIfAbsent(
                "containerAppsEnv",
                MockContainerAppsEnvironmentBuildService::class,
            ) {}
            val task = project.tasks.register<CreateContainerApp>("createContainerApp") {
                environmentService.set(service)
                containerAppName.set("my-app")
                imageUri.set("example.azurecr.io/app:1.0")
                location.set("eastus")
                ingressEnabled.set(true)
                targetPort.set(8080)
                minReplicas.set(1)
                maxReplicas.set(5)
                envVars.set(mapOf("KEY" to "value"))
            }.get()

            val params = project.objects.newInstance<CreateContainerAppAction.Parameters>()
            task.configure(params)

            params.service.get() shouldBeSameInstanceAs service.get()
            params.containerAppName.get() shouldBe "my-app"
            params.imageUri.get() shouldBe "example.azurecr.io/app:1.0"
            params.location.get() shouldBe "eastus"
            params.ingressEnabled.get() shouldBe true
            params.targetPort.get() shouldBe 8080
            params.minReplicas.get() shouldBe 1
            params.maxReplicas.get() shouldBe 5
            params.envVars.get() shouldBe mapOf("KEY" to "value")
        }
    }
}
