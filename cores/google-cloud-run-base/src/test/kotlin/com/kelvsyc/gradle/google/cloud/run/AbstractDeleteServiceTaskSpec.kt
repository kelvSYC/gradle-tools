package com.kelvsyc.gradle.google.cloud.run

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import org.gradle.kotlin.dsl.newInstance
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.registerIfAbsent
import org.gradle.testfixtures.ProjectBuilder

class AbstractDeleteServiceTaskSpec : FunSpec() {
    init {
        test("configure - passes the task's own values to the worker parameters") {
            val project = ProjectBuilder.builder().build()
            val servicesService = project.gradle.sharedServices.registerIfAbsent(
                "servicesDelete",
                MockCloudRunServicesClientBuildService::class,
            ) {}
            val task = project.tasks.register<AbstractDeleteServiceTask>("deleteService") {
                service.set(servicesService)
                serviceName.set("projects/p/locations/us-central1/services/old-service")
            }.get()

            val params = project.objects.newInstance<DeleteServiceAction.Parameters>()
            task.configure(params)

            params.service.get() shouldBeSameInstanceAs servicesService.get()
            params.serviceName.get() shouldBe "projects/p/locations/us-central1/services/old-service"
        }
    }
}
