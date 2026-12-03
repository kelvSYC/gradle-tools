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

class XmlValueSourceSpec : FunSpec() {
    private fun Throwable.invalidUserData(): InvalidUserDataException? =
        generateSequence(this) { it.cause }.filterIsInstance<InvalidUserDataException>().firstOrNull()

    init {
        test("parses XML element from file") {
            val project = ProjectBuilder.builder().build()
            val baseFile = tempfile()
            baseFile.writeText("""<project><name>my-app</name></project>""")
            val file = project.layout.file(project.providers.provider { baseFile })

            val result = project.providers.xmlFile(file)
            val value = result.get()

            value.name.localPart shouldBe "project"
            value.element("name")!!.stringValue shouldBe "my-app"
        }

        test("returns absent for missing file") {
            val project = ProjectBuilder.builder().build()
            val baseDir = tempdir()
            val file = project.layout.file(project.providers.provider { File(baseDir, "missing.xml") })

            val result = project.providers.xmlFile(file)

            result.orNull.shouldBeNull()
        }

        test("invalid XML fails the build") {
            val project = ProjectBuilder.builder().build()
            val baseFile = tempfile().apply { writeText("not valid xml <<<") }
            val file = project.layout.file(project.providers.provider { baseFile })

            val error = shouldThrowAny { project.providers.xmlFile(file).get() }.invalidUserData()
            error.shouldNotBeNull().message shouldContain baseFile.absolutePath
        }

        test("an empty file fails the build") {
            val project = ProjectBuilder.builder().build()
            val baseFile = tempfile().apply { writeText("") }
            val file = project.layout.file(project.providers.provider { baseFile })

            shouldThrowAny { project.providers.xmlFile(file).get() }.invalidUserData().shouldNotBeNull()
        }

        test("a directory fails the build") {
            val project = ProjectBuilder.builder().build()
            val dir = tempdir()
            val file = project.layout.file(project.providers.provider { dir })

            val error = shouldThrowAny { project.providers.xmlFile(file).get() }.invalidUserData()
            error.shouldNotBeNull().message shouldContain dir.absolutePath
        }

        test("trailing content after the root element fails the build") {
            val project = ProjectBuilder.builder().build()
            val baseFile = tempfile().apply { writeText("<a/>junk") }
            val file = project.layout.file(project.providers.provider { baseFile })

            val error = shouldThrowAny { project.providers.xmlFile(file).get() }.invalidUserData()
            error.shouldNotBeNull().message shouldContain baseFile.absolutePath
        }

        test("a second root element fails the build") {
            val project = ProjectBuilder.builder().build()
            val baseFile = tempfile().apply { writeText("<a/><b/>") }
            val file = project.layout.file(project.providers.provider { baseFile })

            shouldThrowAny { project.providers.xmlFile(file).get() }.invalidUserData().shouldNotBeNull()
        }

        test("comments and processing instructions after the root element are fine") {
            val project = ProjectBuilder.builder().build()
            val baseFile = tempfile().apply { writeText("<a/>\n<!-- trailing comment -->\n<?pi data?>\n") }
            val file = project.layout.file(project.providers.provider { baseFile })

            project.providers.xmlFile(file).isPresent shouldBe true
        }
    }
}
