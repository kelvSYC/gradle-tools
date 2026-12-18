package com.kelvsyc.gradle.hashicorp.vault

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import org.gradle.testfixtures.ProjectBuilder

class KvSecretLinkSpec : FunSpec({
    test("the link is described by its path and key") {
        val project = ProjectBuilder.builder().build()
        val service = project.gradle.sharedServices.registerIfAbsent("vault", VaultClientBuildService::class.java) {}

        project.providers.kvSecretLink(service, "secret/build", "token").description shouldBe
            "Vault KV secret 'secret/build' key 'token'"
    }
})
