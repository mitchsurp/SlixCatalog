package dev.slixcatalog.app.nfc

data class FlipperNfcFile(
    val uidMsb: ByteArray,
    val blockCount: Int,
    val blockSize: Int,
    val data: ByteArray,
    val rawContent: String = "",
) {
    val uidHexCompact: String
        get() = HexCodec.bytesToCompactHex(uidMsb)

    val uidHexSpaced: String
        get() = HexCodec.bytesToSpacedHex(uidMsb)

    val dataHexCompact: String
        get() = HexCodec.bytesToCompactHex(data)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is FlipperNfcFile) return false
        return uidMsb.contentEquals(other.uidMsb) &&
            blockCount == other.blockCount &&
            blockSize == other.blockSize &&
            data.contentEquals(other.data)
    }

    override fun hashCode(): Int {
        var result = uidMsb.contentHashCode()
        result = 31 * result + blockCount
        result = 31 * result + blockSize
        result = 31 * result + data.contentHashCode()
        return result
    }
}
