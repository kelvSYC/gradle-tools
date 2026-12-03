package com.kelvsyc.gradle.moshi

import com.kelvsyc.kotlin.moshi.JsonObject
import com.kelvsyc.kotlin.moshi.JsonString
import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.engine.spec.tempfile
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import java.io.File
import org.gradle.api.InvalidUserDataException
import org.gradle.testfixtures.ProjectBuilder

class JsonValueSourceSpec : FunSpec() {
    private fun Throwable.invalidUserData(): InvalidUserDataException? =
        generateSequence(this) { it.cause }.filterIsInstance<InvalidUserDataException>().firstOrNull()

    init {
        test("parses JSON object from file") {
            val project = ProjectBuilder.builder().build()
            val baseFile = tempfile()
            baseFile.writeText("""{"name": "Alice", "age": 30}""")
            val file = project.layout.file(project.providers.provider { baseFile })

            val result = project.providers.jsonFile(file)
            val value = result.get()

            value.shouldBeInstanceOf<JsonObject>()
            value["name"] shouldBe JsonString("Alice")
        }

        test("returns absent for missing file") {
            val project = ProjectBuilder.builder().build()
            val baseDir = tempdir()
            val file = project.layout.file(project.providers.provider { File(baseDir, "missing.json") })

            val result = project.providers.jsonFile(file)

            result.orNull.shouldBeNull()
        }

        test("invalid JSON fails the build") {
            val project = ProjectBuilder.builder().build()
            val baseFile = tempfile().apply { writeText("not valid json {{{") }
            val file = project.layout.file(project.providers.provider { baseFile })

            val error = shouldThrowAny { project.providers.jsonFile(file).get() }.invalidUserData()
            error.shouldNotBeNull().message shouldContain baseFile.absolutePath
        }

        test("an empty file fails the build") {
            val project = ProjectBuilder.builder().build()
            val baseFile = tempfile().apply { writeText("") }
            val file = project.layout.file(project.providers.provider { baseFile })

            shouldThrowAny { project.providers.jsonFile(file).get() }.invalidUserData().shouldNotBeNull()
        }

        test("a directory fails the build") {
            val project = ProjectBuilder.builder().build()
            val dir = tempdir()
            val file = project.layout.file(project.providers.provider { dir })

            val error = shouldThrowAny { project.providers.jsonFile(file).get() }.invalidUserData()
            error.shouldNotBeNull().message shouldContain dir.absolutePath
        }

        test("trailing content after the JSON value fails the build") {
            val project = ProjectBuilder.builder().build()
            val baseFile = tempfile().apply { writeText("{\"a\": 1} garbage") }
            val file = project.layout.file(project.providers.provider { baseFile })

            val error = shouldThrowAny { project.providers.jsonFile(file).get() }.invalidUserData()
            error.shouldNotBeNull().message shouldContain baseFile.absolutePath
        }

        test("a second JSON value fails the build") {
            val project = ProjectBuilder.builder().build()
            val baseFile = tempfile().apply { writeText("{\"a\": 1}{\"b\": 2}") }
            val file = project.layout.file(project.providers.provider { baseFile })

            shouldThrowAny { project.providers.jsonFile(file).get() }.invalidUserData().shouldNotBeNull()
        }
    }
}
