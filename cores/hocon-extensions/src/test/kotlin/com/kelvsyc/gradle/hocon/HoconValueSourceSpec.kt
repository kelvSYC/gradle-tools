package com.kelvsyc.gradle.hocon

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.engine.spec.tempfile
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.maps.shouldContain
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import org.gradle.api.InvalidUserDataException
import org.gradle.api.Project
import org.gradle.api.provider.Provider
import org.gradle.testfixtures.ProjectBuilder
import java.io.File

class HoconValueSourceSpec : FunSpec() {
    private val unsetVariable = "GRADLE_TOOLS_SURELY_UNSET_VAR"

    private fun Project.hoconOf(file: File): Provider<HoconObject> =
        providers.hoconFile(layout.file(providers.provider { file }))

    private fun Project.hoconOf(text: String): Provider<HoconObject> =
        hoconOf(tempfile(suffix = ".conf").apply { writeText(text) })

    private fun Throwable.invalidUserData(): InvalidUserDataException? =
        generateSequence(this) { it.cause }.filterIsInstance<InvalidUserDataException>().firstOrNull()

    private fun assertPlain(node: Any?) {
        when (node) {
            null -> Unit
            is Map<*, *> -> node.forEach { (key, value) ->
                key.shouldBeInstanceOf<String>()
                assertPlain(value)
            }
            is List<*> -> node.forEach { assertPlain(it) }
            else -> (node is String || node is Long || node is Double || node is Boolean) shouldBe true
        }
    }

    init {
        test("parses objects, lists and scalars") {
            val project = ProjectBuilder.builder().build()
            val hocon = project.hoconOf("server { host = h, port = 8080 }\nitems = [a, b]").get()
            val server = hocon.values["server"].shouldBeInstanceOf<Map<String, Any?>>()
            server shouldContain ("host" to "h")
            server shouldContain ("port" to 8080L)
            hocon.values["items"] shouldBe listOf("a", "b")
        }

        test("sorts keys by name") {
            val project = ProjectBuilder.builder().build()
            project.hoconOf("z = 1\na = 2, m = 3\nb = \${z}\nx { k = 1, c = 2 }").get().values.also {
                it.keys.toList() shouldContainExactly listOf("a", "b", "m", "x", "z")
                it["x"].shouldBeInstanceOf<Map<String, Any?>>().keys.toList() shouldContainExactly listOf("c", "k")
            }
        }

        test("sorts included keys with the including file's keys") {
            val project = ProjectBuilder.builder().build()
            val dir = tempdir()
            dir.resolve("inc.conf").writeText("q = 1\nc = 2")
            val file = dir.resolve("app.conf").apply { writeText("z = 1\ninclude \"inc.conf\"\ny = 2") }
            project.hoconOf(file).get().values.keys.toList() shouldContainExactly listOf("c", "q", "y", "z")
        }

        test("values are read-only") {
            val project = ProjectBuilder.builder().build()
            val values = project.hoconOf("o { a = 1 }\nl = [1]").get().values
            shouldThrow<UnsupportedOperationException> { (values as MutableMap<String, Any?>)["b"] = 2 }
            shouldThrow<UnsupportedOperationException> { (values["o"] as MutableMap<String, Any?>)["b"] = 2 }
            shouldThrow<UnsupportedOperationException> { (values["l"] as MutableList<Any?>).add(2) }
        }

        test("resolves substitutions") {
            val project = ProjectBuilder.builder().build()
            project.hoconOf("a = 1\nb = \${a}").get().values["b"] shouldBe 1L
        }

        test("optional env substitution is dropped when unset") {
            val project = ProjectBuilder.builder().build()
            project.hoconOf("x = \${?$unsetVariable}").get().values.containsKey("x") shouldBe false
        }

        test("required unset substitution fails the build") {
            val project = ProjectBuilder.builder().build()
            val file = tempfile(suffix = ".conf").apply { writeText("x = \${$unsetVariable}") }
            val error = shouldThrowAny { project.hoconOf(file).get() }.invalidUserData().shouldNotBeNull()
            error.message shouldContain file.absolutePath
        }

        test("resolves a relative include") {
            val project = ProjectBuilder.builder().build()
            val dir = tempdir()
            File(dir, "other.conf").writeText("b = 2")
            val main = File(dir, "main.conf").apply { writeText("include \"other.conf\"\na = 1") }
            val values = project.hoconOf(main).get().values
            values shouldContain ("a" to 1L)
            values shouldContain ("b" to 2L)
        }

        test("missing optional include is ignored") {
            val project = ProjectBuilder.builder().build()
            project.hoconOf("include \"nope.conf\"\na = 1").get().values shouldBe mapOf("a" to 1L)
        }

        test("missing required include fails the build") {
            val project = ProjectBuilder.builder().build()
            val file = tempfile(suffix = ".conf").apply { writeText("include required(\"nope.conf\")\na = 1") }
            shouldThrowAny { project.hoconOf(file).get() }.invalidUserData().shouldNotBeNull()
        }

        test("null value is kept") {
            val project = ProjectBuilder.builder().build()
            val values = project.hoconOf("n = null").get().values
            values.containsKey("n") shouldBe true
            values["n"].shouldBeNull()
        }

        test("tree holds only plain types") {
            val project = ProjectBuilder.builder().build()
            val hocon = project.hoconOf(
                "s = x\ni = 1\nl = 3000000000\nf = 1.5\nb = true\nn = null\nlist = [[1, 2], [a]]\nobj { k = v }"
            ).get()
            hocon.shouldBeInstanceOf<java.io.Serializable>()
            assertPlain(hocon.values)
        }

        test("empty file gives empty object") {
            val project = ProjectBuilder.builder().build()
            project.hoconOf("").get() shouldBe HoconObject(emptyMap())
        }

        test("missing file is absent") {
            val project = ProjectBuilder.builder().build()
            project.hoconOf(File(tempdir(), "missing.conf")).isPresent shouldBe false
        }

        test("malformed file fails the build") {
            val project = ProjectBuilder.builder().build()
            val file = tempfile(suffix = ".conf").apply { writeText("a = {") }
            val error = shouldThrowAny { project.hoconOf(file).get() }.invalidUserData().shouldNotBeNull()
            error.message shouldContain file.absolutePath
        }

        test("directory fails the build") {
            val project = ProjectBuilder.builder().build()
            val dir = tempdir()
            val error = shouldThrowAny { project.hoconOf(dir).get() }.invalidUserData().shouldNotBeNull()
            error.message shouldContain dir.absolutePath
        }
    }
}
