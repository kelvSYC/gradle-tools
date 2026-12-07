@file:OptIn(com.kelvsyc.gradle.clients.StoredCredential::class)

package com.kelvsyc.gradle.github

import com.kelvsyc.gradle.clients.CredentialReference
import com.kelvsyc.gradle.github.actions.GitHubRepoArchiveAction
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import org.gradle.kotlin.dsl.newInstance
import org.gradle.kotlin.dsl.register
import org.gradle.testfixtures.ProjectBuilder

class GetGitHubRepoArchiveSpec : FunSpec() {
    init {
        test("configure passes the task's own values to the worker parameters") {
            val project = ProjectBuilder.builder().build()
            val task = project.tasks.register<GetGitHubRepoArchive>("myTask") {
                ghCommand.set("/usr/local/bin/gh")
                hostname.set("github.example.com")
                tokenRef.set(CredentialReference.Literal("token-value"))
                owner.set("my-owner")
                repo.set("my-repo")
                ref.set("main")
                outputFile.set(project.file("archive.zip"))
            }.get()

            val params = project.objects.newInstance<GitHubRepoArchiveAction.Parameters>()
            task.configure(params)

            params.ghCommand.get() shouldBe "/usr/local/bin/gh"
            params.hostname.get() shouldBe "github.example.com"
            params.token.get() shouldBe "token-value"
            params.owner.get() shouldBe "my-owner"
            params.repo.get() shouldBe "my-repo"
            params.ref.get() shouldBe "main"
            params.outputFile.get().asFile shouldBe project.file("archive.zip")
        }

        test("configure leaves the token unset when no token reference is set") {
            val project = ProjectBuilder.builder().build()
            val task = project.tasks.register<GetGitHubRepoArchive>("myTask").get()

            val params = project.objects.newInstance<GitHubRepoArchiveAction.Parameters>()
            task.configure(params)

            params.token.isPresent shouldBe false
        }
    }
}
