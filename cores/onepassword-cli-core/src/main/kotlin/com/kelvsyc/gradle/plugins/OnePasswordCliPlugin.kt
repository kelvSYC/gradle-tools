package com.kelvsyc.gradle.plugins

import com.kelvsyc.gradle.onepassword.OnePasswordExtension
import org.gradle.api.Plugin
import org.gradle.api.Project

/**
 * Adds the `onePassword { }` extension ([OnePasswordExtension]), which reads 1Password secrets with the `op` CLI.
 */
class OnePasswordCliPlugin : Plugin<Project> {
    override fun apply(project: Project) {
        project.extensions.create("onePassword", OnePasswordExtension::class.java, project.gradle.sharedServices)
    }
}
