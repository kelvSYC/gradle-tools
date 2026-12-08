@file:OptIn(StoredCredential::class)

package com.kelvsyc.gradle.clients

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldNotContain
import org.gradle.testfixtures.ProjectBuilder

class CredentialReferenceSpec : FunSpec({
    test("Literal resolves to its value") {
        CredentialReference.Literal("s3cret").resolve() shouldBe "s3cret"
    }

    test("Literal has no copy or componentN to create one without the opt-in") {
        CredentialReference.Literal::class.java.methods.map { it.name }
            .filter { it == "copy" || it.startsWith("copy$") || it.startsWith("component") } shouldBe emptyList()
    }

    test("Literals with the same value are equal") {
        CredentialReference.Literal("s3cret") shouldBe CredentialReference.Literal("s3cret")
        CredentialReference.Literal("s3cret").hashCode() shouldBe CredentialReference.Literal("s3cret").hashCode()
        CredentialReference.Literal("s3cret") shouldNotBe CredentialReference.Literal("other")
    }

    test("Literal toString does not show the value") {
        CredentialReference.Literal("s3cret").toString() shouldNotContain "s3cret"
    }

    test("asCredentialReference wraps the provider's value in a Literal") {
        val providers = ProjectBuilder.builder().build().providers
        providers.provider { "s3cret" }.asCredentialReference().get() shouldBe CredentialReference.Literal("s3cret")
    }

    test("asCredentialReference is absent when the provider is") {
        val providers = ProjectBuilder.builder().build().providers
        providers.provider<String> { null }.asCredentialReference().isPresent shouldBe false
    }

    test("asCredentialReference does not compute the value until it is read") {
        val providers = ProjectBuilder.builder().build().providers
        var computed = false
        val ref = providers.provider { computed = true; "s3cret" }.asCredentialReference()
        computed shouldBe false
        ref.get()
        computed shouldBe true
    }
})

