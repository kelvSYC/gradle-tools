package com.kelvsyc.gradle.git

import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.shouldBe
import org.gradle.testkit.runner.GradleRunner
import org.gradle.testkit.runner.TaskOutcome
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Runs [GitExport] in a real build against a stand-in `git` that takes a moment before writing the archive, so an
 * extraction that does not wait for the archive worker fails.
 */
class GitExportOrderingSpec : FunSpec() {
    init {
        test("extracts the archive only after the worker has written it") {
            val dir = tempdir()
            val archive = File(dir, "prepared.zip")
            ZipOutputStream(archive.outputStream()).use { zip ->
                zip.putNextEntry(ZipEntry("hello.txt"))
                zip.write("hello".toByteArray())
                zip.closeEntry()
            }
            val git = File(dir, "fake-git").apply {
                writeText(
                    """
                    #!/bin/sh
                    for arg in "${'$'}@"; do
                      case "${'$'}arg" in --output=*) out="${'$'}{arg#--output=}" ;; esac
                    done
                    sleep 2
                    cp "${archive.absolutePath}" "${'$'}out"
                    """.trimIndent() + "\n"
                )
                setExecutable(true)
            }
            File(dir, "settings.gradle.kts").writeText("rootProject.name = \"export\"\n")
            File(dir, "build.gradle.kts").writeText(
                """
                plugins { id("com.kelvsyc.gradle.git-core") }

                tasks.register<com.kelvsyc.gradle.git.GitExport>("export") {
                    gitCommand.set("${git.absolutePath}")
                    remoteUrl.set("git@example.invalid:repo.git")
                    ref.set("main")
                    outputDirectory.set(layout.buildDirectory.dir("exported"))
                }
                """.trimIndent()
            )

            val result = GradleRunner.create()
                .withProjectDir(dir)
                .withPluginClasspath()
                .withArguments("export", "--stacktrace")
                .build()

            result.task(":export")?.outcome shouldBe TaskOutcome.SUCCESS
            File(dir, "build/exported/hello.txt").readText() shouldBe "hello"
        }
    }
}
