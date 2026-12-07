@file:OptIn(StoredCredential::class)

package com.kelvsyc.gradle.clients

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import org.gradle.testfixtures.ProjectBuilder

class CredentialReferenceSpec : FunSpec({
    test("Literal resolves to its value") {
        CredentialReference.Literal("s3cret").resolve() shouldBe "s3cret"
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

