package dev.slixcatalog.app.nfc

object HexCodec {

    fun bytesToCompactHex(bytes: ByteArray): String =
        bytes.joinToString("") { "%02X".format(it.toInt() and 0xFF) }

    fun bytesToSpacedHex(bytes: ByteArray): String =
        bytes.joinToString(" ") { "%02X".format(it.toInt() and 0xFF) }

    fun formatUidSpaced(compactUid: String): String {
        val clean = sanitizeHex(compactUid)
        return clean.chunked(2).joinToString(" ")
    }

    fun sanitizeHex(input: String): String =
        input.uppercase().replace(Regex("[^0-9A-F]"), "")

    fun hexToBytes(input: String): ByteArray {
        val clean = sanitizeHex(input)
        require(clean.length % 2 == 0) { "Hex string must have an even number of characters" }
        return ByteArray(clean.length / 2) { index ->
            clean.substring(index * 2, index * 2 + 2).toInt(16).toByte()
        }
    }

    fun parseUid8Bytes(input: String): ByteArray {
        val bytes = hexToBytes(input)
        require(bytes.size == 8) { "UID must be exactly 8 bytes (16 hex characters), got ${bytes.size}" }
        return bytes
    }

    fun reverseBytes(bytes: ByteArray): ByteArray = bytes.reversedArray()
}
