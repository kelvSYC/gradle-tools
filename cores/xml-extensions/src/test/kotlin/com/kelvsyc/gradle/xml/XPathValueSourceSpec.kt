package com.kelvsyc.gradle.xml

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

class XPathValueSourceSpec : FunSpec() {
    private fun Throwable.invalidUserData(): InvalidUserDataException? =
        generateSequence(this) { it.cause }.filterIsInstance<InvalidUserDataException>().firstOrNull()

    init {
        test("extracts value via XPath expression") {
            val project = ProjectBuilder.builder().build()
            val baseFile = tempfile()
            baseFile.writeText("""<project><version>1.0.0</version></project>""")
            val file = project.layout.file(project.providers.provider { baseFile })

            val result = project.providers.xpath(file, "version")

            result.get() shouldBe "1.0.0"
        }

        test("extracts attribute value") {
            val project = ProjectBuilder.builder().build()
            val baseFile = tempfile()
            baseFile.writeText("""<item id="42" name="widget"/>""")
            val file = project.layout.file(project.providers.provider { baseFile })

            val result = project.providers.xpath(file, "@id")

            result.get() shouldBe "42"
        }

        test("extracts descendant value") {
            val project = ProjectBuilder.builder().build()
            val baseFile = tempfile()
            baseFile.writeText("""
                <project>
                    <dependencies>
                        <dependency><groupId>com.example</groupId></dependency>
                    </dependencies>
                </project>
            """.trimIndent())
            val file = project.layout.file(project.providers.provider { baseFile })

            val result = project.providers.xpath(file, "dependencies/dependency/groupId")

            result.get() shouldBe "com.example"
        }

        test("returns absent for non-matching path") {
            val project = ProjectBuilder.builder().build()
            val baseFile = tempfile()
            baseFile.writeText("""<project><name>my-app</name></project>""")
            val file = project.layout.file(project.providers.provider { baseFile })

            val result = project.providers.xpath(file, "nonexistent")

            result.orNull.shouldBeNull()
        }

        test("returns absent for multiple matches") {
            val project = ProjectBuilder.builder().build()
            val baseFile = tempfile()
            baseFile.writeText("""<root><item>a</item><item>b</item></root>""")
            val file = project.layout.file(project.providers.provider { baseFile })

            val result = project.providers.xpath(file, "item")

            result.orNull.shouldBeNull()
        }

        test("returns absent for missing file") {
            val project = ProjectBuilder.builder().build()
            val baseDir = tempdir()
            val file = project.layout.file(project.providers.provider { File(baseDir, "missing.xml") })

            val result = project.providers.xpath(file, "version")

            result.orNull.shouldBeNull()
        }

        test("invalid XML fails the build") {
            val project = ProjectBuilder.builder().build()
            val baseFile = tempfile().apply { writeText("not valid xml <<<") }
            val file = project.layout.file(project.providers.provider { baseFile })

            val error = shouldThrowAny { project.providers.xpath(file, "version").get() }.invalidUserData()
            error.shouldNotBeNull().message shouldContain baseFile.absolutePath
        }

        test("an empty file fails the build") {
            val project = ProjectBuilder.builder().build()
            val baseFile = tempfile().apply { writeText("") }
            val file = project.layout.file(project.providers.provider { baseFile })

            shouldThrowAny { project.providers.xpath(file, "version").get() }.invalidUserData().shouldNotBeNull()
        }

        test("a directory fails the build") {
            val project = ProjectBuilder.builder().build()
            val dir = tempdir()
            val file = project.layout.file(project.providers.provider { dir })

            val error = shouldThrowAny { project.providers.xpath(file, "version").get() }.invalidUserData()
            error.shouldNotBeNull().message shouldContain dir.absolutePath
        }

        test("an invalid XPath expression fails the build") {
            val project = ProjectBuilder.builder().build()
            val baseFile = tempfile().apply { writeText("<root><version>1</version></root>") }
            val file = project.layout.file(project.providers.provider { baseFile })

            val error = shouldThrowAny { project.providers.xpath(file, "version[").get() }.invalidUserData()
            error.shouldNotBeNull().message shouldContain "version["
        }


        test("an unclosed predicate fails the build") {
            val project = ProjectBuilder.builder().build()
            val baseFile = tempfile().apply { writeText("<root><version>1</version></root>") }
            val file = project.layout.file(project.providers.provider { baseFile })

            val error = shouldThrowAny { project.providers.xpath(file, "version[1").get() }.invalidUserData()
            error.shouldNotBeNull().message shouldContain "version[1"
        }
    }
}
