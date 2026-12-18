package com.kelvsyc.gradle.aws.kotlin

import com.kelvsyc.gradle.credentials.GuardEnvironment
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

class AwsProfilesSpec : FunSpec({
    val home = File("/home/u")

    fun defined(
        name: String,
        files: Map<String, String>,
        env: Map<String, String> = emptyMap(),
        properties: Map<String, String> = emptyMap(),
    ): Boolean = awsProfileDefined(name, GuardEnvironment(env::get, properties::get) { it.path in files }, home) {
        files[it.path]
    }

    test("a profile section in the config file is defined") {
        defined("dev", mapOf("/home/u/.aws/config" to "[profile dev]\nregion = x\n")) shouldBe true
    }

    test("default is [default] in the config file") {
        defined("default", mapOf("/home/u/.aws/config" to "[default]\n")) shouldBe true
    }

    test("a section in the credentials file is defined") {
        defined("dev", mapOf("/home/u/.aws/credentials" to "[dev]\naws_access_key_id = a\n")) shouldBe true
    }

    test("a bare section in the config file is not a profile") {
        defined("dev", mapOf("/home/u/.aws/config" to "[dev]\n")) shouldBe false
    }

    test("whitespace inside the brackets is tolerated") {
        defined("dev", mapOf("/home/u/.aws/config" to "  [ profile  dev ]  \n")) shouldBe true
    }

    test("AWS_CONFIG_FILE overrides the config file location") {
        val files = mapOf("/etc/aws" to "[profile dev]\n", "/home/u/.aws/config" to "")
        defined("dev", files, env = mapOf("AWS_CONFIG_FILE" to "/etc/aws")) shouldBe true
    }

    test("AWS_SHARED_CREDENTIALS_FILE overrides the credentials file location") {
        defined("dev", mapOf("/etc/creds" to "[dev]\n"), env = mapOf("AWS_SHARED_CREDENTIALS_FILE" to "/etc/creds")) shouldBe
            true
    }

    test("a trailing comment on a section line is ignored") {
        defined("dev", mapOf("/home/u/.aws/config" to "[profile dev] # work account\n")) shouldBe true
        defined("dev", mapOf("/home/u/.aws/credentials" to "[dev] ; ci\n")) shouldBe true
    }

    test("the aws.configFile system property overrides AWS_CONFIG_FILE") {
        val files = mapOf("/etc/aws" to "[profile dev]\n")
        defined("dev", files, env = mapOf("AWS_CONFIG_FILE" to "/x"), properties = mapOf("aws.configFile" to "/etc/aws")) shouldBe
            true
    }

    test("the aws.sharedCredentialsFile system property sets the credentials file") {
        defined("dev", mapOf("/etc/creds" to "[dev]\n"), properties = mapOf("aws.sharedCredentialsFile" to "/etc/creds")) shouldBe
            true
    }

    test("a leading ~ in a file location is the home directory") {
        defined("dev", mapOf("/home/u/cfg" to "[profile dev]\n"), env = mapOf("AWS_CONFIG_FILE" to "~/cfg")) shouldBe true
    }

    test("the home directory is HOME, else user.home") {
        val home = { env: Map<String, String>, properties: Map<String, String> ->
            awsHome(GuardEnvironment(env::get, properties::get) { false })
        }
        home(mapOf("HOME" to "/h"), mapOf("user.home" to "/u")) shouldBe File("/h")
        home(emptyMap(), mapOf("user.home" to "/u")) shouldBe File("/u")
    }

    test("a profile file that does not exist reads as absent") {
        readProfileFile(File(tempdir(), "config")).shouldBeNull()
    }

    test("an existing profile file is read") {
        readProfileFile(tempfile().apply { writeText("[dev]") }) shouldBe "[dev]"
    }

    test("a profile file that exists but cannot be read fails, naming the file") {
        // A directory cannot be read as a file whatever the user's permissions, root included.
        val unreadable = tempdir()

        val e = shouldThrow<GradleException> { readProfileFile(unreadable) }
        e.message shouldContain unreadable.path
        e.cause.shouldBeInstanceOf<IOException>()
    }

    test("an unreadable profile file is not treated as an undefined profile") {
        val environment = GuardEnvironment({ null }, { null }) { false }

        shouldThrow<GradleException> {
            awsProfileDefined("dev", environment, home) { throw GradleException("unreadable") }
        }
    }

    test("no files means not defined") {
        defined("dev", emptyMap()) shouldBe false
    }
})
