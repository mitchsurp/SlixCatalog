package dev.slixcatalog.app.data.backup

import dev.slixcatalog.app.nfc.FlipperNfcFile
import dev.slixcatalog.app.nfc.HexCodec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDateTime

class BackupManagerTest {

    @Test
    fun backupFilenameIncludesAppNameAndTimestamp() {
        val dt = LocalDateTime.of(2026, 12, 5, 22, 30, 15)
        assertEquals("SlixCatalog_backup_20261205_223015.zip", BackupManager.suggestBackupFileName(dt))
    }

    @Test
    fun backupZipRoundTripPreservesCustomFilesOverridesActivitiesAndImages() {
        val nfc = FlipperNfcFile(
            uidMsb = HexCodec.parseUid8Bytes("E0 04 03 50 1C F9 0B 4A"),
            blockCount = 8,
            blockSize = 4,
            data = ByteArray(32) { it.toByte() },
        )
        val bundle = BackupBundle(
            manifest = BackupManifest(exportedAtEpochMs = 1700000000000L),
            overrides = listOf(
                BackupMatchOverride(
                    uid = nfc.uidHexCompact,
                    matchedModel = "100001",
                    matchedLanguage = "en-us",
                    customTitle = null,
                    customImageName = null,
                    updatedAt = 1700000000000L,
                ),
            ),
            activities = listOf(
                BackupActivity(
                    uid = nfc.uidHexCompact,
                    isFavorite = true,
                    lastWrittenAt = 1700000001000L,
                    writeCount = 3,
                ),
            ),
            customItems = listOf(
                Pair(
                    BackupCustomMeta(
                        uid = nfc.uidHexCompact,
                        originalFileName = "my_custom_figure.nfc",
                        importedAt = 1700000000500L,
                        nfcZipEntry = "custom_nfc/0_${nfc.uidHexCompact}.nfc",
                    ),
                    nfc,
                ),
            ),
            customImages = mapOf("img_test.jpg" to byteArrayOf(1, 2, 3, 4)),
        )

        val out = ByteArrayOutputStream()
        BackupManager.writeBackupZip(out, bundle)

        val restored = BackupManager.readBackupZip(ByteArrayInputStream(out.toByteArray()))

        assertEquals(1, restored.overrides.size)
        assertEquals("100001", restored.overrides.first().matchedModel)
        assertEquals(1, restored.activities.size)
        assertTrue(restored.activities.first().isFavorite)
        assertEquals(3, restored.activities.first().writeCount)
        assertEquals(1, restored.customItems.size)
        assertEquals("my_custom_figure.nfc", restored.customItems.first().first.originalFileName)
        assertEquals(nfc.uidHexCompact, restored.customItems.first().second.uidHexCompact)
        assertArrayEquals(nfc.data, restored.customItems.first().second.data)
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), restored.customImages["img_test.jpg"])
    }
}
