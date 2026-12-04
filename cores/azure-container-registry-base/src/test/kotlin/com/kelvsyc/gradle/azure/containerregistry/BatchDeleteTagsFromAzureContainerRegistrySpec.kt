package com.kelvsyc.gradle.azure.containerregistry

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import org.gradle.kotlin.dsl.newInstance
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.registerIfAbsent
import org.gradle.testfixtures.ProjectBuilder

class BatchDeleteTagsFromAzureContainerRegistrySpec : FunSpec() {
    init {
        test("configure - passes the task's service and the tag name to the worker parameters") {
            val project = ProjectBuilder.builder().build()
            val service = project.gradle.sharedServices.registerIfAbsent(
                "containerRepository",
                MockContainerRepositoryClientBuildService::class,
            ) {}

            val task = project.tasks.register<BatchDeleteTagsFromAzureContainerRegistry>("myTask") {
                this.service.set(service)
                tags.set(setOf("v1.0.0"))
            }.get()

            val params = project.objects.newInstance<DeleteTagAction.Parameters>()
            task.configure(params, task.tags.get().single())

            params.service.get() shouldBeSameInstanceAs service.get()
            params.tagName.get() shouldBe "v1.0.0"
        }
    }
}
