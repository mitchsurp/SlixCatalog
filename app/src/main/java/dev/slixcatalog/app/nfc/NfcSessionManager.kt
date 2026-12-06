package dev.slixcatalog.app.nfc

import android.app.Activity
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Bundle

/**
 * Lifecycle-scoped wrapper around NfcAdapter.enableReaderMode.
 * Reader mode is only activated when the user explicitly opens an NFC sheet
 * (Write, Identify, or Capture Factory UID), preventing accidental writes while browsing.
 */
class NfcSessionManager(private val activity: Activity) {

    private val adapter: NfcAdapter? = NfcAdapter.getDefaultAdapter(activity)

    val isNfcSupported: Boolean
        get() = adapter != null

    val isNfcEnabled: Boolean
        get() = adapter?.isEnabled == true

    fun enableReaderMode(onTagDiscovered: (Tag) -> Unit) {
        val nfcAdapter = adapter ?: return
        if (!nfcAdapter.isEnabled) return
        val flags = NfcAdapter.FLAG_READER_NFC_V or NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK
        val extras = Bundle().apply {
            putInt(NfcAdapter.EXTRA_READER_PRESENCE_CHECK_DELAY, 250)
        }
        nfcAdapter.enableReaderMode(
            activity,
            { tag -> onTagDiscovered(tag) },
            flags,
            extras,
        )
    }

    fun disableReaderMode() {
        runCatching { adapter?.disableReaderMode(activity) }
    }
}
