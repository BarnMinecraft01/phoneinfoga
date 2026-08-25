package com.phoneinfoga.android.ui.components

import com.phoneinfoga.android.core.GoogleCseResult
import com.phoneinfoga.android.core.GoogleSearchResult
import com.phoneinfoga.android.core.PhoneInfogaJson
import com.phoneinfoga.android.core.PrettyJson
import com.phoneinfoga.android.core.Scanners
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

data class DetailRow(val label: String, val value: String)

data class LinkRow(val label: String, val url: String)

data class LinkGroup(val title: String, val links: List<LinkRow>)

/** A scanner payload prepared for display. */
sealed interface RenderedPayload {
    data class Details(val rows: List<DetailRow>) : RenderedPayload
    data class Links(val groups: List<LinkGroup>, val rows: List<DetailRow> = emptyList()) :
        RenderedPayload

    data class Raw(val text: String) : RenderedPayload
    data object Empty : RenderedPayload
}

/**
 * Turns a scanner's JSON payload into something readable. Known scanners get a
 * purpose-built layout; anything else — including third-party plugins — falls
 * back to a flattened key/value view, and then to raw JSON.
 */
fun renderPayload(scanner: String, payload: JsonElement?): RenderedPayload {
    if (payload == null || payload is JsonNull) return RenderedPayload.Empty

    return when (scanner) {
        Scanners.GOOGLE_SEARCH -> renderGoogleSearch(payload)
        Scanners.GOOGLE_CSE -> renderGoogleCse(payload)
        else -> renderGeneric(payload)
    }
}

private fun renderGoogleSearch(payload: JsonElement): RenderedPayload {
    val parsed = runCatching {
        PhoneInfogaJson.decodeFromJsonElement(GoogleSearchResult.serializer(), payload)
    }.getOrElse { return renderGeneric(payload) }

    val groups = listOf(
        "Social media" to parsed.socialMedia,
        "Disposable providers" to parsed.disposableProviders,
        "Reputation" to parsed.reputation,
        "Individuals" to parsed.individuals,
        "General" to parsed.general,
    ).mapNotNull { (title, dorks) ->
        if (dorks.isEmpty()) {
            null
        } else {
            LinkGroup(title, dorks.map { LinkRow(label = it.dork.ifBlank { it.url }, url = it.url) })
        }
    }

    return if (groups.isEmpty()) RenderedPayload.Empty else RenderedPayload.Links(groups)
}

private fun renderGoogleCse(payload: JsonElement): RenderedPayload {
    val parsed = runCatching {
        PhoneInfogaJson.decodeFromJsonElement(GoogleCseResult.serializer(), payload)
    }.getOrElse { return renderGeneric(payload) }

    val rows = buildList {
        if (parsed.homepage.isNotBlank()) add(DetailRow("Homepage", parsed.homepage))
        add(DetailRow("Results shown", parsed.resultCount.toString()))
        add(DetailRow("Total results", parsed.totalResultCount.toString()))
        add(DetailRow("Requests made", parsed.totalRequestCount.toString()))
    }

    val groups = if (parsed.items.isEmpty()) {
        emptyList()
    } else {
        listOf(
            LinkGroup(
                title = "Results",
                links = parsed.items.map { LinkRow(it.title.ifBlank { it.url }, it.url) },
            ),
        )
    }

    return RenderedPayload.Links(groups = groups, rows = rows)
}

private fun renderGeneric(payload: JsonElement): RenderedPayload {
    val obj = payload as? JsonObject ?: return RenderedPayload.Raw(prettyPrint(payload))

    val rows = obj.mapNotNull { (key, value) ->
        val rendered = renderScalar(value) ?: return@mapNotNull null
        DetailRow(humanizeKey(key), rendered)
    }

    return if (rows.isEmpty()) RenderedPayload.Raw(prettyPrint(payload)) else RenderedPayload.Details(rows)
}

/** Returns a displayable string for scalars and simple arrays, else null. */
private fun renderScalar(value: JsonElement): String? = when (value) {
    is JsonPrimitive -> value.content.takeIf { it.isNotBlank() && it != "null" }
    is JsonArray -> value
        .mapNotNull { (it as? JsonPrimitive)?.content }
        .takeIf { it.size == value.size && it.isNotEmpty() }
        ?.joinToString(", ")

    else -> null
}

/** `international_format` -> `International format`. */
internal fun humanizeKey(key: String): String {
    val words = key
        .replace('_', ' ')
        .replace(Regex("([a-z0-9])([A-Z])"), "$1 $2")
        .trim()
        .lowercase()
    return words.replaceFirstChar { it.uppercase() }
}

private fun prettyPrint(element: JsonElement): String =
    runCatching { PrettyJson.encodeToString(JsonElement.serializer(), element) }
        .getOrElse { element.toString() }
