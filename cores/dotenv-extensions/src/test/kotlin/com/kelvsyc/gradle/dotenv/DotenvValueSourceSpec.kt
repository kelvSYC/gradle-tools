package com.kelvsyc.gradle.dotenv

import com.kelvsyc.gradle.providers.getting
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.engine.spec.tempfile
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import org.gradle.api.InvalidUserDataException
import org.gradle.api.Project
import org.gradle.api.provider.Provider
import org.gradle.testfixtures.ProjectBuilder
import java.io.File

class DotenvValueSourceSpec : FunSpec() {
    private fun Project.dotenvOf(file: File): Provider<Map<String, String>> =
        providers.dotenvFile(layout.file(providers.provider { file }))

    private fun Project.dotenvOf(text: String): Provider<Map<String, String>> =
        dotenvOf(tempfile(suffix = ".env").apply { writeText(text) })

    private fun Throwable.invalidUserData(): InvalidUserDataException? =
        generateSequence(this) { it.cause }.filterIsInstance<InvalidUserDataException>().firstOrNull()

    init {
        test("reads declared entries") {
            val project = ProjectBuilder.builder().build()
            project.dotenvOf("A=1\nB=two").get() shouldBe mapOf("A" to "1", "B" to "two")
        }

        test("ignores comments and blank lines") {
            val project = ProjectBuilder.builder().build()
            project.dotenvOf("# c\n\nA=1").get() shouldBe mapOf("A" to "1")
        }

        test("unquotes values and keeps = inside") {
            val project = ProjectBuilder.builder().build()
            project.dotenvOf("URL=\"http://x?a=b\"").get()["URL"] shouldBe "http://x?a=b"
        }

        test("excludes the process environment") {
            val project = ProjectBuilder.builder().build()
            val keys = project.dotenvOf("A=1").get().keys
            keys shouldBe setOf("A")
            keys shouldNotContain "PATH"
        }

        test("keeps file order and is read-only") {
            val project = ProjectBuilder.builder().build()
            val env = project.dotenvOf("Z=1\nA=2\nM=3").get()
            env.keys.toList() shouldBe listOf("Z", "A", "M")
            shouldThrow<UnsupportedOperationException> { (env as MutableMap<String, String>)["B"] = "2" }
        }

        test("empty file gives empty map") {
            val project = ProjectBuilder.builder().build()
            project.dotenvOf("").get() shouldBe emptyMap()
        }

        test("missing file is absent") {
            val project = ProjectBuilder.builder().build()
            project.dotenvOf(File(tempdir(), "missing.env")).isPresent shouldBe false
        }

        test("malformed file fails the build") {
            val project = ProjectBuilder.builder().build()
            val file = tempfile(suffix = ".env").apply { writeText("NOT A PAIR") }
            val error = shouldThrowAny { project.dotenvOf(file).get() }.invalidUserData()
            error.shouldNotBeNull().message shouldContain file.absolutePath
        }

        test("unclosed double quote fails the build") {
            val project = ProjectBuilder.builder().build()
            val file = tempfile(suffix = ".env").apply { writeText("A=\"x\nB=1\nC=2") }
            val error = shouldThrowAny { project.dotenvOf(file).get() }.invalidUserData()
            error.shouldNotBeNull().message shouldContain file.absolutePath
        }

        test("unclosed single quote is kept literally") {
            val project = ProjectBuilder.builder().build()
            project.dotenvOf("A='x\nB=1").get() shouldBe mapOf("A" to "'x", "B" to "1")
        }

        test("text after a closing double quote fails the build") {
            val project = ProjectBuilder.builder().build()
            val file = tempfile(suffix = ".env").apply { writeText("A=\"abc\" trailing\nB=1") }
            shouldThrowAny { project.dotenvOf(file).get() }.invalidUserData().shouldNotBeNull()
        }

        test("backslash before the closing quote is accepted") {
            val project = ProjectBuilder.builder().build()
            project.dotenvOf("DIR=\"C:\\work\\\"\nB=1").get() shouldBe mapOf("DIR" to "C:\\work\\", "B" to "1")
        }

        test("keeps file order") {
            val project = ProjectBuilder.builder().build()
            val keys = (1..30).map { "K${31 - it}" }
            project.dotenvOf(keys.joinToString("\n") { "$it=v" }).get().keys.toList() shouldBe keys
        }

        test("reads the right file when its directory name ends in .env") {
            val project = ProjectBuilder.builder().build()
            val dir = File(tempdir(), "config.env").apply { mkdirs() }
            File(dir.parentFile, "config").mkdirs()
            File(File(dir.parentFile, "config"), ".env").writeText("WRONG=1")
            project.dotenvOf(File(dir, ".env").apply { writeText("RIGHT=1") }).get() shouldBe mapOf("RIGHT" to "1")
        }

        test("multi-line quoted value is kept") {
            val project = ProjectBuilder.builder().build()
            project.dotenvOf("A=\"x\ny\"\nB=1").get() shouldBe mapOf("A" to "x\ny", "B" to "1")
        }

        test("quote inside an unquoted value is literal") {
            val project = ProjectBuilder.builder().build()
            project.dotenvOf("A=it's\nB=1").get() shouldBe mapOf("A" to "it's", "B" to "1")
        }

        test("directory fails the build") {
            val project = ProjectBuilder.builder().build()
            val dir = tempdir()
            val error = shouldThrowAny { project.dotenvOf(dir).get() }.invalidUserData()
            error.shouldNotBeNull().message shouldContain dir.absolutePath
        }

        test("gradle-extensions getting reads a key") {
            val project = ProjectBuilder.builder().build()
            project.dotenvOf("A=1").getting("A").get() shouldBe "1"
        }

        test("gradle-extensions getting is absent for a missing key") {
            val project = ProjectBuilder.builder().build()
            project.dotenvOf("A=1").getting("B").isPresent shouldBe false
        }

        test("result holds only String keys and values") {
            val project = ProjectBuilder.builder().build()
            val result = project.dotenvOf("A=1\nB=2").get()
            result.shouldBeInstanceOf<java.io.Serializable>()
            result.forEach { (key, value) ->
                key.shouldBeInstanceOf<String>()
                value.shouldBeInstanceOf<String>()
            }
        }
    }
}
