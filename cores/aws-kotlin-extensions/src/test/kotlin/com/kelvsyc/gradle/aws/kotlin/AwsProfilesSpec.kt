package com.kelvsyc.gradle.aws.kotlin

import com.kelvsyc.gradle.credentials.GuardEnvironment
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.io.File

class AwsProfilesSpec : FunSpec({
    val home = File("/home/u")

    fun defined(
        name: String,
        files: Map<String, String>,
        env: Map<String, String> = emptyMap(),
    ): Boolean = awsProfileDefined(name, GuardEnvironment(env::get, { null }) { it.path in files }, home) {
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

    test("no files means not defined") {
        defined("dev", emptyMap()) shouldBe false
    }
})
