package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AssistChip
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.entity.ContactEntity
import com.example.service.CampaignMode
import com.example.service.CampaignRuntimeState
import com.example.ui.components.MonoText
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SignalGreen
import com.example.ui.theme.SignalGreenContainer
import com.example.ui.theme.SignalRed
import com.example.ui.theme.WhatsAppEmerald
import com.example.util.AppStrings
import com.example.util.PermissionHelper
import com.example.util.WhatsAppLauncher
import com.example.viewmodel.WhatsAppQueueState
import kotlin.math.roundToInt

@Composable
fun CampaignSmsSection(
    targetContacts: List<ContactEntity>,
    campaignState: CampaignRuntimeState,
    strings: AppStrings,
    onStartSmsCampaign: (String, Int) -> Unit,
    onPauseCampaign: () -> Unit,
    onResumeCampaign: () -> Unit,
    onStopCampaign: () -> Unit,
    onRefreshPermissions: () -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    var smsText by remember { mutableStateOf("") }
    var smsDelaySec by remember { mutableIntStateOf(3) }

    val smsPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        onRefreshPermissions()
        val missing = PermissionHelper.missingSmsPermissions(context)
        if (missing.isEmpty()) {
            onStartSmsCampaign(smsText, smsDelaySec)
        } else {
            onNotify("Grant SEND_SMS permission to dispatch bulk SMS")
        }
    }

    val segments = remember(smsText) {
        if (smsText.isEmpty()) 0 else ((smsText.length - 1) / 160) + 1
    }
    val sampleContact = targetContacts.firstOrNull()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("SMS Message Composer", style = MaterialTheme.typography.titleMedium)
                    AssistChip(
                        onClick = { smsText += "{name}" },
                        label = { Text("+ {name}") },
                        leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = smsText,
                    onValueChange = { smsText = it },
                    placeholder = { Text("Hello {name}, your appointment is confirmed for tomorrow.") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sms_message_input")
                )

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "${smsText.length} chars • $segments SMS part(s)",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (sampleContact != null && smsText.isNotBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "Preview for ${sampleContact.name}:",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = smsText.replace("{name}", sampleContact.name, ignoreCase = true),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Delay Between SMS", style = MaterialTheme.typography.bodySmall)
                    Text(
                        text = "${smsDelaySec}s",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
                Slider(
                    value = smsDelaySec.toFloat(),
                    onValueChange = { smsDelaySec = it.roundToInt() },
                    valueRange = 2f..15f
                )
            }
        }

        AnimatedVisibility(visible = campaignState.isRunning && campaignState.mode == CampaignMode.SMS) {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Dispatching Bulk SMS • ${campaignState.phase}",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "${campaignState.currentIndex} / ${campaignState.totalCount} • ${campaignState.currentContactName}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    val progress = if (campaignState.totalCount > 0) {
                        campaignState.currentIndex.toFloat() / campaignState.totalCount.toFloat()
                    } else 0f
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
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

        Button(
            onClick = {
                val missing = PermissionHelper.missingSmsPermissions(context)
                if (missing.isNotEmpty()) {
                    smsPermLauncher.launch(missing.toTypedArray())
                } else {
                    onStartSmsCampaign(smsText, smsDelaySec)
                }
            },
            enabled = !campaignState.isRunning && targetContacts.isNotEmpty() && smsText.isNotBlank(),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("start_sms_campaign_button")
        ) {
            Icon(Icons.Filled.Sms, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("${strings.startSmsCampaign} (${targetContacts.size})")
        }
    }
}

@Composable
fun CampaignWhatsAppSection(
    queue: WhatsAppQueueState,
    strings: AppStrings,
    onMessageChange: (String) -> Unit,
    onPickAttachmentUri: (Uri) -> Unit,
    onClearAttachment: () -> Unit,
    onSendCurrent: () -> Unit,
    onSkipNext: () -> Unit,
    onPrevious: () -> Unit,
    onResetQueue: () -> Unit,
    onDismissAutoAdvancePrompt: () -> Unit
) {
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onPickAttachmentUri(uri)
    }

    val currentContact = queue.currentContact

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Auto-advance banner when returning from WhatsApp (ON_RESUME)
        AnimatedVisibility(visible = queue.showAutoAdvancePrompt && currentContact != null) {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = SignalGreenContainer),
                border = BorderStroke(1.dp, SignalGreen),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = SignalGreen)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Advanced to Next Contact (${queue.currentIndex + 1}/${queue.contacts.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color(0xFF065F46),
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onDismissAutoAdvancePrompt) {
                            Icon(Icons.Filled.Close, contentDescription = "Dismiss")
                        }
                    }
                    if (currentContact != null) {
                        Text(
                            text = "Ready to send to ${currentContact.name} (${currentContact.phoneNumber})",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF065F46)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onSendCurrent,
                                colors = ButtonDefaults.buttonColors(containerColor = WhatsAppEmerald),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Send Next via WhatsApp")
                            }
                            OutlinedButton(onClick = onSkipNext) { Text("Skip") }
                        }
                    }
                }
            }
        }

        // Composer + Attachment Card
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("WhatsApp Message & File", style = MaterialTheme.typography.titleMedium)
                    AssistChip(
                        onClick = { onMessageChange(queue.messageTemplate + "{name}") },
                        label = { Text("+ {name}") },
                        leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = queue.messageTemplate,
                    onValueChange = onMessageChange,
                    placeholder = { Text("Hello {name}, sharing our brochure and details.") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("whatsapp_message_input")
                )

                Spacer(modifier = Modifier.height(12.dp))

                val attachment = queue.attachment
                if (attachment == null) {
                    OutlinedButton(
                        onClick = { filePickerLauncher.launch(arrayOf("*/*")) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pick_whatsapp_attachment_button")
                    ) {
                        Icon(Icons.Filled.AttachFile, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Attach File (PDF, Image, Audio, Video)")
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Filled.AttachFile, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = attachment.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${WhatsAppLauncher.formatFileSize(attachment.sizeBytes)} • ${attachment.mimeType}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = onClearAttachment) {
                                Icon(Icons.Filled.Close, contentDescription = "Remove attachment")
                            }
                        }
                    }
                }
            }
        }

        // Sequential Queue Card
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Sequential WhatsApp Queue", style = MaterialTheme.typography.titleMedium)
                    StatusPill(
                        when {
                            queue.contacts.isEmpty() -> "0 Contacts"
                            queue.isFinished -> "Queue Complete"
                            else -> "${queue.currentIndex + 1} / ${queue.contacts.size}"
                        }
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (queue.contacts.isEmpty()) {
                    Text(
                        text = "Select a Group or specific Contacts above to start the WhatsApp queue.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else if (queue.isFinished || currentContact == null) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
                    ) {
                        Icon(
                            Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = SignalGreen,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Queue finished! Launched ${queue.sentCount} of ${queue.contacts.size} contact(s).",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        FilledTonalButton(onClick = onResetQueue) {
                            Icon(Icons.Filled.Refresh, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Restart Queue")
                        }
                    }
                } else {
                    val progress = (queue.currentIndex + 1).toFloat() / queue.contacts.size.toFloat()
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("Current Recipient", style = MaterialTheme.typography.labelSmall)
                            Text(
                                text = currentContact.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            MonoText(text = currentContact.phoneNumber)
                            Spacer(modifier = Modifier.height(6.dp))
                            val personalized = queue.messageTemplate.replace("{name}", currentContact.name, ignoreCase = true)
                            if (personalized.isNotBlank()) {
                                Text(
                                    text = personalized,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Button(
                        onClick = onSendCurrent,
                        colors = ButtonDefaults.buttonColors(containerColor = WhatsAppEmerald),
                        enabled = queue.messageTemplate.isNotBlank() || queue.attachment != null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("send_whatsapp_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("${strings.sendViaWhatsApp} (${currentContact.name})")
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TextButton(
                            onClick = onPrevious,
                            enabled = queue.currentIndex > 0
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Previous")
                        }
                        TextButton(onClick = onResetQueue) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Reset")
                        }
                        TextButton(onClick = onSkipNext) {
                            Text("Skip")
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}
