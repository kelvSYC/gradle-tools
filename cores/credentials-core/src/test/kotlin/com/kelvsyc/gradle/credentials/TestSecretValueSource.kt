package com.kelvsyc.gradle.credentials

import org.gradle.api.GradleException
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import java.util.concurrent.ConcurrentHashMap

/**
 * Test secret: the text of [Parameters.file], absent when the file does not exist, or a failure with [Parameters.fail].
 * Counts every read in [obtained], keyed by file name.
 */
abstract class TestSecretValueSource : ValueSource<String, TestSecretValueSource.Parameters> {
    interface Parameters : ValueSourceParameters {
        val file: RegularFileProperty
        val fail: Property<String>
    }

    override fun obtain(): String? {
        val file = parameters.file.get().asFile
        obtained.merge(file.name, 1, Int::plus)
        parameters.fail.orNull?.let { throw GradleException(it) }
        return if (file.exists()) file.readText() else null
    }

    companion object {
        val obtained = ConcurrentHashMap<String, Int>()
    }
}
