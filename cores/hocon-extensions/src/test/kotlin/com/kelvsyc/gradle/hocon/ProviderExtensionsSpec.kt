package com.kelvsyc.gradle.hocon

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import org.gradle.api.InvalidUserDataException
import org.gradle.api.Project
import org.gradle.api.provider.Provider
import org.gradle.testfixtures.ProjectBuilder

class ProviderExtensionsSpec : FunSpec() {
    private val hocon = """
        "a.b" = 1
        big = 3000000000
        items = [a, b]
        n = null
        server {
          host = h
          port = 8080
          ratio = 1.5
          debug = "yes"
          off = off
          portText = "8081"
        }
    """.trimIndent()

    private fun Project.parsed(): Provider<HoconObject> = providers.provider { hocon }.parseHocon()

    init {
        test("scalar accessors read values") {
            val p = ProjectBuilder.builder().build().parsed()
            p.stringAt("server", "host").get() shouldBe "h"
            p.intAt("server", "port").get() shouldBe 8080
            p.longAt("server", "port").get() shouldBe 8080L
            p.doubleAt("server", "ratio").get() shouldBe 1.5
        }

        test("objectAt and listAt read containers") {
            val p = ProjectBuilder.builder().build().parsed()
            p.objectAt("server").stringAt("host").get() shouldBe "h"
            p.listAt("items").get() shouldBe listOf("a", "b")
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
            p.objectAt("items").isPresent shouldBe false
            p.listAt("server").isPresent shouldBe false
            p.stringAt("server").isPresent shouldBe false
        }

        test("HOCON conversions apply to strings") {
            val p = ProjectBuilder.builder().build().parsed()
            p.booleanAt("server", "debug").get() shouldBe true
            p.booleanAt("server", "off").get() shouldBe false
            p.intAt("server", "portText").get() shouldBe 8081
            p.stringAt("server", "port").get() shouldBe "8080"
        }

        test("stringAt keeps the original text of numbers") {
            val p = ProjectBuilder.builder().build().providers.provider { "version = 1.10\nid = 007" }.parseHocon()
            p.stringAt("version").get() shouldBe "1.10"
            p.stringAt("id").get() shouldBe "007"
            p.doubleAt("version").get() shouldBe 1.1
            p.intAt("id").get() shouldBe 7
        }

        test("null is absent") {
            val p = ProjectBuilder.builder().build().parsed()
            p.stringAt("n").isPresent shouldBe false
        }

        test("list elements are addressed by index") {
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

        test("parseHocon on an absent string is absent") {
            val project = ProjectBuilder.builder().build()
            project.providers.provider<String> { null }.parseHocon().isPresent shouldBe false
        }

        test("parseHocon on a malformed string fails") {
            val project = ProjectBuilder.builder().build()
            shouldThrow<InvalidUserDataException> { project.providers.provider { "a = {" }.parseHocon().get() }
        }
    }
}
