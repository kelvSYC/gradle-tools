package com.kelvsyc.gradle.providers

import com.kelvsyc.gradle.continuousIntegration
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.gradle.api.provider.ProviderFactory
import org.gradle.testfixtures.ProjectBuilder

class ContinuousIntegrationProvidersSpec : FunSpec() {
    init {
        val project = ProjectBuilder.builder().build()

        fun detected(vararg env: Pair<String, String>): Boolean {
            val variables = mapOf(*env)
            val providers = mockk<ProviderFactory>()
            every { providers.environmentVariable(any<String>()) } answers {
                project.providers.provider { variables[firstArg<String>()] }
            }
            return ContinuousIntegrationProviders(providers).detected.get()
        }

        test("can be instantiated via ObjectFactory extension") {
            project.objects.continuousIntegration.shouldNotBeNull()
        }

        test("no variables is not CI") { detected() shouldBe false }
        test("CI=true is CI") { detected("CI" to "true") shouldBe true }
        test("CI=1 is CI") { detected("CI" to "1") shouldBe true }
        test("CI naming the system is CI") { detected("CI" to "woodpecker") shouldBe true }
        test("CI=false is not CI") { detected("CI" to "false") shouldBe false }
        test("CI=FALSE is not CI") { detected("CI" to "FALSE") shouldBe false }
        test("empty CI is not CI") { detected("CI" to "") shouldBe false }
        test("TF_BUILD is CI") { detected("TF_BUILD" to "True") shouldBe true }
        test("GITHUB_ACTIONS is CI") { detected("GITHUB_ACTIONS" to "true") shouldBe true }
        test("GITLAB_CI is CI") { detected("GITLAB_CI" to "true") shouldBe true }
        test("CIRCLECI is CI") { detected("CIRCLECI" to "true") shouldBe true }
        test("CODEBUILD_BUILD_ID is CI") { detected("CODEBUILD_BUILD_ID" to "p:1") shouldBe true }
        test("TEAMCITY_VERSION is CI") { detected("TEAMCITY_VERSION" to "2025.1") shouldBe true }
        test("BUILDKITE is CI") { detected("BUILDKITE" to "true") shouldBe true }
        test("BITBUCKET_BUILD_NUMBER is CI") { detected("BITBUCKET_BUILD_NUMBER" to "7") shouldBe true }
        test("empty marker is not CI") { detected("GITHUB_ACTIONS" to "") shouldBe false }
        test("JENKINS_URL with BUILD_ID is CI") {
            detected("JENKINS_URL" to "https://ci", "BUILD_ID" to "7") shouldBe true
        }
        test("JENKINS_URL alone is not CI") { detected("JENKINS_URL" to "https://ci") shouldBe false }
        test("BUILD_ID alone is not CI") { detected("BUILD_ID" to "7") shouldBe false }
    }
}

