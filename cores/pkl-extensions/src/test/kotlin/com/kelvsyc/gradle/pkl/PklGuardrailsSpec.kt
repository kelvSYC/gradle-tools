package com.kelvsyc.gradle.pkl

import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import org.gradle.api.Action
import org.gradle.api.InvalidUserDataException
import org.gradle.api.Project
import org.gradle.api.provider.Provider
import org.gradle.testfixtures.ProjectBuilder
import java.io.File
import java.nio.file.Files

class PklGuardrailsSpec : FunSpec() {
    private val unsetVariable = "GRADLE_TOOLS_SURELY_UNSET_VAR"

    private fun Project.valueOf(
        file: File,
        path: String = "x",
        configure: Action<PklPathValueSource.Parameters> = Action { },
    ): Provider<String> = providers.pklPath(layout.file(providers.provider { file }), path, configure)

    private fun Throwable.invalidUserData(): InvalidUserDataException? =
        generateSequence(this) { it.cause }.filterIsInstance<InvalidUserDataException>().firstOrNull()

    private fun failureOf(block: () -> Unit): String =
        shouldThrowAny { block() }.invalidUserData().shouldNotBeNull().message.orEmpty()

    private fun pkl(dir: File, name: String, text: String): File = File(dir, name).apply {
        parentFile.mkdirs()
        writeText(text)
    }

