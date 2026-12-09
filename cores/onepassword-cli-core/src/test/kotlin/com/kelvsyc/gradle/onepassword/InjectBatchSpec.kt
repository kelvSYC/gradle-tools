package com.kelvsyc.gradle.onepassword

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain

class InjectBatchSpec : FunSpec() {
    private val marker = "M"
    private val refA = "op://v/i/a"
    private val refB = "op://v/i/b"

    private fun output(vararg values: String): String =
        values.indices.joinToString("") { "$marker:$it:BEGIN\n${values[it]}\n$marker:$it:END\n" }

    private fun recover(value: String): String =
        InjectBatch(listOf(refA), marker).parse(output(value)).getValue(refA)

    init {
        test("the template holds each reference once") {
            val template = InjectBatch(listOf(refA, refB), marker).template
            template.split("{{ $refA }}").size shouldBe 2
            template.split("{{ $refB }}").size shouldBe 2
        }

        test("parse recovers each value by reference") {
            InjectBatch(listOf(refA, refB), marker).parse(output("one", "two")) shouldBe
                mapOf(refA to "one", refB to "two")
        }

        listOf(
            "a\nb\nc\n",
            "",
            "héllo ✓",
            "x {{ op://v/i/f }} y",
            "BEGIN\nEND\n$marker:BEGIN",
        ).forEach { value ->
            test("recovers ${value.length}-char value exactly") {
                recover(value) shouldBe value
            }
        }

        test("a truncated output throws naming the references and no output") {
            val ex = shouldThrow<OnePasswordException> {
                InjectBatch(listOf(refA, refB), marker).parse(output("s3cret").substringBeforeLast("\n$marker:0:END"))
            }
            ex.message!! shouldContain refA
            ex.message!! shouldContain refB
            ex.message!! shouldNotContain "s3cret"
        }

        test("a malformed output lists at most the first 5 references") {
            val references = (1..8).map { "op://v/i/f$it" }
            val ex = shouldThrow<OnePasswordException> { InjectBatch(references, marker).parse("") }
            ex.message!! shouldContain "op://v/i/f5 … and 3 more"
            ex.message!! shouldNotContain "op://v/i/f6"
        }

        test("a missing begin delimiter throws") {
            shouldThrow<OnePasswordException> { InjectBatch(listOf(refA), marker).parse("") }
        }

        test("the default marker is random") {
            (InjectBatch(listOf(refA)).template == InjectBatch(listOf(refA)).template) shouldBe false
        }
    }
}
