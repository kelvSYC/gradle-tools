package com.kelvsyc.gradle.onepassword

/**
 * A field of a 1Password item.
 *
 * [value] and [totp] are secrets: they are left out of [toString].
 *
 * @property id the field ID
 * @property label the field label
 * @property section the label of the field's section (its ID when the section has no label), or `null` outside any section
 * @property type the field type reported by `op`, for example `STRING` or `CONCEALED`
 * @property value the field value, exactly as stored (`""` for an empty field)
 * @property totp the current one-time password of an OTP field, or `null`
 */
class OnePasswordField(
    val id: String,
    val label: String,
    val section: String?,
    val type: String,
    val value: String,
    val totp: String?,
) {
    /** The ID of the field's section, which [section] holds when the section has no label. */
    internal var sectionId: String? = section

    override fun toString(): String = "OnePasswordField(id=$id, label=$label, section=$section, type=$type)"
}

/**
 * A 1Password item as returned by `op item get`.
 *
 * Field values are secrets: [toString] names the item and counts its fields only.
 *
 * @property id the item ID
 * @property title the item title
 * @property vault the vault name
 * @property category the item category, for example `LOGIN`
 * @property fields the item's fields
 */
class OnePasswordItem(
    val id: String,
    val title: String,
    val vault: String,
    val category: String,
    val fields: List<OnePasswordField>,
) {
    /**
     * Finds a field by ID or label.
     *
     * A name matches a field's ID exactly, else its label case-insensitively. A [section] matches a section's ID
     * exactly or its label case-insensitively. Without a [section], a name that matches fields in more than one
     * section is ambiguous.
     *
     * @param name the field ID or label
     * @param section the section ID or label, or `null` for any section
     * @return the field, or `null` if there is none
     * @throws OnePasswordException if several fields match
     */
    fun field(name: String, section: String? = null): OnePasswordField? {
        val matches = matching(name, section)
        if (matches.size > 1) throw OnePasswordException(ambiguousMessage(describe(name, section)))
        return matches.firstOrNull()
    }

    /**
     * Returns the value of a field, see [field] for how [name] is matched.
     *
     * @param name the field ID or label
     * @return the field value
     * @throws OnePasswordException if the field is absent or ambiguous
     */
    operator fun get(name: String): String =
        field(name)?.value ?: throw OnePasswordException("Item '$title' has no field '$name'")

    internal fun matching(name: String, section: String?): List<OnePasswordField> {
        val inSection = fields.filter { section == null || it.inSection(section) }
        val byId = inSection.filter { it.id == name }
        return byId.ifEmpty { inSection.filter { it.label.equals(name, ignoreCase = true) } }
    }

    private fun OnePasswordField.inSection(name: String): Boolean =
        sectionId == name || section.equals(name, ignoreCase = true)

    override fun toString(): String = "OnePasswordItem(id=$id, title=$title, vault=$vault, fields=${fields.size})"

    internal companion object {
        fun ambiguousMessage(what: String): String = "$what is ambiguous: several fields match"

        fun describe(name: String, section: String?): String =
            if (section == null) "Field '$name'" else "Field '$section/$name'"
    }
}
