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
            model = "10001644",
            language = "en-gb",
            title = "Bluey - Bluey Tonie",
            series = "Bluey",
            episodes = "Bluey Tonie",
            tracks = listOf("Keepy Uppy", "Magic Xylophone"),
            picUrl = "https://example.com/bluey.png",
        ),
        MetadataRecord(
            model = "11004170",
            language = "en-gb",
            title = "Bluey - Multipack - Bluey, Bingo, Muffin",
            series = "Bluey",
            episodes = "Multipack - Bluey, Bingo, Muffin",
            tracks = listOf("Keepy Uppy", "Grannies"),
            picUrl = "https://example.com/bluey_multipack.png",
        ),
        MetadataRecord(
            model = "11002622",
            language = "en-us",
            title = "Amelia Bedelia & Friends Book Tonies - 4 Pack",
            series = "Amelia Bedelia & Friends Book Tonies",
            episodes = "4 Pack",
            tracks = listOf("Arise and Shine"),
            picUrl = "https://example.com/amelia_4pack.png",
        ),
        MetadataRecord(
            model = "11001766",
            language = "en-us",
            title = "Crayola Art Adventures Pocket Tonies - 4 Pack",
            series = "Crayola Art Adventures Pocket Tonies",
            episodes = "4 Pack",
            tracks = emptyList(),
            picUrl = "https://example.com/crayola_4pack.png",
        ),
        MetadataRecord(
            model = "10009999",
            language = "en-us",
            title = "Nap Time - Nature Sounds",
            series = "Nap Time",
            episodes = "Nature Sounds",
            tracks = emptyList(),
            picUrl = "https://example.com/naptime.png",
        ),
        MetadataRecord(
            model = "10008888",
            language = "en-us",
            title = "Gracie's Corner - Gracie's Corner",
            series = "Gracie's Corner",
            episodes = "Gracie's Corner",
            tracks = emptyList(),
            picUrl = "https://example.com/gracie.png",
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
    fun blueyPrefersSingleFigurineWhileBingoAndMuffinMatchMultipack() {
        val index = TonieMatcher.buildIndex(sampleMetadata)

        val bluey = index.autoMatch("English", "Bluey", "Bluey.nfc")
        val bingo = index.autoMatch("English", "Bluey", "Bingo.nfc")
        val muffin = index.autoMatch("English", "Bluey", "Muffin.nfc")

        assertEquals("10001644", bluey?.record?.model)
        assertEquals("11004170", bingo?.record?.model)
        assertEquals("11004170", muffin?.record?.model)
    }

    @Test
    fun ameliaBedeliaFallsBackTo4PackArtwork() {
        val index = TonieMatcher.buildIndex(sampleMetadata)
        val result = index.autoMatch("English", "Amelia Bedelia and Friends", "Arise and Shine.nfc")

        assertNotNull(result)
        assertEquals("11002622", result!!.record.model)
        assertTrue(result.isPackFallback)
        assertTrue(TonieMatcher.isPackMetadata(result.record.title, result.record.series, result.record.episodes))
    }

    @Test
    fun cleverToniesSoundsIsNotHijackedByUnrelatedSeriesAndFallsBackToCrayolaPack() {
        val index = TonieMatcher.buildIndex(sampleMetadata)
        val result = index.autoMatch("English", "Clever Tonies Set/Crayola Art Adventures", "Sounds.nfc")

        assertNotNull(result)
        assertEquals("11001766", result!!.record.model)
        assertTrue(result.isPackFallback)
    }

    @Test
    fun matchesApostropheFreeFilenamesLikeGraciesCorner() {
        val index = TonieMatcher.buildIndex(sampleMetadata)
        val result = index.autoMatch("English", "Gracies Corner", "Gracies Corner.nfc")

        assertNotNull(result)
        assertEquals("10008888", result!!.record.model)
    }

    @Test
    fun returnsNullInsteadOfWrongMatchWhenConfidenceLow() {
        val result = TonieMatcher.autoMatch(
            languageFolder = "English",
            seriesPath = "Other",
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
        assertEquals("10001644", results.first().record.model)
    }
}
