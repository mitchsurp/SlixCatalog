package dev.slixcatalog.app.nfc

/**
 * Pure ISO15693-3 & Gen2 magic UID frame builders.
 *
 * Protocol notes:
 * - ISO15693 transmits 8-byte UIDs LSB-first on the air interface (wire order).
 *   For MSB UID `E0 04 03 50 1C F9 0B 4A`, wire order is `4A 0B F9 1C 50 03 04 E0`.
 * - Normal mode selects the card (`0x22 0x25 <uidLsb>`), then uses non-addressed
 *   WRITE_SINGLE_BLOCK (flags 0x02, cmd 0x21).
 * - Special mode (AliExpress / PiSwords TAG-it magic tags) uses addressed + Option flag
 *   WRITE_SINGLE_BLOCK (flags 0x62, cmd 0x21) with the factory UID in LSB-first wire order.
 * - Gen2 magic UID updates use vendor command 0xE0, manufacturer 0x09:
 *     - subcommand 0x40 writes wire bytes 0..3 (`uidMsb[7..4]`)
 *     - subcommand 0x41 writes wire bytes 4..7 (`uidMsb[3..0]`)
 * - SAFETY: Subcommand 0x47 (layout rewrite) is intentionally NEVER generated or transmitted,
 *   because it permanently bricks magic SLIX-L tags.
 */
object Iso15693Frames {

    const val FLAG_HIGH_DATA_RATE: Byte = 0x02
    const val FLAG_ADDRESSED: Byte = 0x22
    const val FLAG_ADDRESSED_OPTION: Byte = 0x62
    const val CMD_WRITE_SINGLE_BLOCK: Byte = 0x21
    const val CMD_SELECT: Byte = 0x25
    const val CMD_GEN2_MAGIC: Byte = 0xE0.toByte()
    const val MAGIC_VENDOR_CODE: Byte = 0x09
    const val MAGIC_SUBCMD_UID_WORD0: Byte = 0x40
    const val MAGIC_SUBCMD_UID_WORD1: Byte = 0x41

    fun buildSelectCard(uidMsb: ByteArray): ByteArray {
        require(uidMsb.size == 8) { "UID must be 8 bytes" }
        return ByteArray(10).apply {
            this[0] = FLAG_ADDRESSED
            this[1] = CMD_SELECT
            for (i in 0 until 8) {
                this[2 + i] = uidMsb[7 - i]
            }
        }
    }

    fun buildNormalWriteBlock(blockIndex: Int, blockData: ByteArray): ByteArray {
        require(blockIndex in 0..255) { "Block index out of range: $blockIndex" }
        require(blockData.isNotEmpty()) { "Block data must not be empty" }
        return ByteArray(3 + blockData.size).apply {
            this[0] = FLAG_HIGH_DATA_RATE
            this[1] = CMD_WRITE_SINGLE_BLOCK
            this[2] = (blockIndex and 0xFF).toByte()
            System.arraycopy(blockData, 0, this, 3, blockData.size)
        }
    }

    fun buildSpecialWriteBlock(
        factoryUidLsb: ByteArray,
        blockIndex: Int,
        blockData: ByteArray,
    ): ByteArray {
        require(factoryUidLsb.size == 8) { "Factory UID must be 8 bytes" }
        require(blockIndex in 0..255) { "Block index out of range: $blockIndex" }
        require(blockData.isNotEmpty()) { "Block data must not be empty" }
        return ByteArray(11 + blockData.size).apply {
            this[0] = FLAG_ADDRESSED_OPTION
            this[1] = CMD_WRITE_SINGLE_BLOCK
            System.arraycopy(factoryUidLsb, 0, this, 2, 8)
            this[10] = (blockIndex and 0xFF).toByte()
            System.arraycopy(blockData, 0, this, 11, blockData.size)
        }
    }

    /**
     * Gen2 subcommand 0x40: writes wire bytes 0..3 (LSB-first: uidMsb[7], [6], [5], [4]).
     */
    fun buildGen2UidWord40(uidMsb: ByteArray): ByteArray {
        require(uidMsb.size == 8) { "UID must be 8 bytes" }
        return byteArrayOf(
            FLAG_HIGH_DATA_RATE,
            CMD_GEN2_MAGIC,
            MAGIC_VENDOR_CODE,
            MAGIC_SUBCMD_UID_WORD0,
            uidMsb[7],
            uidMsb[6],
            uidMsb[5],
            uidMsb[4],
        )
    }

    /**
     * Gen2 subcommand 0x41: writes wire bytes 4..7 (LSB-first: uidMsb[3], [2], [1], [0]).
     */
    fun buildGen2UidWord41(uidMsb: ByteArray): ByteArray {
        require(uidMsb.size == 8) { "UID must be 8 bytes" }
        return byteArrayOf(
            FLAG_HIGH_DATA_RATE,
            CMD_GEN2_MAGIC,
            MAGIC_VENDOR_CODE,
            MAGIC_SUBCMD_UID_WORD1,
            uidMsb[3],
            uidMsb[2],
            uidMsb[1],
            uidMsb[0],
        )
    }
}
