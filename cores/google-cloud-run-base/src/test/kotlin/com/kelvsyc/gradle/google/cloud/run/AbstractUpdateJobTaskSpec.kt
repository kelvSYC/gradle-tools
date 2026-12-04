package com.kelvsyc.gradle.google.cloud.run

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import org.gradle.kotlin.dsl.newInstance
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.registerIfAbsent
import org.gradle.testfixtures.ProjectBuilder

class AbstractUpdateJobTaskSpec : FunSpec() {
    init {
        test("configure - passes the task's own values to the worker parameters") {
            val project = ProjectBuilder.builder().build()
            val jobsService = project.gradle.sharedServices.registerIfAbsent(
                "jobsUpdate",
                MockCloudRunJobsClientBuildService::class,
            ) {}
            val task = project.tasks.register<AbstractUpdateJobTask>("updateJob") {
                service.set(jobsService)
                jobName.set("projects/p/locations/us-central1/jobs/my-job")
                imageUri.set("gcr.io/p/image:2.0")
                envVars.set(mapOf("MODE" to "prod"))
            }.get()

            val params = project.objects.newInstance<UpdateJobAction.Parameters>()
            task.configure(params)

            params.service.get() shouldBeSameInstanceAs jobsService.get()
            params.jobName.get() shouldBe "projects/p/locations/us-central1/jobs/my-job"
            params.imageUri.get() shouldBe "gcr.io/p/image:2.0"
            params.envVars.get() shouldBe mapOf("MODE" to "prod")
        }
    }
}
