package dev.slixcatalog.app.nfc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class Iso15693FramesTest {

    @Test
    fun selectCardFrameUsesAddressedFlagAndLsbUid() {
        val uidMsb = HexCodec.parseUid8Bytes("E0 04 03 50 1C F9 0B 4A")
        val frame = Iso15693Frames.buildSelectCard(uidMsb)

        assertEquals(
            "22 25 4A 0B F9 1C 50 03 04 E0",
            HexCodec.bytesToSpacedHex(frame),
        )
    }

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
    fun gen2MagicUidFramesUseLsbWireOrderAndNeverEmitLayoutCommand0x47() {
        val targetUidMsb = HexCodec.parseUid8Bytes("E0 04 03 50 1C F9 0B 4A")

        val word40 = Iso15693Frames.buildGen2UidWord40(targetUidMsb)
        val word41 = Iso15693Frames.buildGen2UidWord41(targetUidMsb)

        // ISO15693 wire order (LSB-first): 4A 0B F9 1C | 50 03 04 E0
        assertEquals("02 E0 09 40 4A 0B F9 1C", HexCodec.bytesToSpacedHex(word40))
        assertEquals("02 E0 09 41 50 03 04 E0", HexCodec.bytesToSpacedHex(word41))

        assertNotEquals(0x47.toByte(), word40[3])
        assertNotEquals(0x47.toByte(), word41[3])
    }
}
