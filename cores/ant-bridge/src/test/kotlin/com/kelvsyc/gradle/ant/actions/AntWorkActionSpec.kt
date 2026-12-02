package com.kelvsyc.gradle.ant.actions

import com.kelvsyc.gradle.ant.AntExecutionException
import com.kelvsyc.gradle.ant.AntNode
import com.kelvsyc.gradle.ant.TestAnt
import com.kelvsyc.gradle.ant.internal.PropertiesFiles
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.gradle.testfixtures.ProjectBuilder
import java.io.File

class AntWorkActionSpec : FunSpec({
    fun action(
        nodes: List<AntNode>,
        baseDir: File,
        resultProperties: Set<String> = emptySet(),
        resultFile: File? = null,
        extraClasspath: List<File> = emptyList()
    ): AntWorkAction {
        val project = ProjectBuilder.builder().build()
        val params = project.objects.newInstance(AntWorkAction.Parameters::class.java)
        params.nodes.set(nodes)
        params.antClasspath.from(TestAnt.classpath, extraClasspath)
        params.baseDirectory.set(baseDir)
        params.resultProperties.set(resultProperties)
        resultFile?.let { params.resultFile.set(it) }
        return object : AntWorkAction() {
            override fun getParameters() = params
        }
    }

    test("executes the nodes against the base directory") {
        val baseDir = tempdir()
        action(listOf(AntNode("mkdir", null, mapOf("dir" to "made"), null, emptyList())), baseDir).execute()
        baseDir.resolve("made").isDirectory.shouldBeTrue()
    }

    test("failure propagates as AntExecutionException") {
        val baseDir = tempdir()
        val failing = AntNode("fail", null, mapOf("message" to "boom"), null, emptyList())
        val e = shouldThrow<AntExecutionException> { action(listOf(failing), baseDir).execute() }
        e.message shouldContain "boom"
    }

    test("writes requested results to the result file") {
        val baseDir = tempdir()
        val file = File(baseDir, "out/results.properties")
        val node = AntNode("property", null, mapOf("name" to "rev", "value" to "abc"), null, emptyList())
        action(listOf(node), baseDir, setOf("rev", "missing"), file).execute()
        PropertiesFiles.read(file) shouldBe mapOf("rev" to "abc")
    }

    test("without a result file nothing is written") {
        val baseDir = tempdir()
        val node = AntNode("property", null, mapOf("name" to "rev", "value" to "abc"), null, emptyList())
        action(listOf(node), baseDir, setOf("rev")).execute()
        baseDir.listFiles().orEmpty().toList() shouldBe emptyList()
    }

    test("<sql> finds a JDBC driver on the Ant classpath") {
        val baseDir = tempdir()
        val url = "jdbc:h2:file:" + baseDir.resolve("db").absolutePath
        val sql = AntNode(
            "sql",
            null,
            mapOf("driver" to "org.h2.Driver", "url" to url, "userid" to "sa", "password" to "", "output" to "out.txt",
                "print" to "true", "showheaders" to "false"),
            "create table t (x int);\ninsert into t values (42);\nselect x from t;",
            emptyList()
        )
        action(listOf(sql), baseDir, extraClasspath = TestAnt.h2Classpath).execute()
        baseDir.resolve("out.txt").readText() shouldContain "42"
    }
})
