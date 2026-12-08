package com.kelvsyc.gradle.onepassword

import com.kelvsyc.gradle.clients.CredentialReference
import io.mockk.mockk
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty
import org.gradle.process.ExecOperations
import org.gradle.testfixtures.ProjectBuilder

/**
 * Test-only [OnePasswordService] with hand-made parameters. It runs `op` through [runner] when given, else through
 * the real [OnePasswordService.createRunner].
 */
internal class TestOnePasswordService(
    private val params: Params,
    private val runner: OpRunner? = null,
    execOperations: ExecOperations = mockk(relaxed = true),
) : OnePasswordService(execOperations) {
    override fun getParameters(): Params = params

    override fun createRunner(): OpRunner = runner ?: super.createRunner()

    /** [OnePasswordService.Params] backed by properties of a [ProjectBuilder] project's object factory. */
    class TestParams : Params {
        private val objects = ProjectBuilder.builder().build().objects

        override val opCommand: Property<String> = objects.property(String::class.java)
        override val account: Property<String> = objects.property(String::class.java)
        override val tokenRef: Property<CredentialReference> = objects.property(CredentialReference::class.java)
        override val references: SetProperty<String> = objects.setProperty(String::class.java)
    }
}
