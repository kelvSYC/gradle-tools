package com.kelvsyc.gradle.credentials.fixtures

import org.gradle.api.DefaultTask
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction

/** Prints [value] as `VALUE=<value>`, reading it during execution only. */
abstract class PrintValueTask : DefaultTask() {
    /** The value to print; not an input, so a secret is never recorded. */
    @get:Internal
    abstract val value: Property<String>

    @TaskAction
    fun run() {
        logger.lifecycle("VALUE={}", value.get())
    }
}
