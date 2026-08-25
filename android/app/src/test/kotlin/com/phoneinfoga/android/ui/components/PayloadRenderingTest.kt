package com.phoneinfoga.android.ui.components

import com.phoneinfoga.android.core.PhoneInfogaJson
import com.phoneinfoga.android.core.Scanners
import kotlinx.serialization.json.JsonElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PayloadRenderingTest {

    private fun json(raw: String): JsonElement =
        PhoneInfogaJson.decodeFromString(JsonElement.serializer(), raw)

    @Test
    fun `humanizes snake_case keys`() {
        assertEquals("International format", humanizeKey("international_format"))
        assertEquals("Country code", humanizeKey("country_code"))
        assertEquals("Valid", humanizeKey("valid"))
    }

    @Test
    fun `humanizes camelCase keys`() {
        assertEquals("Raw local", humanizeKey("rawLocal"))
        assertEquals("Country code", humanizeKey("countryCode"))
    }

    @Test
    fun `renders the local scanner as detail rows`() {
        val rendered = renderPayload(
            Scanners.LOCAL,
            json("""{"e164":"+33612345678","country":"FR","carrier":""}"""),
        )

        val details = rendered as RenderedPayload.Details
        // The empty carrier is dropped rather than shown as a blank row.
        assertEquals(2, details.rows.size)
        assertTrue(details.rows.any { it.label == "E164" && it.value == "+33612345678" })
        assertTrue(details.rows.any { it.label == "Country" && it.value == "FR" })
    }

    @Test
    fun `renders google search dorks as link groups`() {
        val rendered = renderPayload(
            Scanners.GOOGLE_SEARCH,
            json(
                """
                {
                  "social_media":[{"number":"+33612345678","dork":"site:facebook.com","url":"https://example.test/a"}],
                  "disposable_providers":[],
                  "reputation":[{"number":"+33612345678","dork":"reputation","url":"https://example.test/b"}],
                  "individuals":[],
                  "general":[]
                }
                """.trimIndent(),
            ),
        )

        val links = rendered as RenderedPayload.Links
        // Empty categories are omitted entirely.
        assertEquals(listOf("Social media", "Reputation"), links.groups.map { it.title })
        assertEquals("site:facebook.com", links.groups.first().links.first().label)
        assertEquals("https://example.test/a", links.groups.first().links.first().url)
    }

    @Test
    fun `renders google cse results with counters and items`() {
        val rendered = renderPayload(
            Scanners.GOOGLE_CSE,
            json(
                """
                {"homepage":"https://example.test","result_count":2,"total_result_count":9,
                 "total_request_count":1,
                 "items":[{"title":"First","url":"https://example.test/1"},
                          {"title":"","url":"https://example.test/2"}]}
                """.trimIndent(),
            ),
        )

        val links = rendered as RenderedPayload.Links
        assertTrue(links.rows.any { it.label == "Homepage" })
        assertTrue(links.rows.any { it.label == "Total results" && it.value == "9" })
        assertEquals(2, links.groups.single().links.size)
        // A missing title falls back to the URL so the row is never blank.
        assertEquals("https://example.test/2", links.groups.single().links[1].label)
    }

    @Test
    fun `falls back to key value rows for unknown scanners`() {
        val rendered = renderPayload("some-plugin", json("""{"foo_bar":"baz","count":3}"""))

        val details = rendered as RenderedPayload.Details
        assertEquals(2, details.rows.size)
        assertTrue(details.rows.any { it.label == "Foo bar" && it.value == "baz" })
        assertTrue(details.rows.any { it.label == "Count" && it.value == "3" })
    }

    @Test
    fun `flattens primitive arrays into a single row`() {
        val rendered = renderPayload("some-plugin", json("""{"tags":["a","b","c"]}"""))

        val details = rendered as RenderedPayload.Details
        assertEquals("a, b, c", details.rows.single().value)
    }

    @Test
    fun `falls back to raw json when nothing is renderable`() {
        val rendered = renderPayload("some-plugin", json("""{"nested":{"deep":true}}"""))
        assertTrue(rendered is RenderedPayload.Raw)
    }

    @Test
    fun `treats a null payload as empty`() {
        assertEquals(RenderedPayload.Empty, renderPayload(Scanners.LOCAL, null))
        assertEquals(RenderedPayload.Empty, renderPayload(Scanners.LOCAL, json("null")))
    }

    @Test
    fun `handles a malformed google search payload without throwing`() {
        // Wrong shape for the scanner: must degrade, not crash.
        val rendered = renderPayload(Scanners.GOOGLE_SEARCH, json("""{"social_media":"nope"}"""))
        assertTrue(rendered is RenderedPayload.Details || rendered is RenderedPayload.Raw)
    }
}
