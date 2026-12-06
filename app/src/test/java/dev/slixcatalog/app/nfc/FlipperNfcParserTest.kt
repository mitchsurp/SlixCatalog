package dev.slixcatalog.app.nfc

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class FlipperNfcParserTest {

    private val sampleSlixNfc = """
        Filetype: Flipper NFC device
        Version: 4
        # Comment line
        Device type: SLIX
        UID: E0 04 03 50 1C F9 0B 4A
        DSFID: 00
        AFI: 00
        IC Reference: 03
        Lock DSFID: false
        Lock AFI: false
        Block Count: 8
        Block Size: 04
        Data Content: 7C B7 A7 33 B9 B3 37 DF 42 E1 2B 75 54 AD EA 46 E2 C3 2A 9E 85 74 0A F6 A0 F2 DB 34 5D D6 FC F1
        Security Status: 00 00 00 00 00 00 00 00
        Capabilities: Default
        Privacy Mode: false
    """.trimIndent()

    @Test
    fun parsesStandardFlipperSlixFile() {
        val parsed = FlipperNfcParser.parse(sampleSlixNfc)

        assertEquals("E00403501CF90B4A", parsed.uidHexCompact)
        assertEquals("E0 04 03 50 1C F9 0B 4A", parsed.uidHexSpaced)
        assertEquals(8, parsed.blockCount)
        assertEquals(4, parsed.blockSize)
        assertEquals(32, parsed.data.size)
        assertEquals(0x7C.toByte(), parsed.data[0])
        assertEquals(0xF1.toByte(), parsed.data[31])
    }

    @Test
    fun serializeAndReparseRoundTripMatches() {
        val parsed = FlipperNfcParser.parse(sampleSlixNfc)
        val stripped = parsed.copy(rawContent = "")
        val serialized = FlipperNfcParser.serialize(stripped)
        val reparsed = FlipperNfcParser.parse(serialized)

        assertEquals(parsed.uidHexCompact, reparsed.uidHexCompact)
        assertEquals(parsed.blockCount, reparsed.blockCount)
        assertEquals(parsed.blockSize, reparsed.blockSize)
        assertArrayEquals(parsed.data, reparsed.data)
    }

    @Test
    fun throwsOnMissingUidField() {
        val invalid = """
            Filetype: Flipper NFC device
            Block Count: 8
            Block Size: 04
            Data Content: 00 00 00 00
        """.trimIndent()

        assertThrows(IllegalArgumentException::class.java) {
            FlipperNfcParser.parse(invalid)
        }
    }
}
