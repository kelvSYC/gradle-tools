package com.kelvsyc.gradle.google.cloud.run

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import org.gradle.kotlin.dsl.newInstance
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.registerIfAbsent
import org.gradle.testfixtures.ProjectBuilder

class AbstractCreateJobTaskSpec : FunSpec() {
    init {
        test("configure - passes the task's own values to the worker parameters") {
            val project = ProjectBuilder.builder().build()
            val jobsService = project.gradle.sharedServices.registerIfAbsent(
                "jobsCreate",
                MockCloudRunJobsClientBuildService::class,
            ) {}
            val task = project.tasks.register<AbstractCreateJobTask>("createJob") {
                service.set(jobsService)
                jobName.set("projects/p/locations/us-central1/jobs/my-job")
                imageUri.set("gcr.io/p/image:1.0")
                envVars.set(mapOf("KEY" to "value"))
            }.get()

            val params = project.objects.newInstance<CreateJobAction.Parameters>()
            task.configure(params)

            params.service.get() shouldBeSameInstanceAs jobsService.get()
            params.jobName.get() shouldBe "projects/p/locations/us-central1/jobs/my-job"
            params.imageUri.get() shouldBe "gcr.io/p/image:1.0"
            params.envVars.get() shouldBe mapOf("KEY" to "value")
        }
    }
}
