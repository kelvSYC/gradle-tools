package com.kelvsyc.gradle.onepassword

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain

class ItemJsonSpec : FunSpec() {
    private fun resource(name: String): String =
        checkNotNull(ItemJsonSpec::class.java.getResource("/$name")) { "missing $name" }.readText()

    private val serverJson = resource("item-server.json")
    private val server = parseItemJson(serverJson)
    private val tricky = parseItemJson(resource("item-tricky.json"))

    private fun OnePasswordItem.read(reference: String): String = resolve(SecretReference.parse(reference))

    init {
        test("parses title, vault name, category and ids") {
            server.title shouldBe "spike-server"
            server.vault shouldBe "gradle-op-spike"
            server.category shouldBe "SERVER"
            server.id shouldBe "vai3wyl5rusorlzugda7b6nhl4"
            server.fields.size shouldBe 11
        }

        test("resolves a field without a section") {
            server.read("op://v/spike-server/password") shouldBe "fake-password"
        }

        test("a field with no value key is empty") {
            server.read("op://v/spike-server/Admin Console/console password") shouldBe ""
        }

        test("matches sections and labels case-insensitively") {
            server.read("op://v/spike-server/admin console/CONSOLE PASSWORD") shouldBe ""
            server.read("op://v/spike-server/Admin Console/ADMIN CONSOLE username") shouldBe ""
            server.read("op://v/spike-server/Hosting Provider/NAME") shouldBe ""
        }

        test("matches a field by id and a section by id") {
            server.read("op://v/spike-server/Admin Console/admin_console_password") shouldBe ""
            server.read("op://v/spike-server/admin_console/admin_console_password") shouldBe ""
        }

        test("a section without a label is named by its id") {
            tricky.field("braces")?.section shouldBe "add more"
            tricky.read("op://v/spike-tricky/add more/braces") shouldBe "fake-zpk2f3incqkvy2b2bifwj2m7sm"
        }

        test("a labelled section is held by its label") {
            server.field("console password")?.section shouldBe "Admin Console"
            server.field("password")?.section shouldBe null
        }

        test("an unknown field throws naming the reference") {
            val e = shouldThrow<OnePasswordException> { server.read("op://v/spike-server/nope") }
            e.message shouldContain "op://v/spike-server/nope"
        }

        test("a field in the wrong section is not found") {
            shouldThrow<OnePasswordException> { server.read("op://v/spike-server/Hosting Provider/password") }
        }

        test("an ambiguous label throws naming the reference") {
            val json = serverJson.replace("\"label\": \"website\"", "\"label\": \"password\"")
            val item = parseItemJson(json)
            val e = shouldThrow<OnePasswordException> { item.read("op://v/spike-server/PASSWORD") }
            e.message shouldContain "op://v/spike-server/PASSWORD"
            e.message shouldContain "ambiguous"
            item.read("op://v/spike-server/Hosting Provider/password") shouldBe ""
            item.read("op://v/spike-server/password") shouldBe "fake-password"
        }

        test("an id match wins over label matches") {
            val json = serverJson.replace("\"label\": \"URL\"", "\"label\": \"password\"")
            parseItemJson(json).read("op://v/spike-server/password") shouldBe "fake-password"
        }

        test("a multi-line value comes back byte-exact") {
            val json = serverJson.replace("fake-password", "line1\\n  line2\\r\\n\\ttail ")
            parseItemJson(json).read("op://v/spike-server/password") shouldBe "line1\n  line2\r\n\ttail "
        }

        test("attribute type returns the field type in lowercase, as op inject does") {
            server.read("op://v/spike-server/password?attribute=type") shouldBe "concealed"
            server.read("op://v/spike-server/username?attribute=type") shouldBe "string"
            server.field("password")?.type shouldBe "CONCEALED"
        }

        test("a present but non-string value throws naming the field, not the value") {
            val json = serverJson.replace("\"value\": \"fake-password\"", "\"value\": 918273645")
            val e = shouldThrow<OnePasswordException> { parseItemJson(json) }
            e.message shouldContain "'password'"
            e.message shouldNotContain "918273645"
        }

        test("a present but non-string totp throws naming the field, not the value") {
            val json = serverJson.replace(
                "\"value\": \"fake-password\",",
                "\"value\": \"fake-password\", \"totp\": {\"code\": \"918273\"},",
            )
            val e = shouldThrow<OnePasswordException> { parseItemJson(json) }
            e.message shouldContain "'password'"
            e.message shouldNotContain "918273"
        }

        test("attribute otp returns the totp value") {
            val json = serverJson.replace(
                "\"value\": \"fake-password\",",
                "\"value\": \"fake-password\", \"totp\": \"123456\",",
            )
            parseItemJson(json).read("op://v/spike-server/password?attribute=otp") shouldBe "123456"
        }

        test("attribute otp on a field without totp throws") {
            shouldThrow<OnePasswordException> { server.read("op://v/spike-server/password?attribute=otp") }
        }

        test("an item reference cannot be resolved as a field") {
            shouldThrow<OnePasswordException> { server.resolve(SecretReference.parseItem("op://v/spike-server")) }
        }

        test("get returns the value and throws when absent or ambiguous") {
            server["password"] shouldBe "fake-password"
            shouldThrow<OnePasswordException> { server["nope"] }
            val ambiguous = parseItemJson(serverJson.replace("\"label\": \"website\"", "\"label\": \"password\""))
            shouldThrow<OnePasswordException> { ambiguous["password2"] }
            shouldThrow<OnePasswordException> { ambiguous["PASSWORD"] }
        }

        test("field returns null when absent") {
            server.field("nope") shouldBe null
            server.field("password", "Hosting Provider") shouldBe null
        }

        test("toString never contains a value") {
            val text = server.toString() + server.fields.joinToString { it.toString() }
            text shouldNotContain "fake-"
            text shouldContain "spike-server"
        }

        test("malformed json throws without echoing the input") {
            val e = shouldThrow<OnePasswordException> { parseItemJson("{\"title\": \"secret-ish") }
            e.message shouldNotContain "secret-ish"
        }

        test("json that is not an item throws") {
            shouldThrow<OnePasswordException> { parseItemJson("{}") }
        }
    }
}
