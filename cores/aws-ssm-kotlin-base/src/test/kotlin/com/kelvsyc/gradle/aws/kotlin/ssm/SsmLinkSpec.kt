package com.kelvsyc.gradle.aws.kotlin.ssm

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import org.gradle.testfixtures.ProjectBuilder

class SsmLinkSpec : FunSpec({
    test("the link is described by its parameter name") {
        val project = ProjectBuilder.builder().build()
        val service = project.gradle.sharedServices.registerIfAbsent("ssm", SsmClientBuildService::class.java) {}

        project.providers.ssmParameterLink(service, "/build/token").description shouldBe
            "AWS SSM parameter '/build/token'"
    }
})
