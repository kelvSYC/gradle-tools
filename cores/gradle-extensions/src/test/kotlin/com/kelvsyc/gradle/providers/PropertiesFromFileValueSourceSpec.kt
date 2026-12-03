package com.kelvsyc.gradle.providers

import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.engine.spec.tempfile
import io.kotest.matchers.equals.shouldBeEqual
import io.kotest.matchers.maps.shouldBeEmpty
import io.kotest.matchers.maps.shouldHaveSize
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.string.shouldContain
import java.io.File
import org.gradle.api.InvalidUserDataException
import org.gradle.testfixtures.ProjectBuilder

class PropertiesFromFileValueSourceSpec : FunSpec() {
    private fun Throwable.invalidUserData(): InvalidUserDataException? =
        generateSequence(this) { it.cause }.filterIsInstance<InvalidUserDataException>().firstOrNull()

    init {
        test("empty file") {
            val project = ProjectBuilder.builder().build()
            val baseFile = tempfile()
            val file = project.layout.file(project.providers.ofNullable(baseFile))

            val result = project.providers.propertiesFile(file)
            val resultProperties = result.get()

            resultProperties.shouldBeEmpty()
        }

        test("single property") {
            val project = ProjectBuilder.builder().build()
            val baseFile = tempfile()
            baseFile.writeText("foo=bar")
            val file = project.layout.file(project.providers.ofNullable(baseFile))

            val result = project.providers.propertiesFile(file)
            val resultProperties = result.get()

            resultProperties.shouldHaveSize(1)
            resultProperties.getProperty("foo") shouldBeEqual "bar"
        }

        test("malformed unicode fails the build") {
            val project = ProjectBuilder.builder().build()
            val baseFile = tempfile()
            baseFile.writeText("\\ufoo")
            val file = project.layout.file(project.providers.ofNullable(baseFile))

            val error = shouldThrowAny { project.providers.propertiesFile(file).get() }.invalidUserData()
            error.shouldNotBeNull().message shouldContain baseFile.absolutePath
        }

        test("a directory fails the build") {
            val project = ProjectBuilder.builder().build()
            val dir = tempdir()
            val file = project.layout.file(project.providers.ofNullable(dir))

            val error = shouldThrowAny { project.providers.propertiesFile(file).get() }.invalidUserData()
            error.shouldNotBeNull().message shouldContain dir.absolutePath
        }

        test("file not found") {
            val project = ProjectBuilder.builder().build()
            val baseDir = tempdir()
            val file = project.layout.file(project.providers.ofNullable(File(baseDir, "foo.properties")))

            val result = project.providers.propertiesFile(file)
            val resultProperties = result.orNull

            resultProperties.shouldBeNull()
        }
    }
}
