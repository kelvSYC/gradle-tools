package com.kelvsyc.gradle.jdbc.fixtures

import org.gradle.api.DefaultTask
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/** Prints `VALUE=<value>`, so that tests can see the value a task received. */
@DisableCachingByDefault(because = "Prints only")
abstract class PrintValue : DefaultTask() {
    /** The value to print. */
    @get:Input
    abstract val value: Property<String>

    init {
        outputs.upToDateWhen { false }
    }

    /** Prints [value]. */
    @TaskAction
    fun print() {
        println("VALUE=${value.get()}")
    }
}
