package com.kelvsyc.gradle.plugins

import com.kelvsyc.gradle.credentials.CredentialsExtension
import org.gradle.api.Plugin
import org.gradle.api.Project

/**
 * Adds the `credentials { }` extension ([CredentialsExtension]), which declares credential chains.
 */
class CredentialsPlugin : Plugin<Project> {
    override fun apply(project: Project) {
        project.extensions.create("credentials", CredentialsExtension::class.java)
    }
}
