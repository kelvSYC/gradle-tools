package com.kelvsyc.gradle.onepassword

import com.kelvsyc.gradle.clients.CredentialReference
import com.kelvsyc.gradle.credentials.GuardEnvironment
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import java.io.File

class OnePasswordGuardValueSourceSpec : FunSpec({
    val token = CredentialReference.EnvironmentVariable("OP_SERVICE_ACCOUNT_TOKEN")

    fun reason(
        opCommand: String = "op",
        tokenRef: CredentialReference? = null,
        env: Map<String, String> = mapOf("PATH" to "/usr/bin"),
        executables: Set<String> = setOf("/usr/bin/op"),
        ci: Boolean = false,
    ): String? = guardReason(opCommand, tokenRef, ci, GuardEnvironment(env::get, { null }) { false }) {
        it.path in executables
    }

    test("op not on PATH is not applicable, even with a token") {
        reason(tokenRef = token, env = mapOf("PATH" to "/usr/bin", "OP_SERVICE_ACCOUNT_TOKEN" to "t"),
            executables = emptySet()) shouldBe "op command 'op' not found"
    }

    test("an absolute opCommand is checked as a file") {
        reason(opCommand = "/opt/op") shouldBe "op command '/opt/op' not found"
        reason(opCommand = "/opt/op", executables = setOf("/opt/op")).shouldBeNull()
    }

    test("token variable unset is not applicable") {
        reason(tokenRef = token) shouldBe "environment variable OP_SERVICE_ACCOUNT_TOKEN is not set"
    }

    test("token variable empty is not applicable") {
        reason(tokenRef = token, env = mapOf("PATH" to "/usr/bin", "OP_SERVICE_ACCOUNT_TOKEN" to "")) shouldBe
            "environment variable OP_SERVICE_ACCOUNT_TOKEN is not set"
    }

    test("token system property unset is not applicable") {
        reason(tokenRef = CredentialReference.SystemProperty("op.token")) shouldBe
            "system property op.token is not set"
    }

    test("token set applies, even on CI") {
        reason(tokenRef = token, env = mapOf("PATH" to "/usr/bin", "OP_SERVICE_ACCOUNT_TOKEN" to "t"), ci = true)
            .shouldBeNull()
    }

    test("a token inherited from the environment applies on CI") {
        reason(env = mapOf("PATH" to "/usr/bin", "OP_SERVICE_ACCOUNT_TOKEN" to "t"), ci = true).shouldBeNull()
    }

    test("an empty inherited token is desktop mode") {
        reason(env = mapOf("PATH" to "/usr/bin", "OP_SERVICE_ACCOUNT_TOKEN" to ""), ci = true) shouldBe
            "desktop app mode on CI"
    }

    test("Connect configured applies on CI") {
        reason(env = mapOf("PATH" to "/usr/bin", "OP_CONNECT_HOST" to "h", "OP_CONNECT_TOKEN" to "t"), ci = true)
            .shouldBeNull()
    }

    test("only a Connect host is desktop mode") {
        reason(env = mapOf("PATH" to "/usr/bin", "OP_CONNECT_HOST" to "h"), ci = true) shouldBe
            "desktop app mode on CI"
    }

    test("desktop mode on CI is not applicable") {
        reason(env = mapOf("PATH" to "/usr/bin"), ci = true) shouldBe "desktop app mode on CI"
    }

    test("CI is decided by the ci parameter, not the CI variable") {
        reason(env = mapOf("PATH" to "/usr/bin", "CI" to "true")).shouldBeNull()
    }

    test("desktop mode off CI applies") {
        reason().shouldBeNull()
    }

    test("PATH entries are searched in order") {
        reason(env = mapOf("PATH" to listOf("/a", "/b").joinToString(File.pathSeparator)), executables = setOf("/b/op"))
            .shouldBeNull()
    }
})
