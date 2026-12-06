package dev.slixcatalog.app.nfc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class Iso15693FramesTest {

    @Test
    fun normalWriteBlockFrameMatchesIso15693Spec() {
        val block = HexCodec.hexToBytes("11 22 33 44")
        val frame = Iso15693Frames.buildNormalWriteBlock(3, block)

        assertEquals("02 21 03 11 22 33 44", HexCodec.bytesToSpacedHex(frame))
    }

    @Test
    fun specialWriteBlockFrameUsesOptionFlagAndLsbFactoryUid() {
        val factoryUidMsb = HexCodec.parseUid8Bytes("E0 07 81 2B 4F 10 4B 15")
        val factoryUidLsb = HexCodec.reverseBytes(factoryUidMsb)
        val block = HexCodec.hexToBytes("11 11 11 11")

        val frame = Iso15693Frames.buildSpecialWriteBlock(factoryUidLsb, 0, block)

        assertEquals(
            "62 21 15 4B 10 4F 2B 81 07 E0 00 11 11 11 11",
            HexCodec.bytesToSpacedHex(frame),
        )
    }

    @Test
    fun gen2MagicUidFramesSplitMsbUidAndNeverUseLayoutCommand0x47() {
        val targetUidMsb = HexCodec.parseUid8Bytes("E0 04 03 50 1C F9 0B 4A")

        val high = Iso15693Frames.buildGen2UidHigh(targetUidMsb)
        val low = Iso15693Frames.buildGen2UidLow(targetUidMsb)

        assertEquals("02 E0 09 40 E0 04 03 50", HexCodec.bytesToSpacedHex(high))
        assertEquals("02 E0 09 41 1C F9 0B 4A", HexCodec.bytesToSpacedHex(low))

        assertNotEquals(0x47.toByte(), high[3])
        assertNotEquals(0x47.toByte(), low[3])
    }
}
