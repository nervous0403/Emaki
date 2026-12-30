package com.emaki.core.parser

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal fun JsonPrimitive.stringOrNull(): String? {
    if (this is JsonNull || !isString) return null
    return content
}

internal fun JsonPrimitive.longOrNull(): Long? {
    if (this is JsonNull) return null
    return content.trim().toLongOrNull()
}

internal fun JsonPrimitive.intOrNull(): Int? =
    longOrNull()?.takeIf { it in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt()

internal fun JsonPrimitive.doubleOrNull(): Double? {
    if (this is JsonNull) return null
    return content.trim().toDoubleOrNull()
}

internal fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.stringOrNull()

internal fun JsonObject.long(key: String): Long? = (this[key] as? JsonPrimitive)?.longOrNull()

internal fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull()

internal fun JsonObject.double(key: String): Double? = (this[key] as? JsonPrimitive)?.doubleOrNull()
