package com.kelvsyc.gradle.clients.fixtures

import org.gradle.api.DefaultTask
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction

/**
 * Logs the credential that [SecretEchoBuildService] resolved, as `resolved-secret=<value>`.
 */
abstract class SecretEchoProbeTask : DefaultTask() {
    /** The build service under probe. */
    @get:Internal
    abstract val service: Property<SecretEchoBuildService>

    @TaskAction
    fun run() {
        logger.lifecycle("resolved-secret={}", service.get().getClient())
    }
}
