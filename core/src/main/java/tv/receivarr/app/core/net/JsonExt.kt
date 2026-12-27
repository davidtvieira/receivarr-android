package tv.receivarr.app.core.net

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

// Xtream answers mix numbers and numeric strings ("max_connections": "2"); these read both.

fun JsonElement?.obj(): JsonObject? = this as? JsonObject

/** The objects of an array (nothing when this isn't one). */
fun JsonElement?.objects(): List<JsonObject> = (this as? JsonArray).orEmpty().mapNotNull { it.obj() }

fun JsonObject.str(key: String): String? =
    (this[key] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.content?.takeIf { it.isNotEmpty() }

fun JsonObject.int(key: String, default: Int = 0): Int =
    str(key)?.toDoubleOrNull()?.toInt() ?: default

fun JsonObject.bool(key: String, default: Boolean = false): Boolean =
    when (str(key)?.lowercase()) {
        "true", "1" -> true
        "false", "0" -> false
        else -> default
    }

fun JsonObject.child(key: String): JsonObject? = this[key]?.let { it as? JsonObject }

fun JsonObject.long(key: String, default: Long = 0): Long =
    (this[key] as? JsonPrimitive)?.content?.toDoubleOrNull()?.toLong() ?: default
