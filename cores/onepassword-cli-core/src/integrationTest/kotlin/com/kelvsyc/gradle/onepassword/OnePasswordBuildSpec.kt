package com.kelvsyc.gradle.onepassword

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import org.gradle.testkit.runner.BuildResult
import org.gradle.testkit.runner.GradleRunner
import java.io.File

/**
 * Runs the `onePassword { }` extension in real builds against a fake `op` (see [IntegrationTestSupport.fakeOp]).
 *
 * The fake `op` returns new values on every `inject` call. A value read during execution only is not part of the
 * configuration cache entry, so the second build reuses the entry and sees the new value. The eager control reads a
 * value during configuration instead: that uses the build service at configuration time, which the configuration
 * cache cannot record, so Gradle reports a problem and discards the entry, and no build reuses it.
 */
class OnePasswordBuildSpec : FunSpec({
    test("a multi-project build resolves every reference with one inject call, and reuses the configuration cache") {
        val projectDir = writeBuild("batching")
        val calls = File(projectDir, "op-calls.log")

        val first = run(projectDir)
        first.output shouldContain "a:f=value-of:op://v/i/f#1"
        first.output shouldContain "b:f=value-of:op://v/i/f#1"
        first.output shouldContain "b:g=value-of:op://v/j/g#1"
        first.output shouldContain "a:f:len=" + "value-of:op://v/i/f#1".length
        calls.readLines().filter { it.startsWith("inject") } shouldHaveSize 1
        calls.readLines().filter { it.startsWith("item") } shouldHaveSize 0

        val second = run(projectDir)
        second.output shouldContain "Configuration cache entry reused"
        second.output shouldContain "a:f=value-of:op://v/i/f#2"
        second.output shouldContain "b:g=value-of:op://v/j/g#2"
        calls.readLines().filter { it.startsWith("inject") } shouldHaveSize 2
    }

    test("control: a secret read during configuration is a configuration cache problem, never a cached entry") {
        val projectDir = IntegrationTestSupport.newProjectDir("onepassword-eager")
        val op = IntegrationTestSupport.fakeOp(projectDir)
        File(projectDir, "settings.gradle.kts").writeText("")
        File(projectDir, "build.gradle.kts").writeText(
            """
            ${IntegrationTestSupport.buildscriptBlock()}

            import com.kelvsyc.gradle.onepassword.OnePasswordExtension
            import com.kelvsyc.gradle.onepassword.fixtures.PrintValuesTask
            import com.kelvsyc.gradle.plugins.OnePasswordCliPlugin

            apply<OnePasswordCliPlugin>()
            the<OnePasswordExtension>().opCommand.set("${op.path}")
            val f = the<OnePasswordExtension>().secret("op://v/i/f")
            val eager = f.get()

            tasks.register<PrintValuesTask>("show") { values.put("eager", eager) }
            """.trimIndent()
        )

        val first = runner(projectDir).buildAndFail()
        first.output shouldContain "eager=value-of:op://v/i/f#1"
        first.output shouldContain "Build service used at configuration time"
        first.output shouldContain "Configuration cache entry discarded"

        val second = runner(projectDir).buildAndFail()
        second.output shouldNotContain "Configuration cache entry reused"
        second.output shouldContain "eager=value-of:op://v/i/f#2"
    }

    test("a failing reference fails the build naming it, and resolves the others through their items") {
        val projectDir = IntegrationTestSupport.newProjectDir("onepassword-failing")
        val op = IntegrationTestSupport.fakeOp(projectDir)
        File(projectDir, "settings.gradle.kts").writeText("")
        File(projectDir, "build.gradle.kts").writeText(
            """
            ${IntegrationTestSupport.buildscriptBlock()}

            import com.kelvsyc.gradle.onepassword.OnePasswordExtension
            import com.kelvsyc.gradle.onepassword.fixtures.PrintValuesTask
            import com.kelvsyc.gradle.plugins.OnePasswordCliPlugin

            apply<OnePasswordCliPlugin>()
            the<OnePasswordExtension>().opCommand.set("${op.path}")
            val good = the<OnePasswordExtension>().secret("op://v/i/f")
            val bad = the<OnePasswordExtension>().secret("op://v/missing/f")

            tasks.register<PrintValuesTask>("good") { values.put("good", good) }
            tasks.register<PrintValuesTask>("bad") { values.put("bad", bad) }
            """.trimIndent()
        )

        val failure = GradleRunner.create()
            .withProjectDir(projectDir)
            .withArguments("bad", "--configuration-cache", "--stacktrace")
            .forwardOutput()
            .buildAndFail()
        failure.output shouldContain "op://v/missing/f"
        failure.output shouldContain "could not read secret"

        val ok = GradleRunner.create()
            .withProjectDir(projectDir)
            .withArguments("good", "--configuration-cache")
            .forwardOutput()
            .build()
        ok.output shouldContain "good=item-value-f"
        ok.output shouldNotContain "missing"
    }
})

private fun runner(projectDir: File): GradleRunner = GradleRunner.create()
    .withProjectDir(projectDir)
    .withArguments("show", "--configuration-cache", "--stacktrace", "--warning-mode", "all")
    .forwardOutput()

private fun run(projectDir: File): BuildResult = runner(projectDir).build()

private fun writeBuild(name: String): File {
    val projectDir = IntegrationTestSupport.newProjectDir("onepassword-$name")
    val op = IntegrationTestSupport.fakeOp(projectDir)
    File(projectDir, "settings.gradle.kts").writeText("""include(":a", ":b")""")
    File(projectDir, "build.gradle.kts").writeText(
        """
        ${IntegrationTestSupport.buildscriptBlock()}

        import com.kelvsyc.gradle.onepassword.OnePasswordExtension
        import com.kelvsyc.gradle.plugins.OnePasswordCliPlugin

        subprojects {
            apply<OnePasswordCliPlugin>()
            the<OnePasswordExtension>().opCommand.set("${op.path}")
        }
        """.trimIndent()
    )
    File(projectDir, "a").mkdirs()
    File(projectDir, "a/build.gradle.kts").writeText(
        """
        val f = the<com.kelvsyc.gradle.onepassword.OnePasswordExtension>().secret("op://v/i/f")
        tasks.register<com.kelvsyc.gradle.onepassword.fixtures.PrintValuesTask>("show") { values.put("a:f", f) }
        """.trimIndent()
    )
    File(projectDir, "b").mkdirs()
    File(projectDir, "b/build.gradle.kts").writeText(
        """
        val ext = the<com.kelvsyc.gradle.onepassword.OnePasswordExtension>()
        val f = ext.secret("op://v/i/f")
        val g = ext.secret("op://v/j/g")
        tasks.register<com.kelvsyc.gradle.onepassword.fixtures.PrintValuesTask>("show") {
            values.put("b:f", f)
            values.put("b:g", g)
        }
        """.trimIndent()
    )
    return projectDir
}
