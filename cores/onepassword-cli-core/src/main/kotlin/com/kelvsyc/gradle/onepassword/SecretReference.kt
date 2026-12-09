package com.kelvsyc.gradle.onepassword

/**
 * A parsed 1Password secret reference, `op://vault/item/[section/]field[?attribute=otp|type]`.
 *
 * A reference is not a secret and may appear anywhere.
 *
 * @property raw the reference as written
 * @property vault the vault name or ID
 * @property item the item name or ID
 * @property section the optional section name
 * @property field the field name, or `null` for an item reference
 * @property attribute the optional field attribute (`otp` or `type`)
 */
internal data class SecretReference(
    val raw: String,
    val vault: String,
    val item: String,
    val section: String?,
    val field: String?,
    val attribute: String?,
) {
    /** The reference of the item that holds this secret, `op://vault/item`. */
    val itemReference: String get() = "$SCHEME$vault/$item"

    /** Whether this reference names a one-time password (`?attribute=otp`), whose value changes every 30 seconds. */
    val isOneTimePassword: Boolean get() = attribute == OTP

    companion object {
        private const val SCHEME = "op://"
        private const val ATTRIBUTE_PREFIX = "attribute="
        private const val ITEM_SEGMENTS = 2
        private const val FIELD_SEGMENTS = 3
        private const val SECTION_FIELD_SEGMENTS = 4
        private const val OTP = "otp"
        private val ATTRIBUTES = setOf(OTP, "type")

        /**
         * Parses a field reference.
         *
         * @param raw the reference
         * @return the parsed reference
         * @throws OnePasswordException if the syntax is invalid
         */
        fun parse(raw: String): SecretReference {
            val (path, attribute) = split(raw)
            val segments = segmentsOf(raw, path)
            if (segments.size < ITEM_SEGMENTS) invalid(raw)
            val (vault, item) = segments
            val rest = segments.drop(ITEM_SEGMENTS)
            return when (segments.size) {
                FIELD_SEGMENTS -> SecretReference(raw, vault, item, null, rest[0], attribute)
                SECTION_FIELD_SEGMENTS -> SecretReference(raw, vault, item, rest[0], rest[1], attribute)
                else -> invalid(raw)
            }
        }

        /**
         * Parses an item reference, `op://vault/item`.
         *
         * @param raw the reference
         * @return the parsed reference, with no field
         * @throws OnePasswordException if the syntax is invalid, the reference names a field or has a query
         */
        fun parseItem(raw: String): SecretReference {
            if (raw.contains('?')) invalid(raw)
            val segments = segmentsOf(raw, raw)
            if (segments.size != ITEM_SEGMENTS) invalid(raw)
            return SecretReference(raw, segments[0], segments[1], null, null, null)
        }

        private fun split(raw: String): Pair<String, String?> {
            val query = raw.substringAfter('?', "")
            if (!raw.contains('?')) return raw to null
            if (!query.startsWith(ATTRIBUTE_PREFIX)) invalid(raw)
            val attribute = query.removePrefix(ATTRIBUTE_PREFIX)
            if (attribute !in ATTRIBUTES) invalid(raw)
            return raw.substringBefore('?') to attribute
        }

        private fun segmentsOf(raw: String, path: String): List<String> {
            if (!path.startsWith(SCHEME)) invalid(raw)
            val segments = path.removePrefix(SCHEME).split('/')
            if (segments.any { it.isEmpty() }) invalid(raw)
            return segments
        }

        private fun invalid(raw: String): Nothing =
            throw OnePasswordException("Invalid 1Password secret reference '$raw'")
    }
}
