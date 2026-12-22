package com.kelvsyc.gradle.aws.kotlin

import com.kelvsyc.gradle.clients.CredentialReference
import com.kelvsyc.gradle.credentials.GuardEnvironment
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.gradle.api.GradleException
import org.gradle.testfixtures.ProjectBuilder

class AwsCredentialGuardSpec : FunSpec({
    val objects = ProjectBuilder.builder().build().objects
    val keyId = CredentialReference.EnvironmentVariable("AWS_ACCESS_KEY_ID")
    val secret = CredentialReference.EnvironmentVariable("AWS_SECRET_ACCESS_KEY")
    val session = CredentialReference.EnvironmentVariable("AWS_SESSION_TOKEN")

    fun params(configure: AwsBuildServiceParams.() -> Unit) =
        objects.newInstance(AwsBuildServiceParams::class.java).apply(configure)

    fun reason(
        params: AwsBuildServiceParams,
        env: Map<String, String> = emptyMap(),
        profiles: Set<String> = emptySet(),
    ): String? = awsGuardReason(params, GuardEnvironment(env::get, { null }) { false }) { it in profiles }

    test("an unset credential source fails, asking for an explicit one") {
        shouldThrow<GradleException> { reason(params { }) }.message shouldContain "no credential source"
    }

    test("anonymous applies") {
        reason(params { credentialSource.set(AwsCredentialSource.ANONYMOUS) }).shouldBeNull()
    }

    test("the default chain applies") {
        reason(params { credentialSource.set(AwsCredentialSource.DEFAULT_CHAIN) }).shouldBeNull()
    }

    test("static credentials apply when both keys are set") {
        val p = params { staticCredentials(keyId, secret) }
        reason(p, env = mapOf("AWS_ACCESS_KEY_ID" to "a", "AWS_SECRET_ACCESS_KEY" to "s")).shouldBeNull()
    }

    test("static credentials with an unset key are not applicable, naming it") {
        val p = params { staticCredentials(keyId, secret) }
        reason(p, env = mapOf("AWS_SECRET_ACCESS_KEY" to "s")) shouldBe
            "environment variable AWS_ACCESS_KEY_ID is not set"
    }

    test("a configured session token must be set too") {
        val p = params {
            staticCredentials(keyId, secret)
            sessionTokenRef.set(session)
        }
        reason(p, env = mapOf("AWS_ACCESS_KEY_ID" to "a", "AWS_SECRET_ACCESS_KEY" to "s")) shouldBe
            "environment variable AWS_SESSION_TOKEN is not set"
    }

    test("static literal credentials apply") {
        val p = params { staticCredentials(CredentialReference.Literal("a"), CredentialReference.Literal("s")) }
        reason(p).shouldBeNull()
    }

    test("static credentials without a configured key fail") {
        val p = params { credentialSource.set(AwsCredentialSource.STATIC) }
        shouldThrow<GradleException> { reason(p) }.message shouldContain "accessKeyIdRef"
    }

    test("a defined profile applies") {
        reason(params { profileCredentials("dev") }, profiles = setOf("dev")).shouldBeNull()
    }

    test("an undefined profile is not applicable") {
        reason(params { profileCredentials("dev") }) shouldBe "AWS profile 'dev' is not defined"
    }
})
