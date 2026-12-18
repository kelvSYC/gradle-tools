package com.kelvsyc.gradle.plugins

import com.kelvsyc.gradle.credentials.CredentialChainsExtension
import org.gradle.api.Plugin
import org.gradle.api.Project

/**
 * Adds the `credentialChains { }` extension ([CredentialChainsExtension]), which declares credential chains.
 */
class CredentialsPlugin : Plugin<Project> {
    override fun apply(project: Project) {
        project.extensions.create("credentialChains", CredentialChainsExtension::class.java)
    }
}
