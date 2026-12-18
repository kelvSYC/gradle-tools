package com.kelvsyc.gradle.hashicorp.vault

import com.kelvsyc.gradle.credentials.GuardEnvironment
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.gradle.api.GradleException
import org.gradle.testfixtures.ProjectBuilder
import java.io.File

class VaultCredentialGuardSpec : FunSpec({
    val objects = ProjectBuilder.builder().build().objects

    fun params(configure: VaultBuildServiceParams.() -> Unit) =
        objects.newInstance(VaultBuildServiceParams::class.java).apply(configure)

    fun reason(
        params: VaultBuildServiceParams,
        env: Map<String, String> = emptyMap(),
        files: Set<String> = emptySet(),
    ): String? = vaultGuardReason(params, GuardEnvironment(env::get, { null }) { it.path in files })

    test("an unset credential source fails, asking for an explicit one") {
        shouldThrow<GradleException> { reason(params { }) }.message shouldContain "no credential source"
    }

    test("a token applies when it is set") {
        reason(params { tokenAuth() }, env = mapOf("VAULT_TOKEN" to "t")).shouldBeNull()
    }

    test("an unset token is not applicable") {
        reason(params { tokenAuth() }) shouldBe "environment variable VAULT_TOKEN is not set"
    }

    test("an unset AppRole secret ID is not applicable") {
        reason(params { appRoleAuth("role") }) shouldBe "environment variable VAULT_SECRET_ID is not set"
    }

    test("an unset GCP JWT is not applicable") {
        reason(params { gcpAuth() }) shouldBe "environment variable GOOGLE_OAUTH2_TOKEN is not set"
    }

    test("Kubernetes applies when the service account token file exists") {
        reason(params { kubernetesAuth("role", "/t") }, files = setOf("/t")).shouldBeNull()
    }

    test("Kubernetes without the token file is not applicable") {
        reason(params { kubernetesAuth("role", "/t") }) shouldBe
            "Kubernetes service account token ${File("/t")} does not exist"
    }

    test("Azure MSI applies") { reason(params { azureMsiAuth() }).shouldBeNull() }
    test("AWS IAM applies") { reason(params { awsIamAuth() }).shouldBeNull() }

    test("token mode without a configured reference fails") {
        val p = params { credentialSource.set(VaultCredentialSource.TOKEN) }
        shouldThrow<GradleException> { reason(p) }.message shouldContain "tokenRef"
    }
})
