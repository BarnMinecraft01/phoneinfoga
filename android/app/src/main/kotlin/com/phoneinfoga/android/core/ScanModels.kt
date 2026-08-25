package com.phoneinfoga.android.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/** Shared parser for every payload crossing the Go boundary. */
internal val PhoneInfogaJson: Json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    encodeDefaults = true
    prettyPrint = false
}

/** Pretty printer used for the "copy / share raw JSON" actions. */
internal val PrettyJson: Json = Json {
    ignoreUnknownKeys = true
    prettyPrint = true
}

/** Mirrors `mobile.NumberInfo`. */
@Serializable
data class NumberInfo(
    val valid: Boolean = false,
    val rawLocal: String = "",
    val local: String = "",
    val e164: String = "",
    val international: String = "",
    val countryCode: Int = 0,
    val country: String = "",
    val carrier: String = "",
)

/** Mirrors `mobile.ScannerInfo`. */
@Serializable
data class ScannerInfo(
    val name: String = "",
    val description: String = "",
)

/** Mirrors `mobile.ScanReport`. */
@Serializable
data class ScanReport(
    val number: NumberInfo = NumberInfo(),
    val results: Map<String, JsonElement> = emptyMap(),
    val errors: Map<String, String> = emptyMap(),
    val skipped: Map<String, String> = emptyMap(),
)

/**
 * Mirrors `mobile.Options`. Empty credentials are sent as empty strings and
 * ignored by the Go side, which keeps the payload shape stable.
 */
@Serializable
data class ScanOptions(
    val numverifyApiKey: String = "",
    val googleApiKey: String = "",
    val googleCseCx: String = "",
    val googleCseMaxResults: Int = 0,
    val disabledScanners: List<String> = emptyList(),
)

/** Mirrors `remote.GoogleSearchDork`. */
@Serializable
data class GoogleSearchDork(
    val number: String = "",
    val dork: String = "",
    val url: String = "",
)

/** Mirrors `remote.GoogleSearchResponse`. */
@Serializable
data class GoogleSearchResult(
    @SerialName("social_media") val socialMedia: List<GoogleSearchDork> = emptyList(),
    @SerialName("disposable_providers") val disposableProviders: List<GoogleSearchDork> = emptyList(),
    val reputation: List<GoogleSearchDork> = emptyList(),
    val individuals: List<GoogleSearchDork> = emptyList(),
    val general: List<GoogleSearchDork> = emptyList(),
)

/** Mirrors `remote.GoogleCSEScannerResponse`. */
@Serializable
data class GoogleCseResult(
    val homepage: String = "",
    @SerialName("result_count") val resultCount: Int = 0,
    @SerialName("total_result_count") val totalResultCount: Int = 0,
    @SerialName("total_request_count") val totalRequestCount: Int = 0,
    val items: List<GoogleCseItem> = emptyList(),
)

/** Mirrors `remote.ResultItem`. */
@Serializable
data class GoogleCseItem(
    val title: String = "",
    val url: String = "",
)

/** Names of the scanners compiled into the engine. */
object Scanners {
    const val LOCAL = "local"
    const val NUMVERIFY = "numverify"
    const val GOOGLE_SEARCH = "googlesearch"
    const val OVH = "ovh"
    const val GOOGLE_CSE = "googlecse"

    /** Scanners that reach the network and therefore need connectivity. */
    val ONLINE = setOf(NUMVERIFY, OVH, GOOGLE_CSE)
}
