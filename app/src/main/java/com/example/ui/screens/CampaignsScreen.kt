package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.local.entity.ContactEntity
import com.example.data.local.entity.GroupWithContacts
import com.example.data.local.entity.VoiceClipEntity
import com.example.service.CampaignRuntimeState
import com.example.ui.components.MonoText
import com.example.ui.components.StatusPill
import com.example.util.AppStrings
import com.example.util.AudioRecorderHelper
import com.example.viewmodel.WhatsAppQueueState

@Composable
fun CampaignsScreen(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    groupsWithContacts: List<GroupWithContacts>,
    allContacts: List<ContactEntity>,
    selectedGroupId: Long?,
    customSelectedContactIds: Set<Long>,
    onSelectGroup: (Long?) -> Unit,
    onSetCustomSelectedContacts: (Set<Long>) -> Unit,
    voiceClips: List<VoiceClipEntity>,
    selectedClipId: Long?,
    playingClipId: Long?,
    isRecording: Boolean,
    recordingElapsedSec: Int,
    audioHelper: AudioRecorderHelper,
    campaignState: CampaignRuntimeState,
    whatsAppQueue: WhatsAppQueueState,
    strings: AppStrings,
    onStartRecording: () -> Unit,
    onStopAndSaveRecording: () -> Unit,
    onCancelRecording: () -> Unit,
    onImportAudioUri: (Uri) -> Unit,
    onSelectClip: (Long) -> Unit,
    onTogglePlayClip: (VoiceClipEntity) -> Unit,
    onDeleteClip: (VoiceClipEntity) -> Unit,
    onStartVoiceCampaign: (Int, Int, Int) -> Unit,
    onStartSmsCampaign: (String, Int) -> Unit,
    onPauseCampaign: () -> Unit,
    onResumeCampaign: () -> Unit,
    onStopCampaign: () -> Unit,
    onWhatsAppMessageChange: (String) -> Unit,
    onPickWhatsAppAttachment: (Uri) -> Unit,
    onClearWhatsAppAttachment: () -> Unit,
    onSendCurrentWhatsApp: () -> Unit,
    onSkipWhatsAppNext: () -> Unit,
    onPreviousWhatsApp: () -> Unit,
    onResetWhatsAppQueue: () -> Unit,
    onDismissWhatsAppPrompt: () -> Unit,
    onRefreshPermissions: () -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showCustomPicker by remember { mutableStateOf(false) }
    var groupMenuExpanded by remember { mutableStateOf(false) }

    val selectedGroup = groupsWithContacts.firstOrNull { it.group.id == selectedGroupId }
    val targetContacts: List<ContactEntity> = remember(selectedGroup, allContacts, customSelectedContactIds) {
        when {
            selectedGroup != null -> selectedGroup.contacts
            customSelectedContactIds.isNotEmpty() -> allContacts.filter { customSelectedContactIds.contains(it.id) }
            else -> emptyList()
        }
    }

    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Mode Switcher
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                val modes = listOf(
                    Triple(0, strings.modeVoiceCall, Icons.Filled.Call),
                    Triple(1, strings.modeBulkSms, Icons.Filled.Sms),
                    Triple(2, strings.modeWhatsApp, Icons.AutoMirrored.Filled.Chat)
                )
                modes.forEachIndexed { idx, (tabIdx, label, icon) ->
                    SegmentedButton(
                        selected = selectedTab == tabIdx,
                        onClick = { onSelectTab(tabIdx) },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = modes.size),
                        icon = {
                            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        modifier = Modifier.testTag("campaign_mode_tab_$tabIdx")
                    ) {
                        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            // Target Audience Card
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
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Group, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Campaign Target", style = MaterialTheme.typography.titleMedium)
                        }
                        StatusPill("${targetContacts.size} Recipients")
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            OutlinedButton(
                                onClick = { groupMenuExpanded = true },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("select_target_group_button")
                            ) {
                                Text(
                                    text = selectedGroup?.let { "${it.group.name} (${it.contacts.size})" }
                                        ?: if (groupsWithContacts.isEmpty()) "0 Groups Available" else "Pick Saved Group",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            DropdownMenu(
                                expanded = groupMenuExpanded,
                                onDismissRequest = { groupMenuExpanded = false }
                            ) {
                                if (groupsWithContacts.isEmpty()) {
                                    DropdownMenuItem(
                                        text = { Text("Create a Group in Groups tab first") },
                                        onClick = { groupMenuExpanded = false }
                                    )
                                } else {
                                    groupsWithContacts.forEach { g ->
                                        DropdownMenuItem(
                                            text = { Text("${g.group.name} (${g.contacts.size})") },
                                            onClick = {
                                                onSelectGroup(g.group.id)
                                                groupMenuExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = { showCustomPicker = true },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier.testTag("select_custom_contacts_button")
                        ) {
                            Icon(Icons.Filled.People, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                if (selectedGroup == null && customSelectedContactIds.isNotEmpty())
                                    "Custom (${customSelectedContactIds.size})"
                                else "Pick Contacts"
                            )
                        }
                    }
                }
            }

            when (selectedTab) {
                0 -> CampaignVoiceSection(
                    voiceClips = voiceClips,
                    selectedClipId = selectedClipId,
                    playingClipId = playingClipId,
                    isRecording = isRecording,
                    recordingElapsedSec = recordingElapsedSec,
                    audioHelper = audioHelper,
                    campaignState = campaignState,
                    targetCount = targetContacts.size,
                    strings = strings,
                    onStartRecording = onStartRecording,
                    onStopAndSaveRecording = onStopAndSaveRecording,
                    onCancelRecording = onCancelRecording,
                    onImportAudioUri = onImportAudioUri,
                    onSelectClip = onSelectClip,
                    onTogglePlayClip = onTogglePlayClip,
                    onDeleteClip = onDeleteClip,
                    onStartVoiceCampaign = onStartVoiceCampaign,
                    onPauseCampaign = onPauseCampaign,
                    onResumeCampaign = onResumeCampaign,
                    onStopCampaign = onStopCampaign,
                    onRefreshPermissions = onRefreshPermissions,
                    onNotify = onNotify
                )
                1 -> CampaignSmsSection(
                    targetContacts = targetContacts,
                    campaignState = campaignState,
                    strings = strings,
                    onStartSmsCampaign = onStartSmsCampaign,
                    onPauseCampaign = onPauseCampaign,
                    onResumeCampaign = onResumeCampaign,
                    onStopCampaign = onStopCampaign,
                    onRefreshPermissions = onRefreshPermissions,
                    onNotify = onNotify
                )
                else -> CampaignWhatsAppSection(
                    queue = whatsAppQueue,
                    strings = strings,
                    onMessageChange = onWhatsAppMessageChange,
                    onPickAttachmentUri = onPickWhatsAppAttachment,
                    onClearAttachment = onClearWhatsAppAttachment,
                    onSendCurrent = onSendCurrentWhatsApp,
                    onSkipNext = onSkipWhatsAppNext,
                    onPrevious = onPreviousWhatsApp,
                    onResetQueue = onResetWhatsAppQueue,
                    onDismissAutoAdvancePrompt = onDismissWhatsAppPrompt
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showCustomPicker) {
        val tempSelected = remember(customSelectedContactIds) {
            mutableStateListOf<Long>().apply { addAll(customSelectedContactIds) }
        }
        Dialog(onDismissRequest = { showCustomPicker = false }) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(500.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Select Contacts (${tempSelected.size})",
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { showCustomPicker = false }) {
                            Icon(Icons.Filled.Close, contentDescription = "Close")
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    if (allContacts.isEmpty()) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.weight(1f).fillMaxWidth()) {
                            Text("0 Contacts in database. Add contacts first.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        ) {
                            items(allContacts, key = { it.id }) { contact ->
                                val checked = tempSelected.contains(contact.id)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            if (checked) tempSelected.remove(contact.id)
                                            else tempSelected.add(contact.id)
                                        }
                                        .padding(vertical = 6.dp)
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { c ->
                                            if (c) tempSelected.add(contact.id)
                                            else tempSelected.remove(contact.id)
                                        }
                                    )
                                    Column {
                                        Text(contact.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                        MonoText(contact.phoneNumber)
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = {
                            onSetCustomSelectedContacts(tempSelected.toSet())
                            showCustomPicker = false
                        },
                        enabled = tempSelected.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Apply ${tempSelected.size} Contact(s)")
                    }
                }
            }
        }
    }
}
