package com.kelvsyc.gradle.pkl

import com.sun.net.httpserver.HttpServer
import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.gradle.api.Action
import org.gradle.api.InvalidUserDataException
import org.gradle.api.Project
import org.gradle.api.provider.Provider
import org.gradle.testfixtures.ProjectBuilder
import java.io.File
import java.net.InetSocketAddress

class PklHttpHostsSpec : FunSpec() {
    private lateinit var server: HttpServer
    private val port get() = server.address.port

    private fun Project.valueOf(file: File, configure: Action<PklPathValueSource.Parameters>): Provider<String> =
        providers.pklPath(layout.file(providers.provider { file }), "x", configure)

    private fun Throwable.invalidUserData(): InvalidUserDataException? =
        generateSequence(this) { it.cause }.filterIsInstance<InvalidUserDataException>().firstOrNull()

    private fun main(text: String): File = File(tempdir(), "main.pkl").apply { writeText(text) }

    init {
        beforeSpec {
            server = HttpServer.create(InetSocketAddress("localhost", 0), 0).apply {
                createContext("/ok") { exchange ->
                    val body = "from server".toByteArray()
                    exchange.sendResponseHeaders(200, body.size.toLong())
                    exchange.responseBody.use { it.write(body) }
                }
                createContext("/mod.pkl") { exchange ->
                    val body = "y = \"remote\"".toByteArray()
                    exchange.sendResponseHeaders(200, body.size.toLong())
                    exchange.responseBody.use { it.write(body) }
                }
                createContext("/redirect") { exchange ->
                    exchange.responseHeaders.add("Location", "http://127.0.0.1:${server.address.port}/ok")
                    exchange.sendResponseHeaders(302, -1)
                    exchange.close()
                }
                start()
            }
        }
        afterSpec { server.stop(0) }

        test("a read from an allowed host succeeds") {
            val project = ProjectBuilder.builder().build()
            val file = main("x = read(\"http://localhost:$port/ok\").text")
            project.valueOf(file) {
                it.allowedSchemes.add("http")
                it.allowedHosts.add("localhost")
            }.get() shouldBe "from server"
        }

        test("a read from a host that is not allowed fails") {
            val project = ProjectBuilder.builder().build()
            val file = main("x = read(\"http://localhost:$port/ok\").text")
            val error = shouldThrowAny {
                project.valueOf(file) { it.allowedSchemes.add("http") }.get()
            }.invalidUserData().shouldNotBeNull()
            error.message shouldContain "allowedHosts"
        }

        test("a redirect to a host that is not allowed fails") {
            val project = ProjectBuilder.builder().build()
            val file = main("x = read(\"http://localhost:$port/redirect\").text")
            val error = shouldThrowAny {
                project.valueOf(file) {
                    it.allowedSchemes.add("http")
                    it.allowedHosts.add("localhost")
                }.get()
            }.invalidUserData().shouldNotBeNull()
            error.message shouldContain "127.0.0.1"
        }

        test("a redirect to an allowed host succeeds") {
            val project = ProjectBuilder.builder().build()
            val file = main("x = read(\"http://localhost:$port/redirect\").text")
            project.valueOf(file) {
                it.allowedSchemes.add("http")
                it.allowedHosts.addAll("localhost", "127.0.0.1")
            }.get() shouldBe "from server"
        }

        test("an import from a host that is not allowed fails") {
            val project = ProjectBuilder.builder().build()
            val file = main("import \"http://localhost:$port/mod.pkl\" as m\nx = m.y")
            val error = shouldThrowAny {
                project.valueOf(file) { it.allowedSchemes.add("http") }.get()
            }.invalidUserData().shouldNotBeNull()
            error.message shouldContain "allowedHosts"
        }

        test("an import from an allowed host succeeds") {
            val project = ProjectBuilder.builder().build()
            val file = main("import \"http://localhost:$port/mod.pkl\" as m\nx = m.y")
            project.valueOf(file) {
                it.allowedSchemes.add("http")
                it.allowedHosts.add("localhost")
            }.get() shouldBe "remote"
        }
    }
}
