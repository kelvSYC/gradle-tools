package com.kelvsyc.gradle.onepassword.fixtures

import org.gradle.api.DefaultTask
import org.gradle.api.provider.MapProperty
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction

/** Prints each of its [values] as `<key>=<value>` and `<key>:len=<length>`, reading them during execution only. */
abstract class PrintValuesTask : DefaultTask() {
    /** The values to print, by name; not an input, so a secret is never recorded. */
    @get:Internal
    abstract val values: MapProperty<String, String>

    @TaskAction
    fun run() {
        values.get().forEach { (key, value) ->
            logger.lifecycle("{}={}", key, value)
            logger.lifecycle("{}:len={}", key, value.length)
        }
    }
}

