package com.kelvsyc.gradle.aws.java.secretsmanager

import org.gradle.api.GradleException
import org.gradle.api.logging.Logging
import software.amazon.awssdk.core.exception.SdkException
import software.amazon.awssdk.services.secretsmanager.model.ResourceNotFoundException

internal const val STORE = "AWS Secrets Manager"
internal const val NOT_FOUND_CODE = "ResourceNotFoundException"

private val logger = Logging.getLogger("com.kelvsyc.gradle.aws.java.secretsmanager")

/** Returns [value], or fails because secret [name] holds binary data when it is null. */
internal fun secretString(name: String, value: String?): String =
    value ?: throw GradleException("$STORE secret '$name' holds binary data, not a string")

/** Returns null (absent) when [e] says secret [name] does not exist; otherwise fails naming the secret. */
internal fun notFoundOrThrow(name: String, e: SdkException): String? {
    if (e !is ResourceNotFoundException) {
        throw GradleException("$STORE secret '$name' could not be read: ${e.message}", e)
    }
    logger.info("{} secret '{}' not found", STORE, name)
    return null
}
