package dev.slixcatalog.app.ui.components

import android.nfc.Tag
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.slixcatalog.app.data.repository.FigurineItem
import dev.slixcatalog.app.nfc.HexCodec
import dev.slixcatalog.app.nfc.MagicSlixWriter
import dev.slixcatalog.app.nfc.NfcSessionManager
import dev.slixcatalog.app.nfc.WriteHardwareMode
import dev.slixcatalog.app.nfc.WriteOutcome
import dev.slixcatalog.app.ui.theme.SuccessContainerDark
import dev.slixcatalog.app.ui.theme.SuccessContainerLight
import dev.slixcatalog.app.ui.theme.SuccessGreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

private sealed interface WriteSheetState {
    data object Waiting : WriteSheetState
    data class Writing(val statusLine: String) : WriteSheetState
    data class Succeeded(val outcome: WriteOutcome.Success) : WriteSheetState
    data class Failed(val outcome: WriteOutcome.Failure) : WriteSheetState
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NfcWriteSheet(
    item: FigurineItem,
    hardwareMode: WriteHardwareMode,
    factoryUidHex: String,
    nfcSessionManager: NfcSessionManager,
    onWriteSucceeded: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    var uiState by remember { mutableStateOf<WriteSheetState>(WriteSheetState.Waiting) }
    var showLogs by remember { mutableStateOf(false) }
    val liveLogs = remember { mutableStateListOf<String>() }
    val busyGuard = remember { AtomicBoolean(false) }

    val handleTag: (Tag) -> Unit = remember(item, hardwareMode, factoryUidHex) {
        { tag ->
            if (uiState is WriteSheetState.Waiting && busyGuard.compareAndSet(false, true)) {
                scope.launch {
                    liveLogs.clear()
                    uiState = WriteSheetState.Writing("Connecting to tag...")
                    val factoryUidBytes = if (hardwareMode == WriteHardwareMode.SPECIAL) {
                        runCatching { HexCodec.parseUid8Bytes(factoryUidHex) }.getOrNull()
                    } else {
                        null
                    }
                    val outcome = withContext(Dispatchers.IO) {
                        MagicSlixWriter.writeTag(
                            tag = tag,
                            nfcFile = item.toFlipperNfcFile(),
                            mode = hardwareMode,
                            factoryUidMsb = factoryUidBytes,
                            onProgress = { msg ->
                                scope.launch(Dispatchers.Main) {
                                    liveLogs += msg
                                    uiState = WriteSheetState.Writing(msg)
                                }
                            },
                        )
                    }
                    when (outcome) {
                        is WriteOutcome.Success -> {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            uiState = WriteSheetState.Succeeded(outcome)
                            onWriteSucceeded(item.uid)
                        }
                        is WriteOutcome.Failure -> {
                            uiState = WriteSheetState.Failed(outcome)
                        }
                    }
                    busyGuard.set(false)
                }
            }
        }
    }

    NfcReaderEffect(
        nfcSessionManager = nfcSessionManager,
        onTagDiscovered = handleTag,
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
                .padding(bottom = 28.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Mini figurine preview
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FigurineArtwork(
                    imageUrl = item.imageUrl,
                    localImageFile = item.localImageFile,
                    contentDescription = item.displayTitle,
                    modifier = Modifier.size(64.dp),
                    cornerRadius = 14.dp,
                    innerPadding = 4.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.displayTitle,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = item.seriesLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            val modeLabel = when (hardwareMode) {
                WriteHardwareMode.NORMAL -> "Normal Mode · rfidfriend Magic SLIX-L"
                WriteHardwareMode.SPECIAL -> "Special Mode · Factory UID"
            }
            AssistChip(
                onClick = {},
                enabled = false,
                label = { Text(modeLabel) },
            )

            if (!nfcSessionManager.isNfcSupported || !nfcSessionManager.isNfcEnabled) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = if (!nfcSessionManager.isNfcSupported) {
                            "This device does not appear to have NFC hardware."
                        } else {
                            "NFC is currently turned off. Please enable NFC in your Android system settings."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            } else {
                when (val state = uiState) {
                    is WriteSheetState.Waiting -> {
                        PulsingNfcBadge()
                        Text(
                            text = "Hold your Magic SLIX-L tag flat against the back of your phone",
                            style = MaterialTheme.typography.titleSmall,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = "Keep it steady until the write completes.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }

                    is WriteSheetState.Writing -> {
                        CircularProgressIndicator(modifier = Modifier.size(56.dp))
                        Text(
                            text = "Writing tag — do not move!",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = state.statusLine,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    is WriteSheetState.Succeeded -> {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (isDark) SuccessContainerDark else SuccessContainerLight,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Success",
                                    tint = SuccessGreen,
                                    modifier = Modifier.size(48.dp),
                                )
                                Text(
                                    text = "Tag Written!",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "Wrote ${state.outcome.blocksWritten} blocks & UID ${HexCodec.formatUidSpaced(state.outcome.writtenUidHex)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    textAlign = TextAlign.Center,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    is WriteSheetState.Failed -> {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = "Error",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(40.dp),
                                )
                                Text(
                                    text = state.outcome.headline,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                                Text(
                                    text = state.outcome.explanation,
                                    style = MaterialTheme.typography.bodyMedium,
                                    textAlign = TextAlign.Center,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                        }
                    }
                }
            }

            // Expandable raw NFC log for debugging
            val allLogs = when (val s = uiState) {
                is WriteSheetState.Succeeded -> s.outcome.logs
                is WriteSheetState.Failed -> s.outcome.logs
                else -> liveLogs
            }
            if (allLogs.isNotEmpty()) {
                TextButton(onClick = { showLogs = !showLogs }) {
                    Text(if (showLogs) "Hide NFC Log" else "Show NFC Log")
                    Icon(
                        imageVector = if (showLogs) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                    )
                }
                AnimatedVisibility(visible = showLogs) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = allLogs.joinToString("\n"),
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (uiState is WriteSheetState.Failed || uiState is WriteSheetState.Succeeded) {
                    OutlinedButton(
                        onClick = {
                            liveLogs.clear()
                            uiState = WriteSheetState.Waiting
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(if (uiState is WriteSheetState.Failed) "Try Again" else "Write Another")
                    }
                }
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(if (uiState is WriteSheetState.Waiting) "Cancel" else "Done")
                }
            }
        }
    }
}

@Composable
fun PulsingNfcBadge() {
    val transition = rememberInfiniteTransition(label = "nfcPulse")
    val scale by transition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulseScale",
    )

    Box(
        modifier = Modifier.size(96.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(84.dp)
                .scale(scale)
                .background(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = CircleShape,
                ),
        )
        Box(
            modifier = Modifier
                .size(58.dp)
                .background(
                    color = MaterialTheme.colorScheme.primary,
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Nfc,
                contentDescription = "NFC Ready",
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(30.dp),
            )
        }
    }
}
