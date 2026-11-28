package com.example.ui.screens

import android.Manifest
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.entity.VoiceClipEntity
import com.example.service.CampaignMode
import com.example.service.CampaignRuntimeState
import com.example.ui.components.MonoText
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SignalRed
import com.example.util.AppStrings
import com.example.util.AudioRecorderHelper
import com.example.util.PermissionHelper
import kotlin.math.roundToInt

@Composable
fun CampaignVoiceSection(
    voiceClips: List<VoiceClipEntity>,
    selectedClipId: Long?,
    playingClipId: Long?,
    isRecording: Boolean,
    recordingElapsedSec: Int,
    audioHelper: AudioRecorderHelper,
    campaignState: CampaignRuntimeState,
    targetCount: Int,
    strings: AppStrings,
    onStartRecording: () -> Unit,
    onStopAndSaveRecording: () -> Unit,
    onCancelRecording: () -> Unit,
    onImportAudioUri: (Uri) -> Unit,
    onSelectClip: (Long) -> Unit,
    onTogglePlayClip: (VoiceClipEntity) -> Unit,
    onDeleteClip: (VoiceClipEntity) -> Unit,
    onStartVoiceCampaign: (Int, Int, Int) -> Unit,
    onPauseCampaign: () -> Unit,
    onResumeCampaign: () -> Unit,
    onStopCampaign: () -> Unit,
    onRefreshPermissions: () -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    var answerDelaySec by remember { mutableIntStateOf(3) }
    var ringTimeoutSec by remember { mutableIntStateOf(25) }
    var cooldownSec by remember { mutableIntStateOf(5) }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onRefreshPermissions()
        if (granted) onStartRecording()
        else onNotify("RECORD_AUDIO permission is required to record voice audio")
    }

    val callPermsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        onRefreshPermissions()
        val stillMissing = PermissionHelper.missingCallPermissions(context)
        if (stillMissing.isEmpty()) {
            onStartVoiceCampaign(answerDelaySec, ringTimeoutSec, cooldownSec)
        } else {
            onNotify("Grant all Call & Phone State permissions in Permissions tab")
        }
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportAudioUri(uri)
    }

    val selectedClip = voiceClips.firstOrNull { it.id == selectedClipId }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Voice Studio Card
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Voice Studio", style = MaterialTheme.typography.titleMedium)
                    }
                    StatusPill(
                        if (selectedClip != null) "Selected" else "No Audio Selected"
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (isRecording) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(SignalRed)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Recording Microphone...", style = MaterialTheme.typography.labelLarge)
                                MonoText(text = audioHelper.formatDuration(recordingElapsedSec * 1000L))
                            }
                            OutlinedButton(onClick = onCancelRecording) { Text("Cancel") }
                            Spacer(modifier = Modifier.width(6.dp))
                            Button(
                                onClick = onStopAndSaveRecording,
                                colors = ButtonDefaults.buttonColors(containerColor = SignalRed),
                                modifier = Modifier.testTag("stop_save_recording_button")
                            ) {
                                Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Save")
                            }
                        }
                    }
                } else {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        FilledTonalButton(
                            onClick = {
                                if (PermissionHelper.isGranted(context, Manifest.permission.RECORD_AUDIO)) {
                                    onStartRecording()
                                } else {
                                    micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("record_voice_button")
                        ) {
                            Icon(Icons.Filled.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Record Voice")
                        }

                        OutlinedButton(
                            onClick = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pick_audio_file_button")
                        ) {
                            Icon(Icons.Filled.AudioFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Pick Audio")
                        }
                    }
                }

                if (voiceClips.isEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "No Audio Selected — Record a voice message or pick an .mp3 / .wav / .m4a file.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Spacer(modifier = Modifier.height(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        voiceClips.forEach { clip ->
                            val isSelected = clip.id == selectedClipId
                            val isPlaying = clip.id == playingClipId
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectClip(clip.id) }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    RadioButton(
                                        selected = isSelected,
                                        onClick = { onSelectClip(clip.id) }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = clip.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${clip.sourceType} • ${audioHelper.formatDuration(clip.durationMs)}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { onTogglePlayClip(clip) }) {
                                        Icon(
                                            imageVector = if (isPlaying) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                            contentDescription = if (isPlaying) "Stop playback" else "Play clip",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    IconButton(onClick = { onDeleteClip(clip) }) {
                                        Icon(
                                            imageVector = Icons.Filled.Delete,
                                            contentDescription = "Delete clip",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Call Timing Controls Card
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Call Timing Controls", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(10.dp))

                TimingSliderRow(
                    label = "Answer Delay (after OFFHOOK)",
                    valueSec = answerDelaySec,
                    range = 1f..15f,
                    onChange = { answerDelaySec = it }
                )
                TimingSliderRow(
                    label = "Ring Timeout",
                    valueSec = ringTimeoutSec,
                    range = 10f..60f,
                    onChange = { ringTimeoutSec = it }
                )
                TimingSliderRow(
                    label = "Cooldown Between Calls",
                    valueSec = cooldownSec,
                    range = 2f..30f,
                    onChange = { cooldownSec = it }
                )
            }
        }

        // Live Call Console when running
        AnimatedVisibility(visible = campaignState.isRunning && campaignState.mode == CampaignMode.CALL) {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Live Auto-Dialer • ${campaignState.phase}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${campaignState.currentIndex} / ${campaignState.totalCount} • ${campaignState.currentContactName}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    MonoText(
                        text = campaignState.currentContactPhone,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    val progress = if (campaignState.totalCount > 0) {
                        campaignState.currentIndex.toFloat() / campaignState.totalCount.toFloat()
                    } else 0f
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Completed: ${campaignState.completedCount} • Unanswered/Failed: ${campaignState.failedCount}",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { if (campaignState.isPaused) onResumeCampaign() else onPauseCampaign() },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                if (campaignState.isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                                contentDescription = null
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (campaignState.isPaused) "Resume" else "Pause")
                        }
                        OutlinedButton(
                            onClick = onStopCampaign,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Stop, contentDescription = null, tint = SignalRed)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Stop", color = SignalRed)
                        }
                    }
                }
            }
        }

        // Launch Button
        Button(
            onClick = {
                val missing = PermissionHelper.missingCallPermissions(context)
                if (missing.isNotEmpty()) {
                    callPermsLauncher.launch(missing.toTypedArray())
                } else {
                    onStartVoiceCampaign(answerDelaySec, ringTimeoutSec, cooldownSec)
                }
            },
            enabled = !campaignState.isRunning && targetCount > 0 && selectedClip != null,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("start_voice_campaign_button")
        ) {
            Icon(Icons.Filled.Call, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("${strings.startVoiceCampaign} ($targetCount)")
        }
    }
}

@Composable
private fun TimingSliderRow(
    label: String,
    valueSec: Int,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Int) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall)
            Text(
                text = "${valueSec}s",
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
        }
        Slider(
            value = valueSec.toFloat(),
            onValueChange = { onChange(it.roundToInt()) },
            valueRange = range
        )
    }
}
