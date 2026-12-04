package com.kelvsyc.gradle.gitea

import com.kelvsyc.gradle.gitea.actions.GetGiteaRepoArchiveAction
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import io.mockk.mockk
import org.gradle.kotlin.dsl.newInstance
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.registerIfAbsent
import org.gradle.testfixtures.ProjectBuilder

class GetGiteaRepoArchiveSpec : FunSpec() {
    init {
        test("configure passes the task's own values to the worker parameters") {
            val project = ProjectBuilder.builder().build()
            MockGiteaBearerClientBuildService.mockClient = mockk<GiteaService>()
            val service = project.gradle.sharedServices.registerIfAbsent(
                "gitea",
                MockGiteaBearerClientBuildService::class,
            ) {}
            val task = project.tasks.register<GetGiteaRepoArchive>("getArchive") {
                this.service.set(service)
                owner.set("my-owner")
                repo.set("my-repo")
                ref.set("main")
                outputFile.set(project.file("archive.zip"))
            }.get()

            val params = project.objects.newInstance<GetGiteaRepoArchiveAction.Parameters>()
            task.configure(params)

            params.service.get() shouldBeSameInstanceAs service.get()
            params.owner.get() shouldBe "my-owner"
            params.repo.get() shouldBe "my-repo"
            params.ref.get() shouldBe "main"
            params.outputFile.get().asFile shouldBe project.file("archive.zip")
        }
    }
}
