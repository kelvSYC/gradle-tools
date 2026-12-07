@file:OptIn(com.kelvsyc.gradle.clients.StoredCredential::class)

package com.kelvsyc.gradle.azure.containerapp

import com.kelvsyc.gradle.azure.containerapp.actions.CreateManagedEnvironmentAction
import com.kelvsyc.gradle.azure.containerapp.tasks.CreateManagedEnvironment
import com.kelvsyc.gradle.clients.CredentialReference
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import org.gradle.kotlin.dsl.newInstance
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.registerIfAbsent
import org.gradle.testfixtures.ProjectBuilder

class CreateManagedEnvironmentSpec : FunSpec() {
    init {
        test("configure - passes the task's own values to the worker parameters") {
            val project = ProjectBuilder.builder().build()
            val service = project.gradle.sharedServices.registerIfAbsent(
                "containerAppsEnv",
                MockContainerAppsEnvironmentBuildService::class,
            ) {}
            val key = CredentialReference.Literal("ws-key")
            val task = project.tasks.register<CreateManagedEnvironment>("createManagedEnvironment") {
                environmentService.set(service)
                location.set("eastus")
                logAnalyticsWorkspaceId.set("ws-id")
                logAnalyticsWorkspaceKey.set(key)
            }.get()

            val params = project.objects.newInstance<CreateManagedEnvironmentAction.Parameters>()
            task.configure(params)

            params.service.get() shouldBeSameInstanceAs service.get()
            params.location.get() shouldBe "eastus"
            params.logAnalyticsWorkspaceId.get() shouldBe "ws-id"
            params.logAnalyticsWorkspaceKey.get() shouldBeSameInstanceAs key
        }
    }
}
