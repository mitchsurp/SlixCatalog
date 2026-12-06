package dev.slixcatalog.app.nfc

import android.nfc.Tag
import android.nfc.TagLostException
import android.nfc.tech.NfcV
import java.io.IOException

enum class WriteHardwareMode {
    NORMAL,
    SPECIAL,
}

sealed interface WriteOutcome {
    data class Success(
        val writtenUidHex: String,
        val blocksWritten: Int,
        val logs: List<String>,
    ) : WriteOutcome

    data class Failure(
        val headline: String,
        val explanation: String,
        val logs: List<String>,
    ) : WriteOutcome
}

/**
 * Clean-room Android NfcV writer for Magic ISO15693 / SLIX-L tags.
 */
object MagicSlixWriter {

    private const val MAX_RETRIES = 3
    private const val RETRY_DELAY_MS = 20L
    private const val UID_SETTLE_DELAY_MS = 50L
    private const val BLOCK_STEP_DELAY_MS = 10L

    fun writeTag(
        tag: Tag,
        nfcFile: FlipperNfcFile,
        mode: WriteHardwareMode,
        factoryUidMsb: ByteArray? = null,
        onProgress: (String) -> Unit = {},
    ): WriteOutcome {
        val logs = mutableListOf<String>()
        fun record(line: String) {
            logs += line
            onProgress(line)
        }

        val nfcv = NfcV.get(tag)
            ?: return WriteOutcome.Failure(
                headline = "Unsupported tag type",
                explanation = "This tag does not support ISO15693 (NfcV). Make sure you are using a Magic SLIX-L or Magic SLIX2 tag.",
                logs = listOf("NfcV.get(tag) returned null; techList=${tag.techList.joinToString()}"),
            )

        // Android returns ISO15693 tag.id in LSB-first order; convert to MSB-first
        val currentUidMsb = HexCodec.reverseBytes(tag.id)
        record("Detected tag UID: ${HexCodec.bytesToSpacedHex(currentUidMsb)}")
        record("Target UID: ${nfcFile.uidHexSpaced} (${nfcFile.blockCount} blocks x ${nfcFile.blockSize}B)")

        var stage = "connecting"
        return try {
            nfcv.connect()
            when (mode) {
                WriteHardwareMode.NORMAL -> {
                    stage = "writing_blocks"
                    writeBlocksNormal(nfcv, nfcFile, ::record)
                    stage = "writing_uid"
                    writeMagicUid(nfcv, nfcFile.uidMsb, ::record)
                }

                WriteHardwareMode.SPECIAL -> {
                    require(factoryUidMsb != null && factoryUidMsb.size == 8) {
                        "Special Mode requires a saved 8-byte Factory UID in Settings."
                    }
                    val factoryUidLsb = HexCodec.reverseBytes(factoryUidMsb)
                    record("Special Mode factory UID: ${HexCodec.bytesToSpacedHex(factoryUidMsb)}")

                    if (!currentUidMsb.contentEquals(factoryUidMsb)) {
                        stage = "restoring_factory_uid"
                        record("Restoring factory UID to unlock blocks...")
                        writeMagicUid(nfcv, factoryUidMsb, ::record)
                        Thread.sleep(UID_SETTLE_DELAY_MS)
                    } else {
                        record("Tag already has factory UID; skipping restore")
                    }

                    stage = "writing_blocks"
                    writeBlocksSpecial(nfcv, factoryUidLsb, nfcFile, ::record)

                    if (!nfcFile.uidMsb.contentEquals(factoryUidMsb)) {
                        stage = "writing_uid"
                        record("Writing target UID...")
                        writeMagicUid(nfcv, nfcFile.uidMsb, ::record)
                    } else {
                        record("Target UID matches factory UID; skipping UID step")
                    }
                }
            }

            record("Write complete!")
            WriteOutcome.Success(
                writtenUidHex = nfcFile.uidHexCompact,
                blocksWritten = nfcFile.blockCount,
                logs = logs,
            )
        } catch (e: TagLostException) {
            logs += "TagLostException during $stage: ${e.message}"
            WriteOutcome.Failure(
                headline = "Tag moved away too soon",
                explanation = "Keep the Magic SLIX-L tag flat and steady against your phone's NFC antenna until the green checkmark appears.",
                logs = logs,
            )
        } catch (e: IllegalArgumentException) {
            logs += "Configuration error: ${e.message}"
            WriteOutcome.Failure(
                headline = "Configuration required",
                explanation = e.message ?: "Check your Tag Hardware Mode settings and try again.",
                logs = logs,
            )
        } catch (e: MagicUidRejectedException) {
            logs += "Magic UID command rejected: ${e.message}"
            WriteOutcome.Failure(
                headline = "Tag rejected UID change",
                explanation = "This tag refused the Magic UID command. Make sure you are using a Magic (UID-changeable) SLIX-L tag (e.g., from rfidfriend.com) — standard factory-locked SLIX-L tags cannot have their UID changed.",
                logs = logs,
            )
        } catch (e: Exception) {
            logs += "Error during $stage: ${e.javaClass.simpleName}: ${e.message}"
            val hint = when (stage) {
                "writing_uid", "restoring_factory_uid" ->
                    "The tag did not accept the Magic UID write. Confirm it is a Magic UID-changeable tag and hold it steady on the antenna."
                "writing_blocks" ->
                    if (mode == WriteHardwareMode.NORMAL) {
                        "Writing data blocks failed. Keep the tag steady—or if you are using an AliExpress / PiSwords tag that requires a factory UID, enable Special Mode in Settings."
                    } else {
                        "Writing data blocks failed in Special Mode. Verify your saved Factory UID in Settings matches this tag's original UID."
                    }
                else -> "Could not communicate with the NFC tag. Reposition the tag and try again."
            }
            WriteOutcome.Failure(
                headline = "Write failed",
                explanation = hint,
                logs = logs,
            )
        } finally {
            runCatching { nfcv.close() }
        }
    }

