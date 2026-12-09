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

/** The most references an exception message lists. */
private const val LISTED_REFERENCES = 5

/**
 * Renders secret references for an exception message: the first five, then how many more there are.
 *
 * @param references the references
 * @return the references separated by `, `; past five, the first five followed by `… and N more`
 */
internal fun describeReferences(references: Collection<String>): String {
    val listed = references.take(LISTED_REFERENCES).joinToString(", ")
    val more = references.size - LISTED_REFERENCES
    return if (more > 0) "$listed … and $more more" else listed
}
