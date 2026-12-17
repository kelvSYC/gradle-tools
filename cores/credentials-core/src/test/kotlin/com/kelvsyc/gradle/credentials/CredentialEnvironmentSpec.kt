package com.kelvsyc.gradle.credentials

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class CredentialEnvironmentSpec : FunSpec({
    fun ci(vararg env: Pair<String, String>) = isCi(mapOf(*env)::get)

    test("no variables is not CI") { ci() shouldBe false }
    test("CI=true is CI") { ci("CI" to "true") shouldBe true }
    test("CI=false is not CI") { ci("CI" to "false") shouldBe false }
    test("CI=FALSE is not CI") { ci("CI" to "FALSE") shouldBe false }
    test("empty CI is not CI") { ci("CI" to "") shouldBe false }
    test("TF_BUILD is CI") { ci("TF_BUILD" to "True") shouldBe true }
    test("GITHUB_ACTIONS is CI") { ci("GITHUB_ACTIONS" to "true") shouldBe true }
    test("empty marker is not CI") { ci("JENKINS_URL" to "") shouldBe false }
})
