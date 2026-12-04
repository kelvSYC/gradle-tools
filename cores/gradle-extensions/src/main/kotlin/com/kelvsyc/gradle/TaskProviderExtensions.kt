package com.kelvsyc.gradle

import org.gradle.api.Task
import org.gradle.api.tasks.TaskProvider

/**
 * Configures the task with an additional action.
 *
 * Syntactic shorthand for [configure][TaskProvider.configure]` { `[doLast][Task.doLast]` { action(this) } }`
 */
fun <T : Task> TaskProvider<T>.doLast(action: T.() -> Unit) = configure {
    // Inside the nested Action, `this` is the plain Task; keep the typed T for action.
    val task = this
    doLast {
        action(task)
    }
}

/**
 * Configures the task with an additional action.
 *
 * Syntactic shorthand for [configure][TaskProvider.configure]` { `[doFirst][Task.doFirst]` { action(this) } }`
 */
fun <T : Task> TaskProvider<T>.doFirst(action: T.() -> Unit) = configure {
    // Inside the nested Action, `this` is the plain Task; keep the typed T for action.
    val task = this
    doFirst {
        action(task)
    }
}
