package com.kelvsyc.gradle.azure.containerapp

import com.kelvsyc.gradle.azure.containerapp.actions.DeactivateRevisionAction
import com.kelvsyc.gradle.azure.containerapp.tasks.DeactivateRevision
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import org.gradle.kotlin.dsl.newInstance
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.registerIfAbsent
import org.gradle.testfixtures.ProjectBuilder

class DeactivateRevisionSpec : FunSpec() {
    init {
        test("configure - passes the task's own values to the worker parameters") {
            val project = ProjectBuilder.builder().build()
            val service = project.gradle.sharedServices.registerIfAbsent(
                "containerApp",
                MockContainerAppBuildService::class,
            ) {}
            val task = project.tasks.register<DeactivateRevision>("deactivateRevision") {
                containerAppService.set(service)
                revisionName.set("my-app--abc123")
            }.get()

            val params = project.objects.newInstance<DeactivateRevisionAction.Parameters>()
            task.configure(params)

            params.service.get() shouldBeSameInstanceAs service.get()
            params.revisionName.get() shouldBe "my-app--abc123"
        }
    }
}
