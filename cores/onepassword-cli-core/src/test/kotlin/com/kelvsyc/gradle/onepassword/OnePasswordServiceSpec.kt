package com.kelvsyc.gradle.onepassword

import com.kelvsyc.gradle.onepassword.FakeOpRunner.Companion.injecting
import com.kelvsyc.gradle.onepassword.FakeOpRunner.Companion.itemJson
import com.kelvsyc.gradle.onepassword.FakeOpRunner.Companion.items
import com.kelvsyc.gradle.onepassword.FakeOpRunner.Companion.itemsOrFailing
import com.kelvsyc.gradle.onepassword.FakeOpRunner.Companion.result
import com.kelvsyc.gradle.clients.CredentialReference
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.types.shouldBeInstanceOf
import io.kotest.matchers.types.shouldBeSameInstanceAs
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.gradle.process.ExecOperations
import org.gradle.process.internal.ExecException
import org.gradle.testfixtures.ProjectBuilder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class OnePasswordServiceSpec : FunSpec() {
    private val registered = mapOf(
        "op://v/a/user" to "alice",
        "op://v/a/password" to "multi\nline",
        "op://v/b/token" to "",
    )

    private companion object {
        const val BROKEN = "[ERROR] unexpected failure"
    }

    private fun service(runner: OpRunner, references: Collection<String> = registered.keys) =
        TestOnePasswordService(TestOnePasswordService.TestParams().apply { this.references.set(references) }, runner)

    init {
        context("batch") {
            test("resolves every registered reference with one op inject") {
                val op = FakeOpRunner().on("inject", injecting(registered))
                val service = service(op)

                registered.forEach { (reference, value) -> service.secret(reference) shouldBe value }

                op.calls shouldContainExactly listOf(listOf("inject"))
            }

            test("answers repeated requests from the cache") {
                val op = FakeOpRunner().on("inject", injecting(registered))
                val service = service(op)
                service.secret("op://v/a/user")

                service.secret("op://v/a/user") shouldBe "alice"
                service.secret("op://v/b/token") shouldBe ""

                op.calls shouldHaveSize 1
            }

            test("runs no inject without registered references") {
                val op = FakeOpRunner().on("item", items(mapOf("a" to itemJson("a", "v", mapOf("user" to "alice")))))

                service(op, emptySet()).secret("op://v/a/user") shouldBe "alice"

                op.callsOf("inject").shouldBeEmpty()
            }

            test("8 concurrent requests run one inject") {
                val op = FakeOpRunner().on("inject") { args, stdin ->
                    Thread.sleep(50)
                    injecting(registered)(args, stdin)
                }
                val service = service(op)
                val start = CountDownLatch(1)
                val pool = Executors.newFixedThreadPool(8)
                val results = (1..8).map { pool.submit<String> { start.await(); service.secret("op://v/a/user") } }
                start.countDown()

                results.map { it.get(10, TimeUnit.SECONDS) } shouldBe List(8) { "alice" }
                pool.shutdown()
                op.callsOf("inject") shouldHaveSize 1
            }
        }

        context("late reference after batch") {
            test("resolves through one op item get per item") {
                val op = FakeOpRunner()
                    .on("inject", injecting(registered))
                    .on("item", items(mapOf("c" to itemJson("c", "v", mapOf("f" to "one", "g" to "two")))))
                val service = service(op)
                service.secret("op://v/a/user")

                service.secret("op://v/c/f") shouldBe "one"
                service.secret("op://v/c/g") shouldBe "two"

                op.callsOf("item") shouldContainExactly listOf(
                    listOf("item", "get", "c", "--vault", "v", "--format", "json"),
                )
            }

            test("item() reuses the item cached by a late lookup") {
                val op = FakeOpRunner()
                    .on("inject", injecting(registered))
                    .on("item", items(mapOf("i" to itemJson("i", "v", mapOf("f" to "value")))))
                val service = service(op)
                service.secret("op://v/i/f")
                val calls = op.calls.size

                service.item("op://v/i").shouldNotBeNull().title shouldBe "i"

                op.calls shouldHaveSize calls
            }
        }

        context("batch failure") {
            test("a failing whoami fails every request with the batch stderr, without running op again") {
                val op = FakeOpRunner()
                    .on("inject", result(1, "[ERROR] could not resolve item UUID for item b"))
                    .on("whoami", result(9, "[ERROR] failed to DecodeSACredentials"))
                val service = service(op)

                val first = shouldThrow<OnePasswordException> { service.secret("op://v/a/user") }
                first.message shouldContain "could not resolve item UUID for item b"
                val calls = op.calls.toList()
                val second = shouldThrow<OnePasswordException> { service.secret("op://v/b/token") }
                val third = shouldThrow<OnePasswordException> { service.item("op://v/a") }

                second shouldBeSameInstanceAs first
                third shouldBeSameInstanceAs first
                calls shouldContainExactly listOf(listOf("inject"), listOf("whoami"))
                op.calls shouldContainExactly calls
            }

            test("a passing whoami resolves each reference through its item and caches item failures") {
                val op = FakeOpRunner()
                    .on("inject", result(1, "[ERROR] could not resolve item UUID for item b"))
                    .on("whoami", result(0))
                    .on("item", itemsOrFailing(mapOf("a" to itemJson("a", "v", mapOf("user" to "alice"))), BROKEN))
                val service = service(op)

                service.secret("op://v/a/user") shouldBe "alice"
                val failure = shouldThrow<OnePasswordException> { service.secret("op://v/b/token") }
                failure.message shouldContain "op://v/b/token"
                failure.message shouldContain BROKEN
                val calls = op.calls.size
                val again = shouldThrow<OnePasswordException> { service.secret("op://v/b/token") }

                again shouldBeSameInstanceAs failure
                op.calls shouldHaveSize calls
                op.callsOf("whoami") shouldHaveSize 1
            }

            test("messages never contain values") {
                val duplicated = """{"id":"id-a","title":"a","vault":{"id":"v1","name":"v"},"category":"LOGIN",""" +
                    """"fields":[{"id":"f1","type":"CONCEALED","label":"user","value":"alice"},""" +
                    """{"id":"f2","type":"CONCEALED","label":"user","value":"alice"}]}"""
                val op = FakeOpRunner()
                    .on("inject", result(1, "[ERROR] boom"))
                    .on("whoami", result(0))
                    .on("item", items(mapOf("a" to duplicated)))
                val service = service(op)

                val failure = shouldThrow<OnePasswordException> { service.secret("op://v/a/user") }

                failure.message shouldContain "op://v/a/user"
                failure.message shouldNotContain "alice"
            }
        }

        context("item failure") {
            test("a failing item get and a failing whoami fail every later request without running op") {
                val op = FakeOpRunner()
                    .on("item", result(1, "[ERROR] authorization timeout"))
                    .on("whoami", result(1, "[ERROR] authorization timeout"))
                val service = service(op, emptySet())

                val first = shouldThrow<OnePasswordException> { service.item("op://v/a") }
                first.message shouldContain "authorization timeout"
                first.suppressed.single().message shouldContain "op whoami failed"
                val calls = op.calls.toList()
                val second = shouldThrow<OnePasswordException> { service.item("op://v/b") }
                val third = shouldThrow<OnePasswordException> { service.secret("op://v/c/f") }

                second shouldBeSameInstanceAs first
                third shouldBeSameInstanceAs first
                calls shouldContainExactly listOf(
                    listOf("item", "get", "a", "--vault", "v", "--format", "json"),
                    listOf("whoami"),
                )
                op.calls shouldContainExactly calls
            }

            test("a failing item get with a passing whoami fails that item only, checking the connection once") {
                val op = FakeOpRunner()
                    .on("item", itemsOrFailing(mapOf("a" to itemJson("a", "v", mapOf("user" to "alice"))), BROKEN))
                    .on("whoami", result(0))
                val service = service(op, emptySet())

                val failure = shouldThrow<OnePasswordException> { service.item("op://v/b") }
                failure.message shouldContain BROKEN
                service.item("op://v/a").shouldNotBeNull().title shouldBe "a"
                shouldThrow<OnePasswordException> { service.item("op://v/b") } shouldBeSameInstanceAs failure
                shouldThrow<OnePasswordException> { service.secret("op://v/c/f") }.message shouldContain "op://v/c/f"

                op.callsOf("whoami") shouldHaveSize 1
                op.callsOf("item") shouldHaveSize 3
            }
        }

        context("not found") {
            val missingItem = "[ERROR] 2026/12/10 10:00:00 \"b\" isn't an item in the \"v\" vault. " +
                "Specify the item with its UUID, name, or domain."

            test("missing item is absent") {
                val op = FakeOpRunner()
                    .on("inject", result(1, "[ERROR] could not find item b in vault v"))
                    .on("whoami", result(0))
                    .on("item", items(mapOf("a" to itemJson("a", "v", mapOf("user" to "alice")))))
                val service = service(op)

                service.secret("op://v/b/token").shouldBeNull()
                service.item("op://v/b").shouldBeNull()
            }

            test("missing item does not fail other references in the batch") {
                val op = FakeOpRunner()
                    .on("inject", result(1, "[ERROR] could not find item b in vault v"))
                    .on("whoami", result(0))
                    .on("item", items(mapOf("a" to itemJson("a", "v", mapOf("user" to "alice")))))
                val service = service(op)

                service.secret("op://v/b/token").shouldBeNull()
                service.secret("op://v/a/user") shouldBe "alice"
            }

            test("missing field is absent") {
                val op = FakeOpRunner().on("item", items(mapOf("a" to itemJson("a", "v", mapOf("user" to "alice")))))
                val service = service(op, emptySet())

                service.secret("op://v/a/missing").shouldBeNull()
            }

            test("missing field with attribute is absent") {
                val op = FakeOpRunner()
                    .on("read", result(1, "[ERROR] could not find field or file code on item a in vault v"))
                val service = service(op, emptySet())

                service.secret("op://v/a/code?attribute=type").shouldBeNull()
            }

            test("missing vault throws") {
                val op = FakeOpRunner()
                    .on("item", result(1, "[ERROR] \"w\" isn't a vault in this account. Specify the vault with its ID or name."))
                    .on("whoami", result(0))
                val service = service(op, emptySet())

                shouldThrow<OnePasswordException> { service.secret("op://w/a/user") }.message shouldContain "op://w/a/user"
            }

            test("absence is cached") {
                val op = FakeOpRunner().on("item", result(1, missingItem))
                val service = service(op, emptySet())

                service.secret("op://v/b/token").shouldBeNull()
                service.secret("op://v/b/password").shouldBeNull()
                service.item("op://v/b").shouldBeNull()

                op.callsOf("item") shouldHaveSize 1
            }
        }

        context("batch references") {
            test("a failure to read the registered references does not skip the batch for later requests") {
                val providers = ProjectBuilder.builder().build().providers
                val attempts = AtomicInteger()
                val params = TestOnePasswordService.TestParams().apply {
                    references.set(
                        providers.provider {
                            check(attempts.getAndIncrement() > 0) { "references not ready" }
                            registered.keys
                        },
                    )
                }
                val op = FakeOpRunner().on("inject", injecting(registered))
                val service = TestOnePasswordService(params, op)

                shouldThrow<IllegalStateException> { service.secret("op://v/a/user") }

                service.secret("op://v/a/user") shouldBe "alice"
                op.calls shouldContainExactly listOf(listOf("inject"))
            }
        }

        context("one-time passwords") {
            val otp = "op://v/a/code?attribute=otp"

            test("an otp reference is left out of the batch and read fresh on every request") {
                var template: String? = null
                val codes = ArrayDeque(listOf("111111\n", "222222\n"))
                val op = FakeOpRunner()
                    .on("inject") { args, stdin -> template = stdin; injecting(registered)(args, stdin) }
                    .on("read") { _, _ -> OpResult(0, codes.removeFirst(), "") }
                val service = service(op, registered.keys + otp)

                service.secret("op://v/a/user") shouldBe "alice"
                service.secret(otp) shouldBe "111111"
                service.secret(otp) shouldBe "222222"

                template!! shouldNotContain otp
                op.callsOf("read") shouldContainExactly listOf(listOf("read", otp), listOf("read", otp))
                op.callsOf("item").shouldBeEmpty()
            }

            test("a failing otp read with a passing whoami fails that request only, and runs again next time") {
                val op = FakeOpRunner()
                    .on("read", result(1, "[ERROR] no one-time password"))
                    .on("whoami", result(0))
                val service = service(op, emptySet())

                shouldThrow<OnePasswordException> { service.secret(otp) }.message shouldContain otp
                shouldThrow<OnePasswordException> { service.secret(otp) }

                op.callsOf("read") shouldHaveSize 2
                op.callsOf("whoami") shouldHaveSize 1
            }

            test("a failing otp read with a failing whoami is a connection failure") {
                val op = FakeOpRunner()
                    .on("read", result(1, "[ERROR] authorization timeout"))
                    .on("whoami", result(1, "[ERROR] authorization timeout"))
                val service = service(op, emptySet())

                val first = shouldThrow<OnePasswordException> { service.secret(otp) }
                val calls = op.calls.size

                shouldThrow<OnePasswordException> { service.secret(otp) } shouldBeSameInstanceAs first
                op.calls shouldHaveSize calls
            }
        }

        context("field types") {
            val type = "op://v/a/code?attribute=type"

            test("a type reference outside the batch is read with op read, once") {
                val op = FakeOpRunner().on("read") { _, _ -> OpResult(0, "OTP\n", "") }
                val service = service(op, emptySet())

                service.secret(type) shouldBe "OTP"
                service.secret(type) shouldBe "OTP"

                op.callsOf("read") shouldContainExactly listOf(listOf("read", type))
                op.callsOf("item").shouldBeEmpty()
            }

            test("after a failed batch a type reference is read with op read") {
                val op = FakeOpRunner()
                    .on("inject", result(1, "[ERROR] boom"))
                    .on("whoami", result(0))
                    .on("read") { _, _ -> OpResult(0, "concealed\n", "") }
                val service = service(op, registered.keys + type)

                service.secret(type) shouldBe "concealed"

                op.callsOf("read") shouldContainExactly listOf(listOf("read", type))
                op.callsOf("item").shouldBeEmpty()
            }

            test("a type reference answered by the batch runs no op read") {
                val op = FakeOpRunner().on("inject", injecting(registered + (type to "concealed")))
                val service = service(op, registered.keys + type)

                service.secret(type) shouldBe "concealed"

                op.callsOf("read").shouldBeEmpty()
                op.calls shouldContainExactly listOf(listOf("inject"))
            }

            test("op read output loses exactly one trailing newline") {
                val op = FakeOpRunner().on("read") { _, _ -> OpResult(0, "line\n\n", "") }

                service(op, emptySet()).secret(type) shouldBe "line\n"
            }
        }

        context("several services") {
            test("two services never run op at the same time") {
                val running = AtomicInteger()
                val maxRunning = AtomicInteger()
                val op = FakeOpRunner().on("inject") { args, stdin ->
                    maxRunning.accumulateAndGet(running.incrementAndGet(), ::maxOf)
                    Thread.sleep(200)
                    running.decrementAndGet()
                    injecting(registered)(args, stdin)
                }
                val services = listOf(service(op), service(op))
                val start = CountDownLatch(1)
                val pool = Executors.newFixedThreadPool(2)
                val results = services.map { pool.submit<String> { start.await(); it.secret("op://v/a/user") } }
                start.countDown()

                results.map { it.get(10, TimeUnit.SECONDS) } shouldBe listOf("alice", "alice")
                pool.shutdown()
                op.callsOf("inject") shouldHaveSize 2
                maxRunning.get() shouldBe 1
            }

            test("a request waiting for another service's op call stops when interrupted, and is not kept as a failure") {
                val release = CountDownLatch(1)
                val entered = CountDownLatch(1)
                val blocking = FakeOpRunner().on("inject") { args, stdin ->
                    entered.countDown()
                    release.await()
                    injecting(registered)(args, stdin)
                }
                val waiting = FakeOpRunner().on("item", items(mapOf("a" to itemJson("a", "v", mapOf("user" to "alice")))))
                val first = service(blocking)
                val second = service(waiting, emptySet())
                val pool = Executors.newFixedThreadPool(2)
                val holder = pool.submit<String> { first.secret("op://v/a/user") }
                var failure: Throwable? = null
                var interruptedAfter = false
                val waiter = Thread {
                    failure = runCatching { second.secret("op://v/a/user") }.exceptionOrNull()
                    interruptedAfter = Thread.currentThread().isInterrupted
                }
                try {
                    entered.await(10, TimeUnit.SECONDS) shouldBe true
                    waiter.start()
                    Thread.sleep(200)
                    waiter.interrupt()
                    waiter.join(2_000)
                } finally {
                    release.countDown()
                }
                holder.get(10, TimeUnit.SECONDS) shouldBe "alice"
                waiter.join(10_000)
                pool.shutdown()

                failure.shouldBeInstanceOf<OnePasswordException>().cause.shouldBeInstanceOf<InterruptedException>()
                interruptedAfter shouldBe true
                waiting.calls.shouldBeEmpty()
                second.secret("op://v/a/user") shouldBe "alice"
            }

            test("a batch interrupted while waiting runs on the next request") {
                val op = FakeOpRunner().on("inject", injecting(registered))
                val service = service(op)
                Thread.currentThread().interrupt()
                val failure = try {
                    shouldThrow<OnePasswordException> { service.secret("op://v/a/user") }
                } finally {
                    Thread.interrupted()
                }

                failure.cause.shouldBeInstanceOf<InterruptedException>()
                service.secret("op://v/a/user") shouldBe "alice"
                op.calls shouldContainExactly listOf(listOf("inject"))
            }
        }

        context("op command") {
            test("an unresolvable op command fails with a hint to set onePassword.opCommand") {
                val providers = ProjectBuilder.builder().build().providers
                val params = TestOnePasswordService.TestParams().apply {
                    opCommand.set(
                        providers.exec {
                            executable("which")
                            args(listOf("no-such-op-command-for-onepassword-tests"))
                        }.standardOutput.asText,
                    )
                    references.set(registered.keys)
                }

                val failure = shouldThrow<OnePasswordException> { TestOnePasswordService(params).secret("op://v/a/user") }

                failure.message shouldContain "1Password CLI (op) not found"
                failure.message shouldContain "onePassword.opCommand"
            }

            test("an unset token reference fails once, naming the reference") {
                val execOperations = mockk<ExecOperations>(relaxed = true)
                val params = TestOnePasswordService.TestParams().apply {
                    opCommand.set("op")
                    tokenRef.set(CredentialReference.EnvironmentVariable("ONEPASSWORD_TEST_TOKEN_CERTAINLY_UNSET_7F3A"))
                    references.set(registered.keys)
                }
                val service = TestOnePasswordService(params, execOperations = execOperations)

                val failure = shouldThrow<OnePasswordException> { service.secret("op://v/a/user") }
                failure.message shouldContain "token reference"
                failure.message shouldContain "ONEPASSWORD_TEST_TOKEN_CERTAINLY_UNSET_7F3A"
                shouldThrow<OnePasswordException> { service.secret("op://v/a/user") } shouldBeSameInstanceAs failure

                verify(exactly = 0) { execOperations.exec(any()) }
            }

            test("an op command that cannot start fails with the same hint, once") {
                val execOperations = mockk<ExecOperations> {
                    every { exec(any()) } throws ExecException("A problem occurred starting process 'command 'op''")
                }
                val params = TestOnePasswordService.TestParams().apply {
                    opCommand.set("op")
                    references.set(registered.keys)
                }
                val service = TestOnePasswordService(params, execOperations = execOperations)

                val failure = shouldThrow<OnePasswordException> { service.secret("op://v/a/user") }
                failure.message shouldContain "onePassword.opCommand"
                shouldThrow<OnePasswordException> { service.item("op://v/a") } shouldBeSameInstanceAs failure

                verify(exactly = 1) { execOperations.exec(any()) }
            }

            test("an op command that cannot start is not called missing, and keeps the cause") {
                val cause = ExecException("A problem occurred starting process 'command '/usr/local/bin/op''")
                val execOperations = mockk<ExecOperations> { every { exec(any()) } throws cause }
                val params = TestOnePasswordService.TestParams().apply {
                    opCommand.set("/usr/local/bin/op")
                    references.set(registered.keys)
                }
                val service = TestOnePasswordService(params, execOperations = execOperations)

                val failure = shouldThrow<OnePasswordException> { service.secret("op://v/a/user") }

                failure.message shouldNotContain "not found"
                failure.message shouldContain "could not be run; check it is installed and executable"
                failure.message shouldContain "onePassword.opCommand"
                failure.cause shouldBeSameInstanceAs cause
                shouldThrow<OnePasswordException> { service.secret("op://v/b/token") } shouldBeSameInstanceAs failure
            }
        }
    }
}
