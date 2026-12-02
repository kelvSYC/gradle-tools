package com.kelvsyc.gradle.jdbc.internal

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe

class SqlScriptSplitterSpec : FunSpec({
    test("no delimiter: the whole file is one statement") {
        SqlScriptSplitter.split("a;\nb;", null) shouldBe listOf(SqlStatement("a;\nb;", 1))
    }

    test("splits on lines that are only the delimiter") {
        SqlScriptSplitter.split("a\nGO\nb\n", "GO") shouldBe listOf(SqlStatement("a", 1), SqlStatement("b", 3))
    }

    test("delimiter match ignores case and surrounding whitespace") {
        SqlScriptSplitter.split("a\n  go  \nb", "GO") shouldBe listOf(SqlStatement("a", 1), SqlStatement("b", 3))
    }

    test("a delimiter inside a line is not a split") {
        SqlScriptSplitter.split("select 1 / 2\n/\nselect 3", "/") shouldBe
            listOf(SqlStatement("select 1 / 2", 1), SqlStatement("select 3", 3))
    }

    test("blank statements are dropped") {
        SqlScriptSplitter.split("\n/\n\n/\na\n/\n", "/") shouldBe listOf(SqlStatement("a", 5))
        SqlScriptSplitter.split("   \n", null).shouldBeEmpty()
    }

    test("a statement starts at its first non-blank line") {
        SqlScriptSplitter.split("\n\nselect 1\n", null) shouldBe listOf(SqlStatement("select 1", 3))
    }

    test("comment-only statements are dropped") {
        SqlScriptSplitter.split("-- seed data, intentionally empty\n", null).shouldBeEmpty()
        SqlScriptSplitter.split("select 1\n/\n-- end\n", "/") shouldBe listOf(SqlStatement("select 1", 1))
    }

    test("a statement with comments and SQL is kept whole") {
        SqlScriptSplitter.split("-- header\nselect 1", null) shouldBe listOf(SqlStatement("-- header\nselect 1", 1))
    }

    test("a leading byte order mark is removed") {
        SqlScriptSplitter.split("\uFEFFselect 1", null) shouldBe listOf(SqlStatement("select 1", 1))
    }
})
