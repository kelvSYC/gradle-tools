package com.kelvsyc.gradle.credentials.fixtures

import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters

/** Test secret: the trimmed text of [Parameters.file], absent when the file does not exist. */
abstract class FileSecretValueSource : ValueSource<String, FileSecretValueSource.Parameters> {
    /** Parameters of [FileSecretValueSource]. */
    interface Parameters : ValueSourceParameters {
        /** The file holding the secret. */
        val file: RegularFileProperty
    }

    override fun obtain(): String? = parameters.file.get().asFile.takeIf { it.exists() }?.readText()?.trim()
}
