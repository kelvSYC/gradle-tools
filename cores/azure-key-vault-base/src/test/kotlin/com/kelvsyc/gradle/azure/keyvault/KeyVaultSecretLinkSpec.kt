package com.kelvsyc.gradle.azure.keyvault

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import org.gradle.testfixtures.ProjectBuilder

class KeyVaultSecretLinkSpec : FunSpec({
    test("the link is described by its secret name") {
        val project = ProjectBuilder.builder().build()
        val service = project.gradle.sharedServices.registerIfAbsent("kv", SecretClientBuildService::class.java) {}

        project.providers.keyVaultSecretLink(service, "publish-token").description shouldBe
            "Azure Key Vault secret 'publish-token'"
    }
})
