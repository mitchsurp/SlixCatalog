package dev.slixcatalog.app.nfc

/**
 * Pure ISO15693-3 & Gen2 magic UID frame builders.
 *
 * Protocol notes:
 * - Normal mode uses non-addressed WRITE_SINGLE_BLOCK (flags 0x02, cmd 0x21).
 * - Special mode (AliExpress / PiSwords TAG-it magic tags) uses addressed + Option flag
 *   WRITE_SINGLE_BLOCK (flags 0x62, cmd 0x21) with the factory UID in LSB-first order.
 * - Gen2 magic UID updates use vendor command 0xE0, manufacturer 0x09, subcommands 0x40 (bytes 0..3)
 *   and 0x41 (bytes 4..7).
 * - SAFETY: Subcommand 0x47 (layout rewrite) is intentionally NEVER generated or transmitted,
 *   because it permanently bricks magic SLIX-L tags.
 */
object Iso15693Frames {

    const val FLAG_HIGH_DATA_RATE: Byte = 0x02
    const val FLAG_ADDRESSED_OPTION: Byte = 0x62
    const val CMD_WRITE_SINGLE_BLOCK: Byte = 0x21
    const val CMD_GEN2_MAGIC: Byte = 0xE0.toByte()
    const val MAGIC_VENDOR_CODE: Byte = 0x09
    const val MAGIC_SUBCMD_UID_HIGH: Byte = 0x40
    const val MAGIC_SUBCMD_UID_LOW: Byte = 0x41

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

    fun buildGen2UidHigh(uidMsb: ByteArray): ByteArray {
        require(uidMsb.size == 8) { "UID must be 8 bytes" }
        return byteArrayOf(
            FLAG_HIGH_DATA_RATE,
            CMD_GEN2_MAGIC,
            MAGIC_VENDOR_CODE,
            MAGIC_SUBCMD_UID_HIGH,
            uidMsb[0],
            uidMsb[1],
            uidMsb[2],
            uidMsb[3],
        )
    }

    fun buildGen2UidLow(uidMsb: ByteArray): ByteArray {
        require(uidMsb.size == 8) { "UID must be 8 bytes" }
        return byteArrayOf(
            FLAG_HIGH_DATA_RATE,
            CMD_GEN2_MAGIC,
            MAGIC_VENDOR_CODE,
            MAGIC_SUBCMD_UID_LOW,
            uidMsb[4],
            uidMsb[5],
            uidMsb[6],
            uidMsb[7],
        )
    }
}
