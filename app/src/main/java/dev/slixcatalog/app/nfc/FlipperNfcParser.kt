package dev.slixcatalog.app.nfc

/**
 * Parser and serializer for standard Flipper Zero ISO15693 / SLIX `.nfc` files.
 */
object FlipperNfcParser {

    fun parse(content: String): FlipperNfcFile {
        val lines = content
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .toList()

        val fields = mutableMapOf<String, String>()
        for (line in lines) {
            val sep = line.indexOf(':')
            if (sep > 0) {
                val key = line.substring(0, sep).trim()
                val value = line.substring(sep + 1).trim()
                fields[key] = value
            }
        }

        val uidRaw = fields["UID"] ?: throw IllegalArgumentException("Missing UID field in .nfc file")
        val uidMsb = HexCodec.parseUid8Bytes(uidRaw)

        val blockCountRaw = fields["Block Count"]
            ?: throw IllegalArgumentException("Missing Block Count field in .nfc file")
        val blockCount = blockCountRaw.toIntOrNull()
            ?: throw IllegalArgumentException("Invalid Block Count: $blockCountRaw")
        require(blockCount in 1..256) { "Block Count out of range (1..256): $blockCount" }

        val blockSizeRaw = fields["Block Size"] ?: "04"
        // Flipper stores Block Size in hex (e.g., "04" for 4 bytes)
        val blockSize = blockSizeRaw.toIntOrNull(16)?.takeIf { it in 1..32 } ?: 4

        val dataRaw = fields["Data Content"]
            ?: throw IllegalArgumentException("Missing Data Content field in .nfc file")
        val parsedData = HexCodec.hexToBytes(dataRaw)
        val expectedLength = blockCount * blockSize
        val normalizedData = when {
            parsedData.size == expectedLength -> parsedData
            parsedData.size > expectedLength -> parsedData.copyOfRange(0, expectedLength)
            else -> parsedData + ByteArray(expectedLength - parsedData.size)
        }

        return FlipperNfcFile(
            uidMsb = uidMsb,
            blockCount = blockCount,
            blockSize = blockSize,
            data = normalizedData,
            rawContent = content,
        )
    }

    fun serialize(file: FlipperNfcFile): String {
        if (file.rawContent.isNotBlank()) return file.rawContent
        val securityStatus = List(file.blockCount) { "00" }.joinToString(" ")
        return buildString {
            appendLine("Filetype: Flipper NFC device")
            appendLine("Version: 4")
            appendLine("Device type: SLIX")
            appendLine("UID: ${file.uidHexSpaced}")
            appendLine("DSFID: 00")
            appendLine("AFI: 00")
            appendLine("IC Reference: 03")
            appendLine("Lock DSFID: false")
            appendLine("Lock AFI: false")
            appendLine("Block Count: ${file.blockCount}")
            appendLine("Block Size: %02X".format(file.blockSize))
            appendLine("Data Content: ${HexCodec.bytesToSpacedHex(file.data)}")
            appendLine("Security Status: $securityStatus")
            appendLine("Capabilities: Default")
            appendLine("Privacy Mode: false")
            appendLine("Lock EAS: false")
        }
    }
}
