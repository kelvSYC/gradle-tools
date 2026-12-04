package com.kelvsyc.gradle.azure.containerregistry

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import org.gradle.kotlin.dsl.newInstance
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.registerIfAbsent
import org.gradle.testfixtures.ProjectBuilder

class BatchDeleteManifestsFromAzureContainerRegistrySpec : FunSpec() {
    init {
        test("configure - passes the task's service and the digest to the worker parameters") {
            val project = ProjectBuilder.builder().build()
            val service = project.gradle.sharedServices.registerIfAbsent(
                "containerRepository",
                MockContainerRepositoryClientBuildService::class,
            ) {}

            val task = project.tasks.register<BatchDeleteManifestsFromAzureContainerRegistry>("myTask") {
                this.service.set(service)
                digests.set(setOf("sha256:abc123def456"))
            }.get()

            val params = project.objects.newInstance<DeleteManifestAction.Parameters>()
            task.configure(params, task.digests.get().single())

            params.service.get() shouldBeSameInstanceAs service.get()
            params.digest.get() shouldBe "sha256:abc123def456"
        }
    }
}
