package com.kelvsyc.gradle.onepassword

import com.squareup.moshi.JsonDataException
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import java.io.IOException

private val itemAdapter by lazy {
    Moshi.Builder().build().adapter<Map<String, Any?>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java),
    )
}

/**
 * Parses the output of `op item get <item> --vault <vault> --format json`.
 *
 * A field with no `value` is empty (`""`). A section without a label is named by its ID.
 *
 * @param json the `op` output
 * @return the item
 * @throws OnePasswordException if the JSON is malformed, is not an item, or has a field whose `value` or `totp` is not a
 *   string; the message never echoes the input
 */
internal fun parseItemJson(json: String): OnePasswordItem {
    val root = readRoot(json)
    val id = root.string("id") ?: fail("op item JSON has no id")
    val vault = (root["vault"] as? Map<*, *>)?.get("name") as? String
    return OnePasswordItem(
        id = id,
        title = root.string("title") ?: "",
        vault = vault ?: "",
        category = root.string("category") ?: "",
        fields = (root["fields"] as? List<*>).orEmpty().mapNotNull { (it as? Map<*, *>)?.toField() },
    )
}

private fun readRoot(json: String): Map<String, Any?> {
    val root = try {
        itemAdapter.fromJson(json)
    } catch (e: IOException) {
        throw OnePasswordException("Could not parse the item JSON from op: ${e.message}", e)
    } catch (e: JsonDataException) {
        throw OnePasswordException("Could not parse the item JSON from op: ${e.message}", e)
    }
    return root ?: fail("op returned no item JSON")
}

private fun fail(message: String): Nothing = throw OnePasswordException(message)

/**
 * Returns the value a reference names in this item.
 *
 * A reference with an attribute is not resolved here: `op read` answers it (see [OnePasswordService]).
 *
 * @param reference a field reference (not an item reference) without an attribute
 * @return the field value
 * @throws OnePasswordException if the field is absent or ambiguous
 * @throws IllegalArgumentException if the reference has an attribute
 */
internal fun OnePasswordItem.resolve(reference: SecretReference): String {
    require(reference.attribute == null) { "'${reference.raw}' has an attribute; resolve it with op read" }
    val name = reference.field ?: fail("'${reference.raw}' is an item reference, not a field reference")
    val matches = matching(name, reference.section)
    if (matches.size > 1) fail("Secret reference '${reference.raw}' is ambiguous: several fields match")
    val field = matches.firstOrNull() ?: fail("Secret reference '${reference.raw}' matches no field of item '$title'")
    return field.value
}

private fun Map<*, *>.string(key: String): String? = this[key] as? String

/** Returns the secret string under [key], `null` when absent; any other type fails naming the field, not the value. */
private fun Map<*, *>.secretString(key: String, fieldId: String): String? = when (val value = this[key]) {
    null -> null
    is String -> value
    else -> fail("Field '$fieldId' of the op item JSON has a $key that is not a string")
}

private fun Map<*, *>.toField(): OnePasswordField? {
    val id = string("id") ?: return null
    val section = this["section"] as? Map<*, *>
    val sectionId = section?.string("id")
    return OnePasswordField(
        id = id,
        label = string("label") ?: id,
        section = section?.string("label") ?: sectionId,
        type = string("type") ?: "",
        value = secretString("value", id) ?: "",
        totp = secretString("totp", id),
        sectionId = sectionId,
    )
}
