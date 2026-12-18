package com.kelvsyc.gradle.onepassword

import com.kelvsyc.gradle.credentials.CredentialChainsExtension
import com.kelvsyc.gradle.plugins.CredentialsPlugin
import com.kelvsyc.gradle.plugins.OnePasswordCliPlugin
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.gradle.testfixtures.ProjectBuilder

class OnePasswordSourceSpec : FunSpec({
    test("source() describes the reference") {
        val project = ProjectBuilder.builder().build()
        project.pluginManager.apply(OnePasswordCliPlugin::class.java)
        val onePassword = project.extensions.getByType(OnePasswordExtension::class.java)

        onePassword.source("op://v/i/f").description shouldBe "1Password secret op://v/i/f"
    }

    test("a chain falls through a 1Password link whose op is missing, without running op") {
        val project = ProjectBuilder.builder().build()
        project.pluginManager.apply(OnePasswordCliPlugin::class.java)
        project.pluginManager.apply(CredentialsPlugin::class.java)
        val onePassword = project.extensions.getByType(OnePasswordExtension::class.java)
        val credentials = project.extensions.getByType(CredentialChainsExtension::class.java)
        onePassword.opCommand.set("/nonexistent/op")
        System.setProperty("onepassword.source.spec", "fallback")
        try {
            val chain = credentials.register("token") {
                from(onePassword.source("op://v/i/f"))
                from(credentials.systemProperty("onepassword.source.spec"))
            }.get()

            chain.value.get() shouldBe "fallback"
        } finally {
            System.clearProperty("onepassword.source.spec")
        }
    }

    test("the guard's reason reaches the exhaustion message") {
        val project = ProjectBuilder.builder().build()
        project.pluginManager.apply(OnePasswordCliPlugin::class.java)
        project.pluginManager.apply(CredentialsPlugin::class.java)
        val onePassword = project.extensions.getByType(OnePasswordExtension::class.java)
        val credentials = project.extensions.getByType(CredentialChainsExtension::class.java)
        onePassword.opCommand.set("/nonexistent/op")
        val chain = credentials.register("token") { from(onePassword.source("op://v/i/f")) }.get()

        val message = runCatching { chain.value.get() }.exceptionOrNull()!!.stackTraceToString()
        message shouldContain "- 1Password secret op://v/i/f: not applicable: op command '/nonexistent/op' not found"
    }
})
