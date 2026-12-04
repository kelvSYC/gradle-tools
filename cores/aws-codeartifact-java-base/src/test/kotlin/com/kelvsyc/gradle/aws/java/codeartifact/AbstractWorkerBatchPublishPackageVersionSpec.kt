package com.kelvsyc.gradle.aws.java.codeartifact

import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempfile
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import org.gradle.kotlin.dsl.newInstance
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.registerIfAbsent
import org.gradle.testfixtures.ProjectBuilder

class AbstractWorkerBatchPublishPackageVersionSpec : FunSpec() {
    init {
        test("configure - passes the task's service and the artifact's values to the worker parameters") {
            val project = ProjectBuilder.builder().build()
            val service = project.gradle.sharedServices.registerIfAbsent(
                "codeartifact",
                MockCodeArtifactClientBuildService::class,
            ) {}
            val file = tempfile()

            val task = project.tasks.register<AbstractWorkerBatchPublishPackageVersion>("myTask") {
                this.service.set(service)
                registerArtifact("sdk") {
                    this.domain.set("my-domain")
                    this.domainOwner.set("123456789012")
                    this.repository.set("my-repo")
                    this.namespace.set("com.example")
                    this.packageValue.set("my-package")
                    this.packageVersion.set("1.0.0")
                    this.assetName.set("sdk.zip")
                    this.assetSHA256.set("abc123")
                    this.assetContent.set(file)
                }
            }.get()

            val params = project.objects.newInstance<PublishPackageVersionAction.Parameters>()
            task.configure(params, task.requests.get().single())

            params.service.get() shouldBeSameInstanceAs service.get()
            params.domain.get() shouldBe "my-domain"
            params.domainOwner.get() shouldBe "123456789012"
            params.repository.get() shouldBe "my-repo"
            params.namespace.get() shouldBe "com.example"
            params.packageValue.get() shouldBe "my-package"
            params.packageVersion.get() shouldBe "1.0.0"
            params.assetName.get() shouldBe "sdk.zip"
            params.assetSHA256.get() shouldBe "abc123"
            params.assetContent.get().asFile shouldBe file
        }

        test("configure - copies unfinished when the artifact sets it") {
            val project = ProjectBuilder.builder().build()
            val service = project.gradle.sharedServices.registerIfAbsent(
                "codeartifact",
                MockCodeArtifactClientBuildService::class,
            ) {}

            val task = project.tasks.register<AbstractWorkerBatchPublishPackageVersion>("myTask") {
                this.service.set(service)
                registerArtifact("sdk") {
                    this.domain.set("my-domain")
                    this.domainOwner.set("123456789012")
                    this.repository.set("my-repo")
                    this.namespace.set("com.example")
                    this.packageValue.set("my-package")
                    this.packageVersion.set("1.0.0")
                    this.assetName.set("sdk.zip")
                    this.assetSHA256.set("abc123")
                    this.assetContent.set(tempfile())
                    this.unfinished.set(true)
                }
            }.get()

            val params = project.objects.newInstance<PublishPackageVersionAction.Parameters>()
            task.configure(params, task.requests.get().single())

            params.unfinished.get() shouldBe true
        }

        test("configure - leaves unfinished unset when the artifact does not set it") {
            val project = ProjectBuilder.builder().build()
            val service = project.gradle.sharedServices.registerIfAbsent(
                "codeartifact",
                MockCodeArtifactClientBuildService::class,
            ) {}

            val task = project.tasks.register<AbstractWorkerBatchPublishPackageVersion>("myTask") {
                this.service.set(service)
                registerArtifact("sdk") {
                    this.domain.set("my-domain")
                    this.domainOwner.set("123456789012")
                    this.repository.set("my-repo")
                    this.namespace.set("com.example")
                    this.packageValue.set("my-package")
                    this.packageVersion.set("1.0.0")
                    this.assetName.set("sdk.zip")
                    this.assetSHA256.set("abc123")
                    this.assetContent.set(tempfile())
                }
            }.get()

            val params = project.objects.newInstance<PublishPackageVersionAction.Parameters>()
            task.configure(params, task.requests.get().single())

            params.unfinished.isPresent shouldBe false
        }
    }
}
