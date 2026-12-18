package com.kelvsyc.gradle.azure

import com.kelvsyc.gradle.clients.CredentialReference
import com.kelvsyc.gradle.credentials.GuardEnvironment
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.gradle.api.GradleException
import org.gradle.testfixtures.ProjectBuilder

class AzureCredentialGuardSpec : FunSpec({
    val objects = ProjectBuilder.builder().build().objects

    fun params(configure: AzureBuildServiceParams.() -> Unit) =
        objects.newInstance(AzureBuildServiceParams::class.java).apply(configure)

    fun reason(params: AzureBuildServiceParams, env: Map<String, String> = emptyMap()): String? =
        azureGuardReason(params, GuardEnvironment(env::get, { null }) { false })

    test("an unset credential source fails, asking for an explicit one") {
        shouldThrow<GradleException> { reason(params { }) }.message shouldContain "no credential source"
    }

    test("no credentials applies") { reason(params { noCredentials() }).shouldBeNull() }
    test("the default credential applies") { reason(params { defaultCredential() }).shouldBeNull() }
    test("managed identity applies") { reason(params { managedIdentity() }).shouldBeNull() }

    test("a client secret applies when its reference is set") {
        reason(params { clientSecret("t", "c") }, env = mapOf("AZURE_CLIENT_SECRET" to "s")).shouldBeNull()
    }

    test("an unset client secret is not applicable, naming it") {
        reason(params { clientSecret("t", "c") }) shouldBe "environment variable AZURE_CLIENT_SECRET is not set"
    }

    test("an unset SAS token is not applicable") {
        reason(params { sasToken() }) shouldBe "environment variable AZURE_STORAGE_SAS_TOKEN is not set"
    }

    test("an unset account key is not applicable") {
        reason(params { sharedKey("acct") }) shouldBe "environment variable AZURE_STORAGE_ACCOUNT_KEY is not set"
    }

    test("a literal client secret applies") {
        reason(params { clientSecret("t", "c", CredentialReference.Literal("s")) }).shouldBeNull()
    }

    test("a client secret mode without a configured reference fails") {
        val p = params { credentialSource.set(AzureCredentialSource.CLIENT_SECRET) }
        shouldThrow<GradleException> { reason(p) }.message shouldContain "clientSecretRef"
    }
})
