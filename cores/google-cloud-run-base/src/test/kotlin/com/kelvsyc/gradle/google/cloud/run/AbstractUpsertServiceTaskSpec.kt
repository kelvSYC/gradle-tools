package com.kelvsyc.gradle.google.cloud.run

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import org.gradle.kotlin.dsl.newInstance
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.registerIfAbsent
import org.gradle.testfixtures.ProjectBuilder

class AbstractUpsertServiceTaskSpec : FunSpec() {
    init {
        test("configure - passes the task's own values to the worker parameters") {
            val project = ProjectBuilder.builder().build()
            val servicesService = project.gradle.sharedServices.registerIfAbsent(
                "servicesUpsert",
                MockCloudRunServicesClientBuildService::class,
            ) {}
            val task = project.tasks.register<AbstractUpsertServiceTask>("upsertService") {
                service.set(servicesService)
                serviceName.set("projects/p/locations/us-central1/services/my-service")
                imageUri.set("gcr.io/p/image:3.0")
                envVars.set(mapOf("REGION" to "us"))
            }.get()

            val params = project.objects.newInstance<UpsertServiceAction.Parameters>()
            task.configure(params)

            params.service.get() shouldBeSameInstanceAs servicesService.get()
            params.serviceName.get() shouldBe "projects/p/locations/us-central1/services/my-service"
            params.imageUri.get() shouldBe "gcr.io/p/image:3.0"
            params.envVars.get() shouldBe mapOf("REGION" to "us")
        }
    }
}
