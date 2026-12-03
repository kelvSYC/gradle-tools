package com.kelvsyc.gradle.moshi

import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.engine.spec.tempfile
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import java.io.File
import org.gradle.api.InvalidUserDataException
import org.gradle.testfixtures.ProjectBuilder

class JsonPathValueSourceSpec : FunSpec() {
    private fun Throwable.invalidUserData(): InvalidUserDataException? =
        generateSequence(this) { it.cause }.filterIsInstance<InvalidUserDataException>().firstOrNull()

    init {
        test("extracts string value by path") {
            val project = ProjectBuilder.builder().build()
            val baseFile = tempfile()
            baseFile.writeText("""{"user": {"name": "Bob"}}""")
            val file = project.layout.file(project.providers.provider { baseFile })

            val result = project.providers.jsonPath(file, "$.user.name")

            result.get() shouldBe "Bob"
        }

        test("extracts number as string") {
            val project = ProjectBuilder.builder().build()
            val baseFile = tempfile()
            baseFile.writeText("""{"version": 42}""")
            val file = project.layout.file(project.providers.provider { baseFile })

            val result = project.providers.jsonPath(file, "$.version")

            result.get() shouldBe "42.0"
        }

        test("extracts boolean as string") {
            val project = ProjectBuilder.builder().build()
            val baseFile = tempfile()
            baseFile.writeText("""{"enabled": true}""")
            val file = project.layout.file(project.providers.provider { baseFile })

            val result = project.providers.jsonPath(file, "$.enabled")

            result.get() shouldBe "true"
        }

        test("returns absent for missing path") {
            val project = ProjectBuilder.builder().build()
            val baseFile = tempfile()
            baseFile.writeText("""{"name": "Alice"}""")
            val file = project.layout.file(project.providers.provider { baseFile })

            val result = project.providers.jsonPath(file, "$.missing")

            result.orNull.shouldBeNull()
        }

        test("returns absent for missing file") {
            val project = ProjectBuilder.builder().build()
            val baseDir = tempdir()
            val file = project.layout.file(project.providers.provider { File(baseDir, "missing.json") })

            val result = project.providers.jsonPath(file, "$.name")

            result.orNull.shouldBeNull()
        }

        test("returns absent for null value") {
            val project = ProjectBuilder.builder().build()
            val baseFile = tempfile()
            baseFile.writeText("""{"value": null}""")
            val file = project.layout.file(project.providers.provider { baseFile })

            val result = project.providers.jsonPath(file, "$.value")

            result.orNull.shouldBeNull()
        }

        test("invalid JSON fails the build") {
            val project = ProjectBuilder.builder().build()
            val baseFile = tempfile().apply { writeText("not valid json {{{") }
            val file = project.layout.file(project.providers.provider { baseFile })

            val error = shouldThrowAny { project.providers.jsonPath(file, "$.name").get() }.invalidUserData()
            error.shouldNotBeNull().message shouldContain baseFile.absolutePath
        }

        test("an invalid path expression fails the build") {
            val project = ProjectBuilder.builder().build()
            val baseFile = tempfile().apply { writeText("""{"name": "x"}""") }
            val file = project.layout.file(project.providers.provider { baseFile })

            val error = shouldThrowAny { project.providers.jsonPath(file, "name[").get() }.invalidUserData()
            error.shouldNotBeNull().message shouldContain "name["
        }
    }
}
