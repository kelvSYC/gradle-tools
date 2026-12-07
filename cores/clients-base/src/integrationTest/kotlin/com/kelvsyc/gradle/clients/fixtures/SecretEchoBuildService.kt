package com.kelvsyc.gradle.clients.fixtures

import com.kelvsyc.gradle.clients.AbstractClientBuildService
import com.kelvsyc.gradle.clients.CredentialReference
import org.gradle.api.provider.Property
import org.gradle.api.services.BuildServiceParameters

/**
 * A build service whose "client" is the resolved credential itself, so a probe can report what the service saw.
 */
abstract class SecretEchoBuildService : AbstractClientBuildService<String, SecretEchoBuildService.Params>() {
    /** Parameters of [SecretEchoBuildService]. */
    interface Params : BuildServiceParameters {
        /** The credential to resolve. */
        val tokenRef: Property<CredentialReference>
    }

    override fun createClient(): String = parameters.tokenRef.get().resolve()
}
