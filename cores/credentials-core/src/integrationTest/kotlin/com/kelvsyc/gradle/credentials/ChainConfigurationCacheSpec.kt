package com.kelvsyc.gradle.credentials

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import java.io.File

class ChainConfigurationCacheSpec : FunSpec({
    test("value is computed at execution and recomputed on reuse") {
        val dir = kotlinProject(
            """
            from(credentialChains.environmentVariable("CREDENTIALS_IT_UNSET"))
            from("file", secret("secret.txt"))
            """
        )
        File(dir, "secret.txt").writeText("one")
        IntegrationTestSupport.run(dir, IntegrationTestSupport.environment()).output shouldContain "VALUE=one"
        File(dir, "secret.txt").writeText("two")
        val second = IntegrationTestSupport.run(dir, IntegrationTestSupport.environment()).output
        second shouldContain "Configuration cache entry reused"
        second shouldContain "VALUE=two"
    }

    test("exhausted chain fails at execution on both runs") {
        val dir = kotlinProject("""from("file", secret("missing.txt"))""")
        val env = IntegrationTestSupport.environment()
        IntegrationTestSupport.run(dir, env, fails = true).output shouldContain "chain 'token' has no value:"
        val second = IntegrationTestSupport.run(dir, env, fails = true).output
        second shouldContain "Configuration cache entry reused"
        second shouldContain "- file: not found"
    }

    test("condition from an environment variable is decided at execution") {
        val dir = kotlinProject(
            """
            from("ci file", secret("ci.txt")) { onlyIf(credentialChains.environment.ci) }
            from("file", secret("secret.txt"))
            """
        )
        File(dir, "ci.txt").writeText("from-ci")
        File(dir, "secret.txt").writeText("local")
        IntegrationTestSupport.run(dir, IntegrationTestSupport.environment()).output shouldContain "VALUE=local"
        val second = IntegrationTestSupport.run(dir, IntegrationTestSupport.environment("CI" to "true")).output
        second shouldContain "Configuration cache entry reused"
        second shouldContain "VALUE=from-ci"
        second shouldNotContain "VALUE=local"
    }

    test("the credentialChains.ci Gradle property overrides CI detection") {
        val dir = kotlinProject(
            """
            from("ci file", secret("ci.txt")) { onlyIf(credentialChains.environment.ci) }
            from("file", secret("secret.txt"))
            """
        )
        File(dir, "ci.txt").writeText("from-ci")
        File(dir, "secret.txt").writeText("local")
        val env = IntegrationTestSupport.environment()
        IntegrationTestSupport.run(dir, env, arguments = listOf("-PcredentialChains.ci=true")).output shouldContain
            "VALUE=from-ci"
        IntegrationTestSupport.run(dir, env + ("CI" to "true"), arguments = listOf("-PcredentialChains.ci=false"))
            .output shouldContain "VALUE=local"
    }

    test("Groovy DSL") {
        val dir = IntegrationTestSupport.newProjectDir("credentials-groovy")
        File(dir, "settings.gradle").writeText("")
        File(dir, "secret.txt").writeText("one")
        File(dir, "build.gradle").writeText(
            IntegrationTestSupport.buildscriptBlock().replace("classpath(files(", "classpath files(").replace("))", ")") +
                """

                import com.kelvsyc.gradle.credentials.fixtures.FileSecretValueSource
                import com.kelvsyc.gradle.credentials.fixtures.PrintValueTask

                apply plugin: com.kelvsyc.gradle.plugins.CredentialsPlugin

                def token = credentialChains.register('token') {
                    from(credentialChains.environmentVariable('CREDENTIALS_IT_UNSET')) { onlyIf(credentialChains.environment.ci) }
                    from('file', providers.of(FileSecretValueSource) { parameters.file.set(file('secret.txt')) })
                }

                tasks.register('print', PrintValueTask) { value.set(token.flatMap { it.value }) }
                """.trimIndent()
        )
        IntegrationTestSupport.run(dir, IntegrationTestSupport.environment()).output shouldContain "VALUE=one"
    }
})

private fun kotlinProject(links: String): File {
    val dir = IntegrationTestSupport.newProjectDir("credentials-chain")
    File(dir, "settings.gradle.kts").writeText("")
    File(dir, "build.gradle.kts").writeText(
        IntegrationTestSupport.buildscriptBlock() + "\n\n" +
            """
            import com.kelvsyc.gradle.credentials.CredentialChainsExtension
            import com.kelvsyc.gradle.credentials.fixtures.FileSecretValueSource
            import com.kelvsyc.gradle.credentials.fixtures.PrintValueTask
            import com.kelvsyc.gradle.plugins.CredentialsPlugin

            apply<CredentialsPlugin>()
            val credentialChains = the<CredentialChainsExtension>()

            fun secret(name: String) = providers.of(FileSecretValueSource::class) { parameters.file.set(file(name)) }

            val token = credentialChains.register("token") {
            ${links.trimIndent()}
            }

            tasks.register<PrintValueTask>("print") { value.set(token.flatMap { it.value }) }
            """.trimIndent()
    )
    return dir
}