    init {
        context("imports") {
            test("an import inside the root resolves") {
                val project = ProjectBuilder.builder().build()
                val root = tempdir()
                pkl(root, "sub/other.pkl", "y = \"from other\"")
                val main = pkl(root, "main.pkl", "import \"sub/other.pkl\"\nx = other.y")
                project.valueOf(main).get() shouldBe "from other"
            }

            test("an import escaping the root fails") {
                val project = ProjectBuilder.builder().build()
                val base = tempdir()
                pkl(base, "outside.pkl", "y = 1")
                val main = pkl(base, "root/main.pkl", "import \"../outside.pkl\"\nx = outside.y")
                failureOf { project.valueOf(main).get() } shouldContain "root directory"
            }

            test("includeRoot widens the root") {
                val project = ProjectBuilder.builder().build()
                val base = tempdir()
                pkl(base, "shared.pkl", "y = \"shared\"")
                val main = pkl(base, "sub/main.pkl", "import \"../shared.pkl\"\nx = shared.y")
                project.valueOf(main) { it.includeRoot.set(base) }.get() shouldBe "shared"
            }

            test("a file read outside the root fails") {
                val project = ProjectBuilder.builder().build()
                val outside = File(tempdir(), "outside.txt").apply { writeText("secret") }
                val main = pkl(tempdir(), "main.pkl", "x = read(\"file://${outside.absolutePath}\").text")
                failureOf { project.valueOf(main).get() } shouldContain "root directory"
            }

            test("an https import is refused by default") {
                val project = ProjectBuilder.builder().build()
                val main = pkl(tempdir(), "main.pkl", "import \"https://localhost:1/x.pkl\" as m\nx = m.y")
                failureOf { project.valueOf(main).get() } shouldContain "allowlist"
            }

            test("a package import is refused by default") {
                val project = ProjectBuilder.builder().build()
                val main = pkl(tempdir(), "main.pkl", "import \"package://localhost:1/p@1.0.0#/x.pkl\" as m\nx = m.y")
                failureOf { project.valueOf(main).get() } shouldContain "allowlist"
            }

            test("allowing package without allowedHosts refuses the download host") {
                val project = ProjectBuilder.builder().build()
                val main = pkl(tempdir(), "main.pkl", "import \"package://localhost:1/p@1.0.0#/x.pkl\" as m\nx = m.y")
                val message = failureOf { project.valueOf(main) { it.allowedSchemes.add("package") }.get() }
                message shouldContain "allowedHosts"
            }

            test("allowing package and its host passes the guardrails") {
                val project = ProjectBuilder.builder().build()
                val main = pkl(tempdir(), "main.pkl", "import \"package://localhost:1/p@1.0.0#/x.pkl\" as m\nx = m.y")
                val message = failureOf {
                    project.valueOf(main) {
                        it.allowedSchemes.add("package")
                        it.allowedHosts.add("localhost")
                    }.get()
                }
                message shouldNotContain "allowlist"
                message shouldNotContain "allowedHosts"
            }

            test("a modulepath import is refused") {
                val project = ProjectBuilder.builder().build()
                val main = pkl(tempdir(), "main.pkl", "import \"modulepath:/x.pkl\" as m\nx = m.y")
                failureOf { project.valueOf(main).get() } shouldContain "allowlist"
            }

            test("a system property read is refused") {
                val project = ProjectBuilder.builder().build()
                val main = pkl(tempdir(), "main.pkl", "x = read(\"prop:user.home\")")
                failureOf { project.valueOf(main).get() } shouldContain "allowlist"
            }
            test("a symbolic link out of the root fails") {
                val project = ProjectBuilder.builder().build()
                val outside = pkl(tempdir(), "outside.pkl", "y = 1")
                val root = tempdir()
                Files.createSymbolicLink(File(root, "link.pkl").toPath(), outside.toPath())
                val main = pkl(root, "main.pkl", "import \"link.pkl\"\nx = link.y.toString()")
                failureOf { project.valueOf(main).get() } shouldContain "root directory"
            }

            test("a glob read escaping the root fails") {
                val project = ProjectBuilder.builder().build()
                val base = tempdir()
                pkl(base, "outside/a.txt", "secret")
                val main = pkl(base, "root/main.pkl", "x = read*(\"../outside/*.txt\").length.toString()")
                failureOf { project.valueOf(main).get() } shouldContain "root directory"
            }

            test("an https read is refused by default") {
                val project = ProjectBuilder.builder().build()
                val main = pkl(tempdir(), "main.pkl", "x = read(\"https://localhost:1/x\").text")
                failureOf { project.valueOf(main).get() } shouldContain "allowlist"
            }

            test("an input file outside includeRoot fails with a clear message") {
                val project = ProjectBuilder.builder().build()
                val base = tempdir()
                val main = pkl(base, "main.pkl", "x = \"x\"")
                val sub = File(base, "sub").apply { mkdirs() }
                failureOf { project.valueOf(main) { it.includeRoot.set(sub) }.get() } shouldContain "includeRoot"
            }

            test("a symbolically linked input file reads with the default root") {
                val project = ProjectBuilder.builder().build()
                val shared = tempdir()
                pkl(shared, "other.pkl", "y = \"shared\"")
                val real = pkl(shared, "config.pkl", "import \"other.pkl\"\nx = other.y")
                val link = File(tempdir(), "config.pkl")
                Files.createSymbolicLink(link.toPath(), real.toPath())
                project.valueOf(link).get() shouldBe "shared"
            }
        }

        context("environment variables") {
            test("an allowed variable is read") {
                val project = ProjectBuilder.builder().build()
                val main = pkl(tempdir(), "main.pkl", "x = read(\"env:PATH\")")
                project.valueOf(main) { it.allowedEnvironmentVariables.add("PATH") }.get() shouldBe
                    System.getenv("PATH")
            }

            test("a set variable outside the allowlist fails, even through read?") {
                val project = ProjectBuilder.builder().build()
                val main = pkl(tempdir(), "main.pkl", "x = read?(\"env:PATH\") ?? \"default\"")
                val message = failureOf { project.valueOf(main).get() }
                message shouldContain "PATH"
                message shouldContain "allowedEnvironmentVariables"
            }

            test("a glob read of the environment fails") {
                val project = ProjectBuilder.builder().build()
                val main = pkl(tempdir(), "main.pkl", "x = read*(\"env:*\").length.toString()")
                shouldThrowAny { project.valueOf(main).get() }.invalidUserData().shouldNotBeNull()
            }

            test("an unset variable outside the allowlist is treated as unset") {
                val project = ProjectBuilder.builder().build()
                val main = pkl(tempdir(), "main.pkl", "x = read?(\"env:$unsetVariable\") ?? \"default\"")
                project.valueOf(main).get() shouldBe "default"
            }

            test("an allowed but unset variable is treated as unset") {
                val project = ProjectBuilder.builder().build()
                val main = pkl(tempdir(), "main.pkl", "x = read?(\"env:$unsetVariable\") ?? \"default\"")
                project.valueOf(main) { it.allowedEnvironmentVariables.add(unsetVariable) }.get() shouldBe "default"
            }
        }

        test("a provider path takes a configuration too") {
            val project = ProjectBuilder.builder().build()
            val main = pkl(tempdir(), "main.pkl", "x = read(\"env:PATH\")")
            val file = project.layout.file(project.providers.provider { main })
            val value = project.providers.pklPath(file, project.providers.provider { "x" }) {
                it.allowedEnvironmentVariables.add("PATH")
            }
            value.get() shouldBe System.getenv("PATH")
        }
    }
}
