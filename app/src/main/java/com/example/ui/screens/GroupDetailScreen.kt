package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.local.entity.ContactEntity
import com.example.data.local.entity.GroupWithContacts
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MonoText

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GroupDetailScreen(
    groupWithContacts: GroupWithContacts?,
    allContacts: List<ContactEntity>,
    onAddContactsToGroup: (Long, List<Long>) -> Unit,
    onRemoveContactFromGroup: (Long, Long) -> Unit,
    onLaunchCampaign: (Long, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var showAddMembersDialog by remember { mutableStateOf(false) }

    if (groupWithContacts == null) {
        Box(contentAlignment = Alignment.Center, modifier = modifier.fillMaxSize()) {
            Text("Group not found")
        }
        return
    }

    val group = groupWithContacts.group
    val members = groupWithContacts.contacts
    val memberIds = remember(members) { members.map { it.id }.toSet() }
    val nonMembers = remember(allContacts, memberIds) { allContacts.filter { !memberIds.contains(it.id) } }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddMembersDialog = true },
                modifier = Modifier.testTag("add_group_members_fab")
            ) {
                Icon(Icons.Filled.PersonAdd, contentDescription = "Add contacts to group")
            }
        },
        modifier = modifier
    ) { innerPadding ->
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
            ) {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(text = group.name, style = MaterialTheme.typography.headlineSmall)
                        if (group.description.isNotBlank()) {
                            Text(
                                text = group.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "${members.size} Member(s)",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { onLaunchCampaign(group.id, 0) },
                                enabled = members.isNotEmpty()
                            ) {
                                Icon(Icons.Filled.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Auto Call")
                            }
                            FilledTonalButton(
                                onClick = { onLaunchCampaign(group.id, 1) },
                                enabled = members.isNotEmpty()
                            ) {
                                Icon(Icons.Filled.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Bulk SMS")
                            }
                            FilledTonalButton(
                                onClick = { onLaunchCampaign(group.id, 2) },
                                enabled = members.isNotEmpty()
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("WhatsApp")
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (members.isEmpty()) {
                    EmptyStateCard(
                        icon = Icons.Filled.PersonAdd,
                        title = "0 Members in Group",
                        description = "Add existing contacts to this group to launch campaigns anytime."
                    ) {
                        Button(onClick = { showAddMembersDialog = true }) {
                            Text("Add Contacts")
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 88.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(members, key = { it.id }) { contact ->
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(text = contact.name, style = MaterialTheme.typography.titleMedium)
                                        MonoText(text = contact.phoneNumber)
                                    }
                                    IconButton(
                                        onClick = { onRemoveContactFromGroup(group.id, contact.id) }
                                    ) {
                                        Icon(
                                            Icons.Filled.RemoveCircleOutline,
                                            contentDescription = "Remove ${contact.name} from group",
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
    }

    if (showAddMembersDialog) {
        val selectedToAdd = remember { mutableStateListOf<Long>() }
        Dialog(onDismissRequest = { showAddMembersDialog = false }) {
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
                            text = "Add Contacts to ${group.name}",
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { showAddMembersDialog = false }) {
                            Icon(Icons.Filled.Close, contentDescription = "Close")
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    if (nonMembers.isEmpty()) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.weight(1f).fillMaxWidth()) {
                            Text(
                                text = if (allContacts.isEmpty()) "No contacts in database yet" else "All contacts are already in this group",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        ) {
                            items(nonMembers, key = { it.id }) { contact ->
                                val checked = selectedToAdd.contains(contact.id)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            if (checked) selectedToAdd.remove(contact.id)
                                            else selectedToAdd.add(contact.id)
                                        }
                                        .padding(vertical = 6.dp, horizontal = 4.dp)
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { c ->
                                            if (c) selectedToAdd.add(contact.id)
                                            else selectedToAdd.remove(contact.id)
                                        }
                                    )
                                    Column {
                                        Text(contact.name, style = MaterialTheme.typography.bodyMedium)
                                        MonoText(contact.phoneNumber)
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = {
                            onAddContactsToGroup(group.id, selectedToAdd.toList())
                            showAddMembersDialog = false
                        },
                        enabled = selectedToAdd.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Add ${selectedToAdd.size} Selected")
                    }
                }
            }
        }
    }
}
