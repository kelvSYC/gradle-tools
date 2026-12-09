package com.kelvsyc.gradle.hashicorp.vault

import com.kelvsyc.gradle.clients.CredentialReference
import com.kelvsyc.gradle.clients.StoredCredential
import com.sun.net.httpserver.HttpServer
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.gradle.testfixtures.ProjectBuilder
import java.io.File
import java.net.InetSocketAddress
import java.util.Collections

abstract class TestVaultClientBuildService : AbstractVaultClientBuildService<VaultBuildServiceParams>()

/** A fake Vault answering the login endpoints with fixed tokens and recording each request's token. */
private class FakeVault : AutoCloseable {
    /** `path token-header` for every request, in order. */
    val requests: MutableList<String> = Collections.synchronizedList(mutableListOf())
    val loginBodies: MutableMap<String, String> = Collections.synchronizedMap(mutableMapOf())

    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { exchange ->
            val path = exchange.requestURI.path
            val body = exchange.requestBody.readBytes().toString(Charsets.UTF_8)
            requests += "$path ${exchange.requestHeaders.getFirst("X-Vault-Token")}"
            val response = when {
                path.endsWith("/login") -> {
                    loginBodies[path] = body
                    val mount = path.removePrefix("/v1/auth/").removeSuffix("/login")
                    """{"auth":{"client_token":"$mount-token","lease_duration":0,"renewable":false}}"""
                }
                path == "/v1/auth/token/lookup-self" -> """{"data":{"ttl":0}}"""
                // KV v2, the driver's default engine version: values nested under data.data
                else -> """{"data":{"data":{"key":"value"}}}"""
            }.toByteArray()
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, response.size.toLong())
            exchange.responseBody.use { it.write(response) }
        }
        start()
    }

    val endpoint = "http://127.0.0.1:${server.address.port}"

    fun tokensFor(path: String): List<String> =
        requests.filter { it.startsWith("$path ") }.map { it.substringAfter(' ') }

    override fun close() = server.stop(0)
}

@OptIn(StoredCredential::class)
class VaultLoginSpec : FunSpec({
    fun service(vault: FakeVault, name: String, configure: VaultBuildServiceParams.() -> Unit) =
        ProjectBuilder.builder().build().gradle.sharedServices.registerIfAbsent(
            name,
            TestVaultClientBuildService::class.java,
        ) {
            parameters.endpoint.set(vault.endpoint)
            parameters.configure()
        }.get()

    test("an AppRole login's token is used for later requests") {
        FakeVault().use { vault ->
            service(vault, "approle") { appRoleAuth("role-id", CredentialReference.Literal("secret-id")) }
                .getKvSecret("secret/app", "key") shouldBe "value"

            vault.tokensFor("/v1/secret/data/app") shouldBe listOf("approle-token")
            vault.loginBodies.getValue("/v1/auth/approle/login") shouldContain "\"role_id\":\"role-id\""
        }
    }

    test("a Kubernetes login's token is used for later requests") {
        FakeVault().use { vault ->
            val jwt = File.createTempFile("k8s", ".jwt").apply { writeText("k8s-jwt\n"); deleteOnExit() }
            service(vault, "kubernetes") { kubernetesAuth("k8s-role", jwt.absolutePath) }
                .getKvSecret("secret/app", "key")

            vault.tokensFor("/v1/secret/data/app") shouldBe listOf("kubernetes-token")
        }
    }

    test("a GCP login sends the configured role and its token is used for later requests") {
        FakeVault().use { vault ->
            service(vault, "gcp") { gcpAuth("gcp-role", CredentialReference.Literal("gcp-jwt")) }
                .getKvSecret("secret/app", "key")

            vault.tokensFor("/v1/secret/data/app") shouldBe listOf("gcp-token")
            vault.loginBodies.getValue("/v1/auth/gcp/login") shouldContain "\"role\":\"gcp-role\""
        }
    }

    test("a GCP login without a role keeps sending the role gcp") {
        FakeVault().use { vault ->
            service(vault, "gcp-default") { gcpAuth(CredentialReference.Literal("gcp-jwt")) }
                .getKvSecret("secret/app", "key")

            vault.loginBodies.getValue("/v1/auth/gcp/login") shouldContain "\"role\":\"gcp\""
        }
    }

    test("token renewal looks up the login's token") {
        FakeVault().use { vault ->
            service(vault, "renewal") { appRoleAuth("role-id", CredentialReference.Literal("secret-id")) }
                .getKvSecret("secret/app", "key")

            vault.tokensFor("/v1/auth/token/lookup-self") shouldContain "approle-token"
        }
    }

    test("a pre-issued token is used for requests") {
        FakeVault().use { vault ->
            service(vault, "token") { tokenAuth(CredentialReference.Literal("pre-issued")) }
                .getKvSecret("secret/app", "key")

            vault.tokensFor("/v1/secret/data/app") shouldBe listOf("pre-issued")
        }
    }

    test("AWS IAM login fails with a pointer to the supported alternative") {
        FakeVault().use { vault ->
            val error = shouldThrow<UnsupportedOperationException> {
                service(vault, "aws-iam") { awsIamAuth() }.getKvSecret("secret/app", "key")
            }

            error.message!! shouldContain "vault login -method=aws"
            vault.requests shouldBe emptyList()
        }
    }
})
