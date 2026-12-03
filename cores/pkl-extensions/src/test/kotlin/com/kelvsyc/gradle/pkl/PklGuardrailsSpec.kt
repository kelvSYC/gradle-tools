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
                failureOf { project.valueOf(main).get() } shouldContain main.absolutePath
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
                failureOf { project.valueOf(main).get() } shouldContain main.absolutePath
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

            test("allowedSchemes opens a scheme") {
                val project = ProjectBuilder.builder().build()
                val main = pkl(tempdir(), "main.pkl", "import \"package://localhost:1/p@1.0.0#/x.pkl\" as m\nx = m.y")
                val message = failureOf { project.valueOf(main) { it.allowedSchemes.add("package") }.get() }
                message shouldNotContain "allowlist"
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
    }
}
