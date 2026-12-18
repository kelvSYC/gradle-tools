package com.kelvsyc.gradle.aws.kotlin.secretsmanager

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import org.gradle.testfixtures.ProjectBuilder

class SecretsManagerLinkSpec : FunSpec({
    test("the link is described by its secret name") {
        val project = ProjectBuilder.builder().build()
        val service = project.gradle.sharedServices.registerIfAbsent("sm", SecretsManagerClientBuildService::class.java) {}

        project.providers.secretsManagerLink(service, "publish/token").description shouldBe
            "AWS Secrets Manager secret 'publish/token'"
    }
})
