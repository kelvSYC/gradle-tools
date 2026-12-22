package com.kelvsyc.gradle.google.cloud

import com.kelvsyc.gradle.clients.CredentialReference
import com.kelvsyc.gradle.credentials.GuardEnvironment
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.gradle.api.GradleException
import org.gradle.testfixtures.ProjectBuilder
import java.io.File

class GcpCredentialGuardSpec : FunSpec({
    val project = ProjectBuilder.builder().build()
    val key = File(project.projectDir, "key.json")

    fun params(configure: GcpBuildServiceParams.() -> Unit) =
        project.objects.newInstance(GcpBuildServiceParams::class.java).apply(configure)

    fun reason(
        params: GcpBuildServiceParams,
        env: Map<String, String> = emptyMap(),
        files: Set<File> = emptySet(),
    ): String? = gcpGuardReason(params, GuardEnvironment(env::get, { null }) { it in files })

    test("an unset credential source fails, asking for an explicit one") {
        shouldThrow<GradleException> { reason(params { }) }.message shouldContain "no credential source"
    }

    test("no credentials applies") { reason(params { noCredentials() }).shouldBeNull() }
    test("application default credentials apply") { reason(params { applicationDefault() }).shouldBeNull() }

    test("a service account key file applies when it exists") {
        val p = params { serviceAccount(project.layout.projectDirectory.file("key.json").let { project.provider { it } }) }
        reason(p, files = setOf(key)).shouldBeNull()
    }

    test("a missing service account key file is not applicable") {
        val p = params { serviceAccount(project.layout.projectDirectory.file("key.json").let { project.provider { it } }) }
        reason(p) shouldBe "service account key file $key does not exist"
    }

    test("an unset service account JSON variable is not applicable") {
        reason(params { serviceAccount() }) shouldBe
            "environment variable GOOGLE_APPLICATION_CREDENTIALS_JSON is not set"
    }

    test("an unset access token is not applicable") {
        reason(params { accessToken() }) shouldBe "environment variable GOOGLE_OAUTH2_TOKEN is not set"
    }

    test("a missing external account config file is not applicable") {
        val p = params { externalAccount(project.layout.projectDirectory.file("key.json").let { project.provider { it } }) }
        reason(p) shouldBe "external account config file $key does not exist"
    }

    test("an unset external account config variable is not applicable") {
        reason(params { externalAccount() }) shouldBe "environment variable GOOGLE_EXTERNAL_ACCOUNT_CONFIG is not set"
    }

    test("workload identity applies when its token is set") {
        val p = params { workloadIdentity("aud", CredentialReference.EnvironmentVariable("OIDC")) }
        reason(p, env = mapOf("OIDC" to "t")).shouldBeNull()
        reason(p) shouldBe "environment variable OIDC is not set"
    }

    test("a file mode without a configured file fails") {
        val p = params { credentialSource.set(GcpCredentialSource.SERVICE_ACCOUNT_JSON_FILE) }
        shouldThrow<GradleException> { reason(p) }.message shouldContain "credentialsFile"
    }
})
