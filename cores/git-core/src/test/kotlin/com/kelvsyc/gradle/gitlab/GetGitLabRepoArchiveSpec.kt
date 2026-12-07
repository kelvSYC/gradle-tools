@file:OptIn(com.kelvsyc.gradle.clients.StoredCredential::class)

package com.kelvsyc.gradle.gitlab

import com.kelvsyc.gradle.clients.CredentialReference
import com.kelvsyc.gradle.gitlab.actions.GitLabRepoArchiveAction
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import org.gradle.kotlin.dsl.newInstance
import org.gradle.kotlin.dsl.register
import org.gradle.testfixtures.ProjectBuilder

class GetGitLabRepoArchiveSpec : FunSpec() {
    init {
        test("configure passes the task's own values to the worker parameters") {
            val project = ProjectBuilder.builder().build()
            val task = project.tasks.register<GetGitLabRepoArchive>("myTask") {
                glabCommand.set("/usr/local/bin/glab")
                hostname.set("gitlab.example.com")
                tokenRef.set(CredentialReference.Literal("token-value"))
                owner.set("my-group")
                repo.set("my-repo")
                ref.set("main")
                outputFile.set(project.file("archive.tar.gz"))
            }.get()

            val params = project.objects.newInstance<GitLabRepoArchiveAction.Parameters>()
            task.configure(params)

            params.glabCommand.get() shouldBe "/usr/local/bin/glab"
            params.hostname.get() shouldBe "gitlab.example.com"
            params.token.get() shouldBe "token-value"
            params.owner.get() shouldBe "my-group"
            params.repo.get() shouldBe "my-repo"
            params.ref.get() shouldBe "main"
            params.outputFile.get().asFile shouldBe project.file("archive.tar.gz")
        }

        test("configure leaves the token unset when no token reference is set") {
            val project = ProjectBuilder.builder().build()
            val task = project.tasks.register<GetGitLabRepoArchive>("myTask").get()

            val params = project.objects.newInstance<GitLabRepoArchiveAction.Parameters>()
            task.configure(params)

            params.token.isPresent shouldBe false
        }
    }
}
