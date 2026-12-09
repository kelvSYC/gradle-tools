package com.kelvsyc.gradle.onepassword.fixtures

import com.kelvsyc.gradle.onepassword.OnePasswordService
import org.gradle.api.DefaultTask
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction

/**
 * Forces Gradle to isolate the `OnePasswordService` parameters at task-execution time by querying the `service`
 * property. The body never runs `op`, so the probe stays focused on the isolation boundary.
 */
abstract class OnePasswordServiceProbeTask : DefaultTask() {
    /** The build service whose parameters are under serialization probe. */
    @get:Internal
    abstract val service: Property<OnePasswordService>

    @TaskAction
    fun run() {
        val s = service.get()
        logger.lifecycle("service-class={}", s::class.qualifiedName)
    }
}
