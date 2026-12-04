package com.kelvsyc.gradle.gitea

import com.kelvsyc.gradle.gitea.actions.DownloadGiteaReleaseArtifactAction
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import io.mockk.mockk
import org.gradle.kotlin.dsl.newInstance
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.registerIfAbsent
import org.gradle.testfixtures.ProjectBuilder

class DownloadGiteaReleaseArtifactSpec : FunSpec() {
    init {
        test("configure passes the task's own values to the worker parameters") {
            val project = ProjectBuilder.builder().build()
            MockGiteaBearerClientBuildService.mockClient = mockk<GiteaService>()
            val service = project.gradle.sharedServices.registerIfAbsent(
                "gitea",
                MockGiteaBearerClientBuildService::class,
            ) {}
            val task = project.tasks.register<DownloadGiteaReleaseArtifact>("downloadRelease") {
                this.service.set(service)
                owner.set("my-owner")
                repo.set("my-repo")
                tag.set("v1.0.0")
                assetNames.set(listOf("app.zip", "app.tar.gz"))
                outputDirectory.set(project.file("downloads"))
            }.get()

            val params = project.objects.newInstance<DownloadGiteaReleaseArtifactAction.Parameters>()
            task.configure(params)

            params.service.get() shouldBeSameInstanceAs service.get()
            params.owner.get() shouldBe "my-owner"
            params.repo.get() shouldBe "my-repo"
            params.tag.get() shouldBe "v1.0.0"
            params.assetNames.get() shouldBe listOf("app.zip", "app.tar.gz")
            params.outputDirectory.get().asFile shouldBe project.file("downloads")
        }
    }
}
