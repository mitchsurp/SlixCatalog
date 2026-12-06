package dev.slixcatalog.app.data.matching

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TonieMatcherTest {

    private val sampleMetadata = listOf(
        MetadataRecord(
            model = "100001",
            language = "en-us",
            title = "Cars - Lightning McQueen",
            series = "Cars",
            episodes = "Lightning McQueen",
            tracks = listOf("Real Gone", "Life Is a Highway", "Story"),
            picUrl = "https://example.com/mcqueen.png",
        ),
        MetadataRecord(
            model = "100002",
            language = "de-de",
            title = "Käpt'n Blaubär - Die besten Geschichten",
            series = "Käpt'n Blaubär",
            episodes = "Die besten Geschichten",
            tracks = listOf("Seemannsgarn"),
            picUrl = "https://example.com/blaubaer.png",
        ),
        MetadataRecord(
            model = "100003",
            language = "en-us",
            title = "Bluey - Bluey",
            series = "Bluey",
            episodes = "Bluey",
            tracks = listOf("Keepy Uppy", "Magic Xylophone"),
            picUrl = "https://example.com/bluey.png",
        ),
    )

    @Test
    fun matchesUmbrellaPixarFolderUsingSeriesAlias() {
        val result = TonieMatcher.autoMatch(
            languageFolder = "English",
            seriesPath = "Disney and Pixar",
            fileName = "Lightning McQueen.nfc",
            metadata = sampleMetadata,
        )

        assertNotNull(result)
        assertEquals("100001", result!!.record.model)
    }

    @Test
    fun matchesGermanTransliteratedUmlauts() {
        val result = TonieMatcher.autoMatch(
            languageFolder = "German",
            seriesPath = "Kaeptn Blaubaer",
            fileName = "Die besten Geschichten.nfc",
            metadata = sampleMetadata,
        )

        assertNotNull(result)
        assertEquals("100002", result!!.record.model)
    }

    @Test
    fun returnsNullInsteadOfWrongMatchWhenConfidenceLow() {
        val result = TonieMatcher.autoMatch(
            languageFolder = "English",
            seriesPath = "Custom",
            fileName = "mystery_unreleased_dump_04.nfc",
            metadata = sampleMetadata,
        )

        assertNull(result)
    }

    @Test
    fun plexSearchFindsFigurineByTrackName() {
        val results = TonieMatcher.searchCandidates(
            query = "Keepy Uppy",
            languagePrefix = "en-",
            metadata = sampleMetadata,
        )

        assertTrue(results.isNotEmpty())
        assertEquals("100003", results.first().record.model)
    }
}
