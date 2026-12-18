package com.kelvsyc.gradle.google.cloud.secretmanager

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import org.gradle.testfixtures.ProjectBuilder

class SecretManagerLinkSpec : FunSpec({
    test("the link is described by its secret and project") {
        val project = ProjectBuilder.builder().build()
        val service = project.gradle.sharedServices.registerIfAbsent(
            "gsm",
            SecretManagerServiceClientBuildService::class.java,
        ) {}

        project.providers.secretManagerLink(service, "my-project", "publish-token").description shouldBe
            "Google Secret Manager secret 'publish-token' in project 'my-project'"
    }
})
