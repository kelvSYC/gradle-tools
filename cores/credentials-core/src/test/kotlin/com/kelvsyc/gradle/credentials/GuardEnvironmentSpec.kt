package com.kelvsyc.gradle.credentials

import com.kelvsyc.gradle.clients.CredentialReference
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import java.io.File

class GuardEnvironmentSpec : FunSpec({
    fun environment(
        env: Map<String, String> = emptyMap(),
        properties: Map<String, String> = emptyMap(),
        files: Set<String> = emptySet(),
    ) = GuardEnvironment(env::get, properties::get) { it.path in files }

    val a = CredentialReference.EnvironmentVariable("A")
    val b = CredentialReference.EnvironmentVariable("B")

    test("an unset environment variable is missing") {
        environment().missing(a) shouldBe "environment variable A is not set"
    }

    test("an empty environment variable is missing") {
        environment(env = mapOf("A" to "")).missing(a) shouldBe "environment variable A is not set"
    }

    test("a set environment variable is not missing") {
        environment(env = mapOf("A" to "x")).missing(a).shouldBeNull()
    }

    test("an unset system property is missing") {
        environment().missing(CredentialReference.SystemProperty("p")) shouldBe "system property p is not set"
    }

    test("a set system property is not missing") {
        environment(properties = mapOf("p" to "x")).missing(CredentialReference.SystemProperty("p")).shouldBeNull()
    }

    test("a literal is never missing") {
        environment().missing(CredentialReference.Literal("x")).shouldBeNull()
    }

    test("missingAll joins every missing reference") {
        environment().missingAll(a, b) shouldBe "environment variable A is not set; environment variable B is not set"
    }

    test("missingAll accepts a list") {
        environment(env = mapOf("A" to "x")).missingAll(listOf(a, b)) shouldBe "environment variable B is not set"
    }

    test("missingAll is null when every reference is set") {
        environment(env = mapOf("A" to "x", "B" to "y")).missingAll(a, b).shouldBeNull()
    }

    test("a file that does not exist is missing") {
        environment().missingFile("credentials file", File("/x")) shouldBe "credentials file /x does not exist"
    }

    test("an existing file is not missing") {
        environment(files = setOf("/x")).missingFile("credentials file", File("/x")).shouldBeNull()
    }
})
