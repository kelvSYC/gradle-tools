package com.kelvsyc.gradle.git

import com.kelvsyc.gradle.git.actions.GitRemoteArchiveAction
import com.kelvsyc.gradle.plugins.GitCorePlugin
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import org.gradle.kotlin.dsl.apply
import org.gradle.kotlin.dsl.newInstance
import org.gradle.kotlin.dsl.register
import org.gradle.testfixtures.ProjectBuilder
import java.nio.file.Files

class GetGitRemoteArchiveSpec : FunSpec() {
    init {
        context("GetGitRemoteArchive - worker parameter wiring") {
            test("configure passes the task's own values to the worker parameters") {
                val project = ProjectBuilder.builder().build()
                val task = project.tasks.register<GetGitRemoteArchive>("myTask") {
                    gitCommand.set("/usr/bin/git")
                    remoteUrl.set("https://example.com/repo.git")
                    ref.set("main")
                    paths.addAll(listOf("src/", "README.md"))
                    outputFile.set(project.file("archive.tar"))
                    verbose.set(true)
                }.get()

                val params = project.objects.newInstance<GitRemoteArchiveAction.Parameters>()
                task.configure(params)

                params.gitCommand.get() shouldBe "/usr/bin/git"
                params.remoteUrl.get() shouldBe "https://example.com/repo.git"
                params.ref.get() shouldBe "main"
                params.paths.get() shouldBe listOf("src/", "README.md")
                params.outputFile.get().asFile shouldBe project.file("archive.tar")
                params.verbose.get() shouldBe true
            }
        }

        context("GetGitRemoteArchive - property configuration") {
            test("remoteUrl can be set and retrieved") {
                val project = ProjectBuilder.builder().build()
                val task = project.tasks.register<GetGitRemoteArchive>("myTask").get()

                task.remoteUrl.set("https://example.com/repo.git")

                task.remoteUrl.get() shouldBe "https://example.com/repo.git"
            }

            test("ref can be set and retrieved") {
                val project = ProjectBuilder.builder().build()
                val task = project.tasks.register<GetGitRemoteArchive>("myTask").get()

                task.ref.set("main")

                task.ref.get() shouldBe "main"
            }

            test("outputFile can be set and retrieved") {
                val project = ProjectBuilder.builder().build()
                val tempFile = Files.createTempFile("archive", ".zip").toFile()
                val task = project.tasks.register<GetGitRemoteArchive>("myTask").get()

                task.outputFile.set(tempFile)

                task.outputFile.get().asFile shouldBe tempFile

                tempFile.delete()
            }

            test("paths can be set and retrieved") {
                val project = ProjectBuilder.builder().build()
                val task = project.tasks.register<GetGitRemoteArchive>("myTask").get()

                task.paths.addAll(listOf("src/", "README.md"))

                task.paths.get() shouldBe listOf("src/", "README.md")
            }

            test("paths default to empty list") {
                val project = ProjectBuilder.builder().build()
                val task = project.tasks.register<GetGitRemoteArchive>("myTask").get()

                task.paths.get() shouldBe emptyList()
            }

            test("gitCommand can be set and retrieved") {
                val project = ProjectBuilder.builder().build()
                val task = project.tasks.register<GetGitRemoteArchive>("myTask").get()

                task.gitCommand.set("/usr/bin/git")

                task.gitCommand.get() shouldBe "/usr/bin/git"
            }

            test("verbose can be set to true") {
                val project = ProjectBuilder.builder().build()
                val task = project.tasks.register<GetGitRemoteArchive>("myTask").get()

                task.verbose.set(true)

                task.verbose.get() shouldBe true
            }

            test("verbose can be set to false") {
                val project = ProjectBuilder.builder().build()
                val task = project.tasks.register<GetGitRemoteArchive>("myTask").get()

                task.verbose.set(false)

                task.verbose.get() shouldBe false
            }
        }

        context("GetGitRemoteArchive - plugin convention") {
            test("gitCommand is absent without plugin applied") {
                val project = ProjectBuilder.builder().build()
                val task = project.tasks.register<GetGitRemoteArchive>("myTask").get()

                task.gitCommand.isPresent shouldBe false
            }

            test("gitCommand has a convention after GitCorePlugin is applied") {
                val project = ProjectBuilder.builder().build()
                project.pluginManager.apply(GitCorePlugin::class)

                val task = project.tasks.register<GetGitRemoteArchive>("myTask").get()

                task.gitCommand.isPresent shouldBe true
            }

            test("explicit gitCommand overrides the convention set by the plugin") {
                val project = ProjectBuilder.builder().build()
                project.pluginManager.apply(GitCorePlugin::class)

                val task = project.tasks.register<GetGitRemoteArchive>("myTask") {
                    gitCommand.set("/custom/git")
                }.get()

                task.gitCommand.get() shouldBe "/custom/git"
            }
        }
    }
}
