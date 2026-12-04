package com.kelvsyc.gradle.snakeyaml

import com.kelvsyc.kotlin.snakeyaml.YamlMapping
import com.kelvsyc.kotlin.snakeyaml.YamlScalar
import com.kelvsyc.kotlin.snakeyaml.YamlSequence
import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.engine.spec.tempfile
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import org.gradle.api.InvalidUserDataException
import org.gradle.testfixtures.ProjectBuilder
import java.io.File

class YamlValueSourceSpec : FunSpec() {
    private fun Throwable.invalidUserData(): InvalidUserDataException? =
        generateSequence(this) { it.cause }.filterIsInstance<InvalidUserDataException>().firstOrNull()

    init {
        test("parses YAML mapping from file") {
            val project = ProjectBuilder.builder().build()
            val baseFile = tempfile()
            baseFile.writeText(
                """
                name: Alice
                age: "30"
                """.trimIndent()
            )
            val file = project.layout.file(project.providers.provider { baseFile })

            val result = project.providers.yamlFile(file)
            val value = result.get()

            value.shouldBeInstanceOf<YamlMapping>()
            value["name"] shouldBe YamlScalar("Alice")
        }

        test("parses YAML sequence from file") {
            val project = ProjectBuilder.builder().build()
            val baseFile = tempfile()
            baseFile.writeText(
                """
                - alpha
                - beta
                - gamma
                """.trimIndent()
            )
            val file = project.layout.file(project.providers.provider { baseFile })

            val result = project.providers.yamlFile(file)
            val value = result.get()

            value.shouldBeInstanceOf<YamlSequence>()
            value.shouldBeInstanceOf<YamlSequence>().elements[1] shouldBe YamlScalar("beta")
        }

        test("returns absent for missing file") {
            val project = ProjectBuilder.builder().build()
            val baseDir = tempdir()
            val file = project.layout.file(project.providers.provider { File(baseDir, "missing.yaml") })

            val result = project.providers.yamlFile(file)

            result.orNull.shouldBeNull()
        }

        test("invalid YAML fails the build") {
            val project = ProjectBuilder.builder().build()
            val baseFile = tempfile()
            baseFile.writeText(
                """
                key: [unclosed
                """.trimIndent()
            )
            val file = project.layout.file(project.providers.provider { baseFile })

            val error = shouldThrowAny { project.providers.yamlFile(file).get() }.invalidUserData()
            error.shouldNotBeNull().message shouldContain baseFile.absolutePath
        }

        test("a directory fails the build") {
            val project = ProjectBuilder.builder().build()
            val dir = tempdir()
            val file = project.layout.file(project.providers.provider { dir })

            val error = shouldThrowAny { project.providers.yamlFile(file).get() }.invalidUserData()
            error.shouldNotBeNull().message shouldContain dir.absolutePath
        }

        test("an empty file is absent, being a YAML null document") {
            val project = ProjectBuilder.builder().build()
            val baseFile = tempfile().apply { writeText("") }
            val file = project.layout.file(project.providers.provider { baseFile })

            project.providers.yamlFile(file).isPresent shouldBe false
        }

        test("a duplicate key fails the build") {
            val project = ProjectBuilder.builder().build()
            val baseFile = tempfile().apply { writeText("a: 1\na: 2") }
            val file = project.layout.file(project.providers.provider { baseFile })

            val error = shouldThrowAny { project.providers.yamlFile(file).get() }.invalidUserData()
            error.shouldNotBeNull().message shouldContain baseFile.absolutePath
        }
    }
}
