package com.guildgain.app.core.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import retrofit2.HttpException

private val errorJson = Json { ignoreUnknownKeys = true }

/**
 * Parses Fastify / Zod JSON error payloads into concise, user-facing messages
 * preserving `message` and `details.formErrors` / `details.fieldErrors`.
 */
fun parseApiErrorBody(rawBody: String?, statusCode: Int): String {
    val fallback = "HTTP $statusCode"
    val trimmed = rawBody?.trim()
    if (trimmed.isNullOrEmpty()) return fallback

    val root = runCatching { errorJson.parseToJsonElement(trimmed) as? JsonObject }.getOrNull()
        ?: return trimmed.take(220)

    val errorTitle = (root["error"] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
    val message = (root["message"] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

    val detailParts = mutableListOf<String>()
    val detailsObj = root["details"] as? JsonObject
    if (detailsObj != null) {
        val formErrors = detailsObj["formErrors"] as? JsonArray
        formErrors?.forEach { elem ->
            (elem as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }?.let {
                detailParts.add(it)
            }
        }
        val fieldErrors = detailsObj["fieldErrors"] as? JsonObject
        fieldErrors?.forEach { (field, value) ->
            val messages = (value as? JsonArray)?.mapNotNull { elem ->
                (elem as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
            }.orEmpty()
            if (messages.isNotEmpty()) {
                detailParts.add("$field: ${messages.joinToString(", ")}")
            }
        }
    }

    val detailsText = detailParts.joinToString("; ")
    return when {
        message != null && detailsText.isNotEmpty() -> "$message ($detailsText)"
        detailsText.isNotEmpty() -> "${errorTitle ?: "Validation Error"}: $detailsText"
        message != null -> message
        errorTitle != null -> "$errorTitle (HTTP $statusCode)"
        else -> fallback
    }
}

fun Throwable.toUserErrorMessage(fallback: String = "Request failed"): String {
    if (this is HttpException) {
        val rawBody = runCatching { response()?.errorBody()?.string() }.getOrNull()
        return parseApiErrorBody(rawBody, code())
    }
    return message?.takeIf { it.isNotBlank() } ?: fallback
}
