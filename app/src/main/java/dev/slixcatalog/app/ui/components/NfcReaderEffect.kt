package dev.slixcatalog.app.ui.components

import android.nfc.Tag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.slixcatalog.app.nfc.NfcSessionManager

/**
 * Lifecycle-aware NFC reader mode effect: enables ISO15693 reader mode while the
 * composable is active AND the host Activity is resumed, automatically disabling
 * on pause or sheet dismissal.
 */
@Composable
fun NfcReaderEffect(
    nfcSessionManager: NfcSessionManager,
    onTagDiscovered: (Tag) -> Unit,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentCallback by rememberUpdatedState(onTagDiscovered)

    DisposableEffect(nfcSessionManager, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    nfcSessionManager.enableReaderMode { tag -> currentCallback(tag) }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    nfcSessionManager.disableReaderMode()
                }
                else -> Unit
            }
        }

        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            nfcSessionManager.enableReaderMode { tag -> currentCallback(tag) }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            nfcSessionManager.disableReaderMode()
        }
    }
}
