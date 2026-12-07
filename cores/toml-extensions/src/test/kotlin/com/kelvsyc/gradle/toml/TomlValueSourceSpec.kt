package com.kelvsyc.gradle.toml

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.engine.spec.tempfile
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.maps.shouldContain
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import org.gradle.api.InvalidUserDataException
import org.gradle.api.Project
import org.gradle.api.provider.Provider
import org.gradle.testfixtures.ProjectBuilder
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime

class TomlValueSourceSpec : FunSpec() {
    private fun Project.tomlOf(file: File): Provider<TomlTable> =
        providers.tomlFile(layout.file(providers.provider { file }))

    private fun Project.tomlOf(text: String): Provider<TomlTable> =
        tomlOf(tempfile(suffix = ".toml").apply { writeText(text) })

    private fun Throwable.invalidUserData(): InvalidUserDataException? =
        generateSequence(this) { it.cause }.filterIsInstance<InvalidUserDataException>().firstOrNull()

    private val plainScalars = setOf(
        String::class, Long::class, Double::class, Boolean::class,
        OffsetDateTime::class, LocalDateTime::class, LocalDate::class, LocalTime::class,
    )

    private fun assertPlain(node: Any?) {
        when (node) {
            is Map<*, *> -> node.forEach { (key, value) ->
                key.shouldBeInstanceOf<String>()
                assertPlain(value)
            }
            is List<*> -> node.forEach { assertPlain(it) }
            else -> (node.shouldNotBeNull()::class in plainScalars) shouldBe true
        }
    }

    init {
        test("parses tables, arrays and scalars") {
            val project = ProjectBuilder.builder().build()
            val toml = project.tomlOf(
                """
                [server]
                host = "h"
                port = 8080
                ratio = 1.5
                debug = true
                items = ["a", "b"]
                """.trimIndent()
            ).get()
            val server = toml.values["server"].shouldBeInstanceOf<Map<String, Any?>>()
            server shouldContain ("host" to "h")
            server shouldContain ("port" to 8080L)
            server shouldContain ("ratio" to 1.5)
            server shouldContain ("debug" to true)
            server["items"] shouldBe listOf("a", "b")
        }

        test("converts array of tables") {
            val project = ProjectBuilder.builder().build()
            val toml = project.tomlOf("[[srv]]\nname = \"a\"\n[[srv]]\nname = \"b\"").get()
            toml.values["srv"] shouldBe listOf(mapOf("name" to "a"), mapOf("name" to "b"))
        }

        test("keeps dates as java.time") {
            val project = ProjectBuilder.builder().build()
            val toml = project.tomlOf("d = 1979-05-27\nt = 1979-05-27T07:32:00Z").get()
            toml.values["d"] shouldBe LocalDate.of(1979, 5, 27)
            toml.values["t"].shouldBeInstanceOf<OffsetDateTime>()
        }

        test("keeps key order") {
            val project = ProjectBuilder.builder().build()
            project.tomlOf("z = 1\na = 2\nm = 3").get().values.keys.toList() shouldContainExactly listOf("z", "a", "m")
        }

        test("keeps key order in inline tables") {
            val project = ProjectBuilder.builder().build()
            val inline = project.tomlOf("t = { z = 1, a = 2 }").get().values["t"].shouldBeInstanceOf<Map<String, Any?>>()
            inline.keys.toList() shouldContainExactly listOf("z", "a")
        }

        test("values are read-only") {
            val project = ProjectBuilder.builder().build()
            val values = project.tomlOf("l = [1]\n[o]\na = 1").get().values
            shouldThrow<UnsupportedOperationException> { (values as MutableMap<String, Any?>)["b"] = 2 }
            shouldThrow<UnsupportedOperationException> { (values["o"] as MutableMap<String, Any?>)["b"] = 2 }
            shouldThrow<UnsupportedOperationException> { (values["l"] as MutableList<Any?>).add(2) }
        }

        test("tree holds only plain types") {
            val project = ProjectBuilder.builder().build()
            val toml = project.tomlOf(
                """
                s = "x"
                i = 1
                f = 1.5
                b = true
                d = 1979-05-27
                ldt = 1979-05-27T07:32:00
                lt = 07:32:00
                odt = 1979-05-27T07:32:00Z
                arr = [[1, 2], ["a"]]
                inline = { k = "v" }
                [[aot]]
                x = 1
                """.trimIndent()
            ).get()
            toml.shouldBeInstanceOf<java.io.Serializable>()
            assertPlain(toml.values)
        }

        test("empty file gives empty table") {
            val project = ProjectBuilder.builder().build()
            project.tomlOf("").get() shouldBe TomlTable(emptyMap())
        }

        test("missing file is absent") {
            val project = ProjectBuilder.builder().build()
            project.tomlOf(File(tempdir(), "missing.toml")).isPresent shouldBe false
        }

        test("malformed file fails the build listing every error") {
            val project = ProjectBuilder.builder().build()
            val file = tempfile(suffix = ".toml").apply { writeText("a = 1 2\nb = 3\nc = 4 5") }
            val error = shouldThrowAny { project.tomlOf(file).get() }.invalidUserData().shouldNotBeNull()
            error.message shouldContain file.absolutePath
            error.message shouldContain "line 1"
            error.message shouldContain "line 3"
        }

        test("duplicate key fails the build") {
            val project = ProjectBuilder.builder().build()
            val file = tempfile(suffix = ".toml").apply { writeText("a = 1\na = 2") }
            val error = shouldThrowAny { project.tomlOf(file).get() }.invalidUserData().shouldNotBeNull()
            error.message shouldContain file.absolutePath
        }

        test("directory fails the build") {
            val project = ProjectBuilder.builder().build()
            val dir = tempdir()
            val error = shouldThrowAny { project.tomlOf(dir).get() }.invalidUserData().shouldNotBeNull()
            error.message shouldContain dir.absolutePath
        }
    }
}
