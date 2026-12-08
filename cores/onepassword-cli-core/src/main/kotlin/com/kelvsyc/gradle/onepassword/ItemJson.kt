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
 * @throws OnePasswordException if the JSON is malformed or is not an item; the message never echoes the input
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
 * @param reference a field reference (not an item reference)
 * @return the field value, its one-time password (`attribute=otp`) or its type (`attribute=type`)
 * @throws OnePasswordException if the field is absent or ambiguous, or has no one-time password
 */
internal fun OnePasswordItem.resolve(reference: SecretReference): String {
    val name = reference.field ?: fail("'${reference.raw}' is an item reference, not a field reference")
    val matches = matching(name, reference.section)
    if (matches.size > 1) fail("Secret reference '${reference.raw}' is ambiguous: several fields match")
    val field = matches.firstOrNull() ?: fail("Secret reference '${reference.raw}' matches no field of item '$title'")
    return when (reference.attribute) {
        "otp" -> field.totp ?: fail("Secret reference '${reference.raw}' has no one-time password")
        "type" -> field.type
        else -> field.value
    }
}

private fun Map<*, *>.string(key: String): String? = this[key] as? String

private fun Map<*, *>.toField(): OnePasswordField? {
    val id = string("id") ?: return null
    val section = this["section"] as? Map<*, *>
    val sectionId = section?.string("id")
    val field = OnePasswordField(
        id = id,
        label = string("label") ?: id,
        section = section?.string("label") ?: sectionId,
        type = string("type") ?: "",
        value = string("value") ?: "",
        totp = string("totp"),
    )
    field.sectionId = sectionId
    return field
}
