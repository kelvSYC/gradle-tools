package com.kelvsyc.gradle.onepassword

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import io.mockk.every
import io.mockk.mockk
import org.gradle.api.provider.Property
import org.gradle.testfixtures.ProjectBuilder

class ValueSourceSpec : FunSpec() {
    private val objects = ProjectBuilder.builder().build().objects

    private fun serviceProperty(service: OnePasswordService): Property<OnePasswordService> =
        objects.property(OnePasswordService::class.java).value(service)

    private fun reference(value: String): Property<String> = objects.property(String::class.java).value(value)

    init {
        test("OnePasswordSecretValueSource returns the service's secret") {
            val service = mockk<OnePasswordService> { every { secret("op://v/i/f") } returns "s3cret" }
            val params = object : OnePasswordSecretValueSource.Params {
                override val service = serviceProperty(service)
                override val reference = reference("op://v/i/f")
            }
            val source = object : OnePasswordSecretValueSource() {
                override fun getParameters() = params
            }

            source.obtain() shouldBe "s3cret"
        }

        test("OnePasswordItemValueSource returns the service's item") {
            val item = OnePasswordItem("id", "title", "v", "LOGIN", emptyList())
            val service = mockk<OnePasswordService> { every { item("op://v/i") } returns item }
            val params = object : OnePasswordItemValueSource.Params {
                override val service = serviceProperty(service)
                override val reference = reference("op://v/i")
            }
            val source = object : OnePasswordItemValueSource() {
                override fun getParameters() = params
            }

            source.obtain() shouldBeSameInstanceAs item
        }

        test("OnePasswordSecretValueSource is absent when the service finds nothing") {
            val service = mockk<OnePasswordService> { every { secret("op://v/i/f") } returns null }
            val params = object : OnePasswordSecretValueSource.Params {
                override val service = serviceProperty(service)
                override val reference = reference("op://v/i/f")
            }

            object : OnePasswordSecretValueSource() {
                override fun getParameters() = params
            }.obtain().shouldBeNull()
        }

        test("OnePasswordItemValueSource is absent when the service finds nothing") {
            val service = mockk<OnePasswordService> { every { item("op://v/i") } returns null }
            val params = object : OnePasswordItemValueSource.Params {
                override val service = serviceProperty(service)
                override val reference = reference("op://v/i")
            }

            object : OnePasswordItemValueSource() {
                override fun getParameters() = params
            }.obtain().shouldBeNull()
        }
    }
}
