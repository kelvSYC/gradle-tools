package com.kelvsyc.gradle.onepassword

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.gradle.api.Action
import org.gradle.process.ExecOperations
import org.gradle.process.ExecResult
import org.gradle.process.ExecSpec
import java.io.InputStream
import java.io.OutputStream

class ExecOpRunnerSpec : FunSpec() {
    private class Fixture(exitValue: Int, stdout: String, stderr: String) {
        val spec = mockk<ExecSpec>(relaxed = true)
        val capturedArgs = mutableListOf<Any?>()
        val stdinSlot = slot<InputStream>()
        val result = mockk<ExecResult> { every { this@mockk.exitValue } returns exitValue }
        val execOps = mockk<ExecOperations>()

        init {
            every { spec.args(any<Iterable<*>>()) } answers {
                capturedArgs.addAll(firstArg<Iterable<*>>().toList())
                spec
            }
            every { spec.setStandardInput(capture(stdinSlot)) } returns spec
            val outSlot = slot<OutputStream>()
            val errSlot = slot<OutputStream>()
            every { spec.setStandardOutput(capture(outSlot)) } returns spec
            every { spec.setErrorOutput(capture(errSlot)) } returns spec
            every { execOps.exec(any()) } answers {
                firstArg<Action<ExecSpec>>().execute(spec)
                outSlot.captured.write(stdout.toByteArray(Charsets.UTF_8))
                errSlot.captured.write(stderr.toByteArray(Charsets.UTF_8))
                result
            }
        }
    }

    init {
        context("ExecOpRunner") {
            test("runs the op command with the arguments and returns the result") {
                val fixture = Fixture(0, "välue", "warn")
                val result = ExecOpRunner(fixture.execOps, "/bin/op", null, null).run(listOf("read", "op://v/i/f"), null)

                result shouldBe OpResult(0, "välue", "warn")
                fixture.capturedArgs shouldContainExactly listOf("read", "op://v/i/f")
                verify { fixture.spec.executable("/bin/op") }
                verify { fixture.spec.isIgnoreExitValue = true }
            }

            test("prepends --account when set") {
                val fixture = Fixture(0, "", "")
                ExecOpRunner(fixture.execOps, "op", "acct", null).run(listOf("read", "x"), null)

                fixture.capturedArgs shouldContainExactly listOf("--account", "acct", "read", "x")
            }

            test("passes the token through the environment and never as an argument") {
                val fixture = Fixture(0, "", "")
                ExecOpRunner(fixture.execOps, "op", null, "tok").run(listOf("read", "x"), null)

                verify { fixture.spec.environment("OP_SERVICE_ACCOUNT_TOKEN", "tok") }
                fixture.capturedArgs.none { it.toString().contains("tok") } shouldBe true
            }

            test("does not set the token variable when no token is given") {
                val fixture = Fixture(0, "", "")
                ExecOpRunner(fixture.execOps, "op", null, null).run(listOf("read", "x"), null)

                verify(exactly = 0) { fixture.spec.environment(any<String>(), any<Any>()) }
            }

            test("forwards stdin") {
                val fixture = Fixture(0, "", "")
                ExecOpRunner(fixture.execOps, "op", null, null).run(listOf("inject"), "op://v/i/f")

                fixture.stdinSlot.isCaptured shouldBe true
                fixture.stdinSlot.captured.readBytes().toString(Charsets.UTF_8) shouldBe "op://v/i/f"
            }

            test("sets no stdin when none is given") {
                val fixture = Fixture(0, "", "")
                ExecOpRunner(fixture.execOps, "op", null, null).run(listOf("read", "x"), null)

                fixture.stdinSlot.isCaptured shouldBe false
            }
        }

        context("OpResult") {
            test("toString omits stdout") {
                val text = OpResult(0, "s3cret", "").toString()
                text shouldNotContain "s3cret"
                text shouldContain "exitCode=0"
            }
        }

        context("OpResult.orThrow") {
            test("returns stdout on exit 0 regardless of stderr") {
                OpResult(0, "value\n", "[WARNING] multi-line").orThrow(listOf("op://v/i/f")) shouldBe "value\n"
            }

            test("throws naming the references and stderr on a non-zero exit") {
                val e = shouldThrow<OnePasswordException> {
                    OpResult(1, "", "could not read secret").orThrow(listOf("op://v/i/f", "op://v/i/g"))
                }
                e.message!! shouldContain "op://v/i/f"
                e.message!! shouldContain "op://v/i/g"
                e.message!! shouldContain "could not read secret"
                e.message!! shouldNotContain "OP_SERVICE_ACCOUNT_TOKEN"
            }

            test("adds the hint on an authorization timeout") {
                val e = shouldThrow<OnePasswordException> {
                    OpResult(1, "", "error initializing client: authorization timeout").orThrow(listOf("op://v/i/f"))
                }
                e.message!! shouldContain "authorization timeout"
                e.message!! shouldContain "approve the 1Password prompt"
                e.message!! shouldContain "OP_SERVICE_ACCOUNT_TOKEN"
                e.message shouldNotBe null
            }

            test("lists at most the first 5 references") {
                val references = (1..8).map { "op://v/i/f$it" }
                val e = shouldThrow<OnePasswordException> { OpResult(1, "", "boom").orThrow(references) }
                e.message!! shouldContain "op://v/i/f1, op://v/i/f2, op://v/i/f3, op://v/i/f4, op://v/i/f5 … and 3 more"
                e.message!! shouldNotContain "op://v/i/f6"
            }
        }

        context("describeReferences") {
            test("lists up to 5 references in full") {
                describeReferences((1..5).map { "r$it" }) shouldBe "r1, r2, r3, r4, r5"
            }

            test("lists the first 5 of more, then the remaining count") {
                describeReferences((1..8).map { "r$it" }) shouldBe "r1, r2, r3, r4, r5 … and 3 more"
            }
        }
    }
}
