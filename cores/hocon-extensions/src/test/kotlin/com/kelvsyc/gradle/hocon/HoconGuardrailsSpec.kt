package com.kelvsyc.gradle.hocon

import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.gradle.api.Action
import org.gradle.api.InvalidUserDataException
import org.gradle.api.Project
import org.gradle.api.provider.Provider
import org.gradle.testfixtures.ProjectBuilder
import java.io.File
import java.nio.file.Files

class HoconGuardrailsSpec : FunSpec() {
    private val unsetVariable = "GRADLE_TOOLS_SURELY_UNSET_VAR"

    private fun Project.hoconOf(
        file: File,
        configure: Action<HoconValueSource.Parameters> = Action { },
    ): Provider<HoconObject> = providers.hoconFile(layout.file(providers.provider { file }), configure)

    private fun Throwable.invalidUserData(): InvalidUserDataException? =
        generateSequence(this) { it.cause }.filterIsInstance<InvalidUserDataException>().firstOrNull()

    private fun failureOf(block: () -> Unit): String =
        shouldThrowAny { block() }.invalidUserData().shouldNotBeNull().message.orEmpty()

    init {
        context("includes") {
            test("include in a subdirectory resolves, including its own relative includes") {
                val project = ProjectBuilder.builder().build()
                val root = tempdir()
                File(root, "sub").mkdirs()
                File(root, "sub/a.conf").writeText("include \"b.conf\"\na = 1")
                File(root, "sub/b.conf").writeText("b = 2")
                val main = File(root, "main.conf").apply { writeText("include \"sub/a.conf\"") }
                project.hoconOf(main).get().values shouldBe mapOf("b" to 2L, "a" to 1L)
            }

            test("relative include escaping the root fails") {
                val project = ProjectBuilder.builder().build()
                val base = tempdir()
                File(base, "outside.conf").writeText("x = 1")
                val root = File(base, "root").apply { mkdirs() }
                val main = File(root, "main.conf").apply { writeText("include \"../outside.conf\"") }
                failureOf { project.hoconOf(main).get() } shouldContain "outside the include root"
            }

            test("absolute file include outside the root fails") {
                val project = ProjectBuilder.builder().build()
                val outside = File(tempdir(), "outside.conf").apply { writeText("x = 1") }
                val main = File(tempdir(), "main.conf").apply { writeText("include file(\"${outside.absolutePath}\")") }
                failureOf { project.hoconOf(main).get() } shouldContain "outside the include root"
            }

            test("nested include escaping the root fails") {
                val project = ProjectBuilder.builder().build()
                val base = tempdir()
                File(base, "outside.conf").writeText("x = 1")
                val root = File(base, "root").apply { mkdirs() }
                File(root, "sub").mkdirs()
                File(root, "sub/a.conf").writeText("include \"../../outside.conf\"")
                val main = File(root, "main.conf").apply { writeText("include \"sub/a.conf\"") }
                failureOf { project.hoconOf(main).get() } shouldContain "outside the include root"
            }

            test("symlink out of the root fails") {
                val project = ProjectBuilder.builder().build()
                val outside = File(tempdir(), "outside.conf").apply { writeText("x = 1") }
                val root = tempdir()
                Files.createSymbolicLink(File(root, "link.conf").toPath(), outside.toPath())
                val main = File(root, "main.conf").apply { writeText("include \"link.conf\"") }
                failureOf { project.hoconOf(main).get() } shouldContain "outside the include root"
            }

            test("url include fails") {
                val project = ProjectBuilder.builder().build()
                val main = File(tempdir(), "main.conf").apply { writeText("include url(\"http://localhost:1/x.conf\")") }
                failureOf { project.hoconOf(main).get() } shouldContain "url"
            }

            test("classpath include fails") {
                val project = ProjectBuilder.builder().build()
                val main = File(tempdir(), "main.conf").apply { writeText("include classpath(\"fallback-probe.conf\")") }
                failureOf { project.hoconOf(main).get() } shouldContain "classpath"
            }

            test("missing relative include does not fall back to the classpath") {
                val project = ProjectBuilder.builder().build()
                val main = File(tempdir(), "main.conf").apply { writeText("include \"fallback-probe.conf\"\na = 1") }
                project.hoconOf(main).get().values shouldBe mapOf("a" to 1L)
            }

            test("missing required relative include fails without consulting the classpath") {
                val project = ProjectBuilder.builder().build()
                val main = File(tempdir(), "main.conf").apply {
                    writeText("include required(\"fallback-probe.conf\")\na = 1")
                }
                shouldThrowAny { project.hoconOf(main).get() }.invalidUserData().shouldNotBeNull()
            }

            test("includeRoot widens the root") {
                val project = ProjectBuilder.builder().build()
                val base = tempdir()
                File(base, "shared.conf").writeText("s = 1")
                val sub = File(base, "sub").apply { mkdirs() }
                val main = File(sub, "main.conf").apply { writeText("include \"../shared.conf\"") }
                val values = project.hoconOf(main) { it.includeRoot.set(base) }.get().values
                values shouldBe mapOf("s" to 1L)
            }

            test("include in a parsed string fails") {
                val project = ProjectBuilder.builder().build()
                val parsed = project.providers.provider { "include \"x.conf\"\na = 1" }.parseHocon()
                failureOf { parsed.get() } shouldContain "include"
            }
        }

        context("environment variables") {
            test("an allowed variable is substituted") {
                val project = ProjectBuilder.builder().build()
                val main = File(tempdir(), "main.conf").apply { writeText("p = \${PATH}") }
                val values = project.hoconOf(main) { it.allowedEnvironmentVariables.add("PATH") }.get().values
                values["p"] shouldBe System.getenv("PATH")
            }

            test("a set variable outside the allowlist fails, even when optional") {
                val project = ProjectBuilder.builder().build()
                val main = File(tempdir(), "main.conf").apply { writeText("p = \${?PATH}") }
                val message = failureOf { project.hoconOf(main).get() }
                message shouldContain "PATH"
                message shouldContain "allowedEnvironmentVariables"
            }

            test("an allowed but unset optional variable is dropped") {
                val project = ProjectBuilder.builder().build()
                val main = File(tempdir(), "main.conf").apply { writeText("x = \${?$unsetVariable}\na = 1") }
                val values = project.hoconOf(main) { it.allowedEnvironmentVariables.add(unsetVariable) }.get().values
                values shouldBe mapOf("a" to 1L)
            }

            test("an optional reference to an absent key still works") {
                val project = ProjectBuilder.builder().build()
                val main = File(tempdir(), "main.conf").apply { writeText("a = 1\na = \${?override.a}") }
                project.hoconOf(main).get().values shouldBe mapOf("a" to 1L)
            }

            test("a parsed string cannot read a set variable") {
                val project = ProjectBuilder.builder().build()
                val parsed = project.providers.provider { "p = \${?PATH}" }.parseHocon()
                failureOf { parsed.get() } shouldContain "PATH"
            }
        }
    }
}
