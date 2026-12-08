package com.kelvsyc.gradle.onepassword

import org.gradle.api.GradleException

/**
 * Raised when a 1Password secret reference is malformed or the `op` CLI fails.
 *
 * Messages name secret references and `op`'s stderr, never secret values.
 *
 * @param message the failure description
 * @param cause the underlying failure, if any
 */
class OnePasswordException(message: String, cause: Throwable? = null) : GradleException(message, cause)