    private fun writeBlocksNormal(
        nfcv: NfcV,
        nfcFile: FlipperNfcFile,
        log: (String) -> Unit,
    ) {
        log("Writing ${nfcFile.blockCount} blocks (Normal mode)...")
        for (block in 0 until nfcFile.blockCount) {
            val offset = block * nfcFile.blockSize
            val blockData = nfcFile.data.copyOfRange(offset, offset + nfcFile.blockSize)
            val frame = Iso15693Frames.buildNormalWriteBlock(block, blockData)
            transceiveCheckedWithRetry(nfcv, frame, "Write block $block")
            log("Block %02d OK".format(block))
            Thread.sleep(BLOCK_STEP_DELAY_MS)
        }
    }

    private fun writeBlocksSpecial(
        nfcv: NfcV,
        factoryUidLsb: ByteArray,
        nfcFile: FlipperNfcFile,
        log: (String) -> Unit,
    ) {
        log("Writing ${nfcFile.blockCount} blocks (Special mode 0x62)...")
        for (block in 0 until nfcFile.blockCount) {
            val offset = block * nfcFile.blockSize
            val blockData = nfcFile.data.copyOfRange(offset, offset + nfcFile.blockSize)
            val frame = Iso15693Frames.buildSpecialWriteBlock(factoryUidLsb, block, blockData)
            try {
                val resp = nfcv.transceive(frame)
                if (resp.isNotEmpty() && (resp[0].toInt() and 0x01) != 0) {
                    val code = if (resp.size > 1) resp[1].toInt() and 0xFF else -1
                    throw IOException("Card returned ISO15693 error 0x${code.toString(16)} on block $block")
                }
                log("Block %02d OK".format(block))
            } catch (e: IOException) {
                // With Option flag (0x62), NXP/TAG-it cards perform a 2-phase response and
                // frequently time out on Android NfcV even when the block write succeeded.
                if (e is TagLostException) throw e
                log("Block %02d sent (option-flag timeout tolerated)".format(block))
            }
            Thread.sleep(25L)
        }
    }

    private fun writeMagicUid(
        nfcv: NfcV,
        uidMsb: ByteArray,
        log: (String) -> Unit,
    ) {
        val highFrame = Iso15693Frames.buildGen2UidHigh(uidMsb)
        val lowFrame = Iso15693Frames.buildGen2UidLow(uidMsb)

        log("Setting UID upper bytes (0x40)...")
        transceiveMagicUidCommand(nfcv, highFrame, "UID high")
        Thread.sleep(20L)

        log("Setting UID lower bytes (0x41)...")
        transceiveMagicUidCommand(nfcv, lowFrame, "UID low")
        log("UID updated OK")
    }

    private fun transceiveMagicUidCommand(
        nfcv: NfcV,
        frame: ByteArray,
        label: String,
    ) {
        var lastError: Throwable? = null
        repeat(MAX_RETRIES) { attempt ->
            try {
                val resp = nfcv.transceive(frame)
                if (resp.isNotEmpty() && (resp[0].toInt() and 0x01) != 0) {
                    val code = if (resp.size > 1) resp[1].toInt() and 0xFF else -1
                    throw MagicUidRejectedException("$label rejected with ISO15693 error 0x${code.toString(16)}")
                }
                return
            } catch (e: MagicUidRejectedException) {
                throw e
            } catch (e: TagLostException) {
                throw e
            } catch (t: Throwable) {
                lastError = t
                if (attempt + 1 < MAX_RETRIES) Thread.sleep(RETRY_DELAY_MS)
            }
        }
        throw MagicUidRejectedException("$label failed after $MAX_RETRIES attempts: ${lastError?.message}")
    }

    private fun transceiveCheckedWithRetry(
        nfcv: NfcV,
        frame: ByteArray,
        opName: String,
    ): ByteArray {
        var lastError: Throwable? = null
        repeat(MAX_RETRIES) { attempt ->
            try {
                val resp = nfcv.transceive(frame)
                if (resp.isEmpty()) throw IOException("Empty response for $opName")
                val flags = resp[0].toInt() and 0xFF
                if ((flags and 0x01) != 0) {
                    val errCode = if (resp.size > 1) resp[1].toInt() and 0xFF else -1
                    throw IOException("$opName error: flags=0x${flags.toString(16)} code=0x${errCode.toString(16)}")
                }
                return resp
            } catch (e: TagLostException) {
                throw e
            } catch (t: Throwable) {
                lastError = t
                if (attempt + 1 < MAX_RETRIES) Thread.sleep(RETRY_DELAY_MS)
            }
        }
        throw IOException("$opName failed after $MAX_RETRIES retries: ${lastError?.message}", lastError)
    }

    private class MagicUidRejectedException(message: String) : IOException(message)
}
