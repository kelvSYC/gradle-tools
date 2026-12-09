package com.kelvsyc.gradle.onepassword

import org.gradle.testkit.runner.BuildResult
import org.gradle.testkit.runner.GradleRunner
import java.io.File
import kotlin.io.path.createTempDirectory

/**
 * Utilities shared by the integration-test specs in this module.
 *
 * The convention plugin `com.kelvsyc.internal.gradle-tools.gradle-integration-test` exposes the host component's runtime
 * classpath (plus the `integrationTest` source set output) via the `integration-test.host-classpath` system
 * property. Specs emit that classpath into the generated TestKit project's `buildscript { }` block so the
 * daemon can resolve the host component's types and the synthetic fixture classes living in this source set.
 */
internal object IntegrationTestSupport {
    private val hostClasspath: String
        get() = requireNotNull(System.getProperty("integration-test.host-classpath")) {
            "integration-test.host-classpath system property not set; convention plugin not applied?"
        }

    fun buildscriptBlock(): String {
        val entries = hostClasspath.split(File.pathSeparator).joinToString(",\n            ") { path ->
            "\"" + path.replace("\\", "\\\\") + "\""
        }
        return """
            buildscript {
                dependencies {
                    classpath(files(
                        $entries
                    ))
                }
            }
        """.trimIndent()
    }

    fun newProjectDir(prefix: String): File =
        createTempDirectory(prefix).toFile().apply { deleteOnExit() }

    /**
     * Writes a fake `op` into [dir] and returns it. It appends its arguments as one line to `op-calls.log` beside
     * it, and answers `inject` by replacing each `{{ op://... }}` of its standard input with
     * `value-of:<reference>#<n>`, where `n` counts the `inject` calls logged so far (this one included), so each batch
     * returns new values; `item get` with a canned item holding the fields `f` and `g`, and `whoami` with exit code 0. A call that
     * involves a reference containing `missing` exits with 1 and `[ERROR] could not read secret`.
     */
    fun fakeOp(dir: File): File {
        val script = File(dir, "op")
        script.writeText(
            """
            |#!/bin/sh
            |log="${'$'}(dirname "${'$'}0")/op-calls.log"
            |echo "${'$'}*" >> "${'$'}log"
            |case "${'$'}1" in
            |  whoami) exit 0 ;;
            |  inject)
            |    input=${'$'}(cat)
            |    case "${'$'}input" in
            |      *missing*) echo "[ERROR] could not read secret" >&2; exit 1 ;;
            |    esac
            |    n=${'$'}(grep -c '^inject' "${'$'}log")
            |    printf '%s\n' "${'$'}input" | sed -E "s/\{\{ (op:\/\/[^ ]*) \}\}/value-of:\1#${'$'}n/"
            |    ;;
            |  item)
            |    case "${'$'}*" in
            |      *missing*) echo "[ERROR] could not read secret" >&2; exit 1 ;;
            |    esac
            |    cat <<'JSON'
            |{"id":"item-id","title":"item","category":"LOGIN","vault":{"id":"vault-id","name":"v"},"sections":[],
            | "fields":[
            |  {"id":"f","type":"STRING","label":"f","value":"item-value-f","reference":"op://v/item/f"},
            |  {"id":"g","type":"STRING","label":"g","value":"item-value-g","reference":"op://v/item/g"}]}
            |JSON
            |    ;;
            |esac
            """.trimMargin() + "\n"
        )
        check(script.setExecutable(true)) { "cannot make $script executable" }
        return script
    }

    fun runProbe(projectDir: File, vararg args: String): ProbeOutcome {
        val runner = GradleRunner.create()
            .withProjectDir(projectDir)
            .withArguments(*args)
            .forwardOutput()
        return runCatching { runner.build() }.fold(
            onSuccess = { ProbeOutcome.Succeeded(it) },
            onFailure = { ProbeOutcome.Failed(it.message.orEmpty()) }
        )
    }
}

internal sealed interface ProbeOutcome {
    data class Succeeded(val result: BuildResult) : ProbeOutcome
    data class Failed(val message: String) : ProbeOutcome
}
