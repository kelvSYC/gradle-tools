package com.kelvsyc.gradle.toml

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import org.gradle.api.InvalidUserDataException
import org.gradle.api.Project
import org.gradle.api.provider.Provider
import org.gradle.testfixtures.ProjectBuilder

class ProviderExtensionsSpec : FunSpec() {
    private val toml = """
        "a.b" = 1
        big = 3000000000
        d = 1979-05-27
        items = ["a", "b"]

        [server]
        host = "h"
        port = 8080
        ratio = 1.5
        debug = true
    """.trimIndent()

    private fun Project.parsed(): Provider<TomlTable> = providers.provider { toml }.parseToml()

    init {
        test("scalar accessors read values") {
            val p = ProjectBuilder.builder().build().parsed()
            p.stringAt("server", "host").get() shouldBe "h"
            p.intAt("server", "port").get() shouldBe 8080
            p.longAt("server", "port").get() shouldBe 8080L
            p.doubleAt("server", "ratio").get() shouldBe 1.5
            p.booleanAt("server", "debug").get() shouldBe true
        }

        test("tableAt and arrayAt read containers") {
            val p = ProjectBuilder.builder().build().parsed()
            p.tableAt("server").stringAt("host").get() shouldBe "h"
            p.arrayAt("items").get() shouldBe listOf("a", "b")
        }

        test("unknown key is absent") {
            val p = ProjectBuilder.builder().build().parsed()
            p.stringAt("server", "nope").isPresent shouldBe false
            p.stringAt("nope", "host").isPresent shouldBe false
        }

        test("type mismatch is absent") {
            val p = ProjectBuilder.builder().build().parsed()
            p.intAt("server", "host").isPresent shouldBe false
            p.booleanAt("server", "port").isPresent shouldBe false
            p.tableAt("items").isPresent shouldBe false
            p.arrayAt("server").isPresent shouldBe false
            p.stringAt("server").isPresent shouldBe false
        }

        test("stringAt gives the text of any scalar") {
            val p = ProjectBuilder.builder().build().parsed()
            p.stringAt("server", "port").get() shouldBe "8080"
            p.stringAt("server", "debug").get() shouldBe "true"
            p.stringAt("d").get() shouldBe "1979-05-27"
        }

        test("array elements are addressed by index") {
            val p = ProjectBuilder.builder().build().parsed()
            p.stringAt("items", "1").get() shouldBe "b"
            p.stringAt("items", "9").isPresent shouldBe false
            p.stringAt("items", "x").isPresent shouldBe false
        }

        test("quoted dotted key is one segment") {
            val p = ProjectBuilder.builder().build().parsed()
            p.intAt("a.b").get() shouldBe 1
            p.intAt("a", "b").isPresent shouldBe false
        }

        test("numeric range and widening") {
            val p = ProjectBuilder.builder().build().parsed()
            p.intAt("big").isPresent shouldBe false
            p.longAt("big").get() shouldBe 3000000000L
            p.doubleAt("server", "port").get() shouldBe 8080.0
        }

        test("parseToml on an absent string is absent") {
            val project = ProjectBuilder.builder().build()
            project.providers.provider<String> { null }.parseToml().isPresent shouldBe false
        }

        test("parseToml on a malformed string fails") {
            val project = ProjectBuilder.builder().build()
            shouldThrow<InvalidUserDataException> { project.providers.provider { "a = " }.parseToml().get() }
        }
    }
}
