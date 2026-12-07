package com.kelvsyc.gradle.clients

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.types.shouldBeInstanceOf
import org.gradle.testkit.runner.BuildResult
import org.gradle.testkit.runner.TaskOutcome
import java.io.File

/**
 * Probe: a credential bridged lazily into a `Property<CredentialReference>` stays out of the configuration cache.
 *
 * The secret comes from [fixtures.CountingSecretSource], which returns a new value on every call. A lazily bridged
 * value is computed during execution, so the second build reuses the cache entry and sees the next value. The eager
 * control reads it during configuration instead: the value becomes a configuration input, and the changed value on the
 * second build invalidates the entry.
 *
 * Gradle credentials (`providers.credentials`) behave like the eager control however they are bridged: Gradle reads
 * them during configuration, so they are not a lazy source of secrets.
 */
class LazyCredentialReferenceSpec : FunSpec({
    test("a value source bridged with asCredentialReference is computed during execution, not cached") {
        val projectDir = writeProject("lazy", "secret.asCredentialReference()")

        val first = run(projectDir)
        first.output shouldContain "resolved-secret=secret-1"
        first.output shouldNotContain STORED_CREDENTIAL_WARNING

        val second = run(projectDir)
        second.output shouldContain "Configuration cache entry reused"
        second.output shouldContain "resolved-secret=secret-2"
    }

    test("control: a value source read during configuration becomes a configuration input") {
        val projectDir = writeProject("eager", "CredentialReference.Literal(secret.get())")

        val first = run(projectDir)
        first.output shouldContain "resolved-secret=secret-1"
        first.output shouldContain STORED_CREDENTIAL_WARNING
        run(projectDir).output shouldNotContain "Configuration cache entry reused"
    }

    test("a build script opts in to a hand-made Literal with @file:OptIn") {
        val projectDir = writeProject(
            "opted-in",
            "CredentialReference.Literal(secret.get())",
            header = "@file:OptIn(com.kelvsyc.gradle.clients.StoredCredential::class)",
        )

        val first = run(projectDir)
        first.output shouldContain "resolved-secret=secret-1"
        first.output shouldNotContain STORED_CREDENTIAL_WARNING
    }

    test("a Gradle property bridged lazily is read during execution, not cached") {
        val projectDir = writeScript(
            "gradle-property",
            """val secret = providers.gradleProperty("svcPassword")""",
        )

        run(projectDir, "-PsvcPassword=first").output shouldContain "resolved-secret=first"

        val second = run(projectDir, "-PsvcPassword=second")
        second.output shouldContain "Configuration cache entry reused"
        second.output shouldContain "resolved-secret=second"
    }

    test("Gradle credentials are read during configuration even when bridged lazily") {
        val projectDir = writeScript(
            "credentials",
            """val secret = providers.credentials(PasswordCredentials::class, "svc").map { it.password!! }""",
        )

        run(projectDir, "-PsvcUsername=user", "-PsvcPassword=first").output shouldContain "resolved-secret=first"

        val second = run(projectDir, "-PsvcUsername=user", "-PsvcPassword=second")
        second.output shouldContain "cannot be reused because Gradle property 'svcPassword' has changed"
    }
})

private const val STORED_CREDENTIAL_WARNING = "is stored in the configuration cache in plaintext"

private fun writeProject(name: String, tokenRefValue: String, header: String = ""): File = writeScript(
    name,
    """
    val secret = providers.of(CountingSecretSource::class) {
        parameters.counterFile.set(layout.projectDirectory.file("counter.txt"))
    }
    """.trimIndent(),
    tokenRefValue,
    header,
)

private fun writeScript(
    name: String,
    secretDeclaration: String,
    tokenRefValue: String = "secret.asCredentialReference()",
    header: String = "",
): File {
    val projectDir = IntegrationTestSupport.newProjectDir("credential-reference-$name")
    File(projectDir, "settings.gradle.kts").writeText("")
    File(projectDir, "build.gradle.kts").writeText(buildScript(secretDeclaration, tokenRefValue, header))
    return projectDir
}

private fun buildScript(secretDeclaration: String, tokenRefValue: String, header: String = ""): String =
    """
    |$header
    |${IntegrationTestSupport.buildscriptBlock()}
    |
    |import com.kelvsyc.gradle.clients.CredentialReference
    |import com.kelvsyc.gradle.clients.asCredentialReference
    |import com.kelvsyc.gradle.clients.fixtures.CountingSecretSource
    |import com.kelvsyc.gradle.clients.fixtures.SecretEchoBuildService
    |import com.kelvsyc.gradle.clients.fixtures.SecretEchoProbeTask
    |
    |$secretDeclaration
    |
    |val echo = gradle.sharedServices.registerIfAbsent("echo", SecretEchoBuildService::class) {
    |    parameters.tokenRef.set($tokenRefValue)
    |}
    |
    |tasks.register<SecretEchoProbeTask>("probe") {
    |    service.set(echo)
    |    usesService(echo)
    |}
    """.trimMargin()

private fun run(projectDir: File, vararg extraArgs: String): BuildResult {
    val outcome = IntegrationTestSupport.runProbe(
        projectDir, "probe", "--configuration-cache", "--stacktrace", *extraArgs
    )
    val result = outcome.shouldBeInstanceOf<ProbeOutcome.Succeeded>().result
    result.task(":probe")?.outcome shouldBe TaskOutcome.SUCCESS
    return result
}
