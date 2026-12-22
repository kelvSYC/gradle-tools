package com.kelvsyc.gradle.credentials

import com.kelvsyc.gradle.clients.CredentialReference
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.engine.spec.tempfile
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import org.gradle.api.GradleException
import java.io.File
import java.io.IOException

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

    test("on the real file system, a file that does not exist is missing") {
        val file = File(tempdir(), "key.json")

        GuardEnvironment.SYSTEM.missingFile("key file", file) shouldBe "key file $file does not exist"
    }

    test("on the real file system, an existing file is not missing") {
        GuardEnvironment.SYSTEM.missingFile("key file", tempfile()).shouldBeNull()
    }

    test("a location that cannot be examined fails instead of counting as missing") {
        // A path below a regular file: not "no such file", whatever the user's permissions, root included.
        val file = File(tempfile(), "key.json")

        val e = shouldThrow<GradleException> { GuardEnvironment.SYSTEM.missingFile("key file", file) }
        e.message shouldContain file.path
        e.cause.shouldBeInstanceOf<IOException>()
    }

    test("a file in an unreadable directory fails instead of counting as missing") {
        val dir = tempdir()
        val file = File(dir, "key.json").apply { writeText("{}") }
        dir.setExecutable(false)
        try {
            // Root can read it anyway, and then it is simply not missing.
            if (!file.exists()) {
                shouldThrow<GradleException> { GuardEnvironment.SYSTEM.missingFile("key file", file) }
            }
        } finally {
            dir.setExecutable(true)
        }
    }

    test("an existing file that cannot be read fails, naming it") {
        val file = tempfile()
        file.setReadable(false)

        // Root can read it anyway.
        if (!file.canRead()) {
            shouldThrow<GradleException> { GuardEnvironment.SYSTEM.missingFile("key file", file) }
                .message shouldContain file.path
        }
    }
})
