package dev.slixcatalog.app.ui.components

import android.nfc.Tag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.slixcatalog.app.data.repository.FigurineItem
import dev.slixcatalog.app.nfc.HexCodec
import dev.slixcatalog.app.nfc.NfcSessionManager
import kotlinx.coroutines.launch

private sealed interface IdentifyState {
    data object Scanning : IdentifyState
    data class Matched(val uidSpaced: String, val item: FigurineItem) : IdentifyState
    data class NotFound(val uidSpaced: String) : IdentifyState
}

/**
 * Strictly read-only tag identification modal.
 * Only inspects the tag's 8-byte UID and checks it against the local Catalog & Custom libraries.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NfcIdentifySheet(
    nfcSessionManager: NfcSessionManager,
    onLookupUid: suspend (String) -> FigurineItem?,
    onOpenFigurine: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val clipboard = LocalClipboardManager.current

    var state by remember { mutableStateOf<IdentifyState>(IdentifyState.Scanning) }

    val onTag: (Tag) -> Unit = remember(onLookupUid) {
        { tag ->
            val uidMsb = HexCodec.reverseBytes(tag.id)
            val compact = HexCodec.bytesToCompactHex(uidMsb)
            val spaced = HexCodec.bytesToSpacedHex(uidMsb)
            scope.launch {
                val found = onLookupUid(compact)
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                state = if (found != null) {
                    IdentifyState.Matched(spaced, found)
                } else {
                    IdentifyState.NotFound(spaced)
                }
            }
        }
    }

    NfcReaderEffect(
        nfcSessionManager = nfcSessionManager,
        onTagDiscovered = onTag,
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "Identify Tag (Read-Only)",
                style = MaterialTheme.typography.titleLarge,
            )

            if (!nfcSessionManager.isNfcSupported || !nfcSessionManager.isNfcEnabled) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = if (!nfcSessionManager.isNfcSupported) {
                            "NFC hardware was not found on this device."
                        } else {
                            "Please turn on NFC in Android settings to identify tags."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            } else {
                when (val s = state) {
                    is IdentifyState.Scanning -> {
                        PulsingNfcBadge()
                        Text(
                            text = "Tap a tag to the back of your phone",
                            style = MaterialTheme.typography.titleSmall,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = "Only the tag's UID is read to look up which figurine is currently on it.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }

                    is IdentifyState.Matched -> {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                FigurineArtwork(
                                    imageUrl = s.item.imageUrl,
                                    localImageFile = s.item.localImageFile,
                                    contentDescription = s.item.displayTitle,
                                    modifier = Modifier.size(84.dp),
                                    cornerRadius = 16.dp,
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = s.item.displayTitle,
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                    Text(
                                        text = "${s.item.seriesLabel} · ${s.item.language}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = s.uidSpaced,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            OutlinedButton(
                                onClick = { state = IdentifyState.Scanning },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Scan Another")
                            }
                            Button(
                                onClick = {
                                    onDismiss()
                                    onOpenFigurine(s.item.uid)
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Open Details")
                            }
                        }
                    }

                    is IdentifyState.NotFound -> {
                        Icon(
                            imageVector = Icons.Rounded.HelpOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(44.dp),
                        )
                        Text(
                            text = "Not in Your Library",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = s.uidSpaced,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = FontFamily.Monospace,
                                    ),
                                )
                                IconButton(
                                    onClick = { clipboard.setText(AnnotatedString(s.uidSpaced)) },
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = "Copy UID",
                                    )
                                }
                            }
                        }
                        Text(
                            text = "This UID didn't match any synced repo entry or imported custom .nfc file.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            OutlinedButton(
                                onClick = { state = IdentifyState.Scanning },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Scan Another")
                            }
                            Button(
                                onClick = onDismiss,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Close")
                            }
                        }
                    }
                }
            }

            if (state is IdentifyState.Scanning) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Close")
                }
            }
        }
    }
}
