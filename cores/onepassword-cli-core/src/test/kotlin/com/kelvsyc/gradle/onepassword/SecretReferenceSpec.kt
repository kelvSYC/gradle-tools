package com.kelvsyc.gradle.onepassword

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain

class SecretReferenceSpec : FunSpec() {
    init {
        context("SecretReference.parse") {
            test("parses vault, item and field") {
                val ref = SecretReference.parse("op://vault/item/field")
                ref.vault shouldBe "vault"
                ref.item shouldBe "item"
                ref.section shouldBe null
                ref.field shouldBe "field"
                ref.attribute shouldBe null
            }

            test("parses a section and names with spaces") {
                val ref = SecretReference.parse("op://Dev Vault/My Item/Admin Console/console password")
                ref.vault shouldBe "Dev Vault"
                ref.item shouldBe "My Item"
                ref.section shouldBe "Admin Console"
                ref.field shouldBe "console password"
            }

            test("parses the otp attribute") {
                val ref = SecretReference.parse("op://v/i/one-time password?attribute=otp")
                ref.field shouldBe "one-time password"
                ref.attribute shouldBe "otp"
            }

            test("itemReference drops section and field") {
                SecretReference.parse("op://v/i/s/f").itemReference shouldBe "op://v/i"
            }

            listOf(
                "",
                "op://v",
                "op://v/i",
                "http://v/i/f",
                "op://v//f",
                "op://v/i/s/f/extra",
                "op://v/i/f?attribute=bogus",
                "op://v/i/f?",
            ).forEach { input ->
                test("rejects '$input'") {
                    val e = shouldThrow<OnePasswordException> { SecretReference.parse(input) }
                    e.message shouldContain input
                }
            }
        }

        context("SecretReference.parseItem") {
            test("accepts an item reference") {
                val ref = SecretReference.parseItem("op://v/i")
                ref.vault shouldBe "v"
                ref.item shouldBe "i"
                ref.field shouldBe null
            }

            test("rejects a field reference") {
                shouldThrow<OnePasswordException> { SecretReference.parseItem("op://v/i/f") }
            }

            listOf("op://v/i?attribute=type", "op://v/i?", "op://v/i?x").forEach { input ->
                test("rejects a query in '$input'") {
                    val e = shouldThrow<OnePasswordException> { SecretReference.parseItem(input) }
                    e.message shouldContain "Invalid 1Password secret reference '$input'"
                }
            }
        }
    }
}
