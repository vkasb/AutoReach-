package com.example.ui.screens

import android.Manifest
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContactPhone
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.window.Dialog
import com.example.data.local.entity.ContactEntity
import com.example.data.local.entity.ContactWithGroups
import com.example.data.local.entity.GroupWithContacts
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MonoText
import com.example.ui.components.StatusPill
import com.example.util.AppStrings
import com.example.util.DevicePhoneContact
import com.example.util.ParsedSpreadsheet
import com.example.util.PermissionHelper
import com.example.util.PhoneNormalizer

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ContactsScreen(
    contactsWithGroups: List<ContactWithGroups>,
    groupsWithContacts: List<GroupWithContacts>,
    deviceContacts: List<DevicePhoneContact>,
    isLoadingDeviceContacts: Boolean,
    parsedSpreadsheet: ParsedSpreadsheet?,
    isParsingSpreadsheet: Boolean,
    strings: AppStrings,
    onSaveContact: (Long?, String, String, String, Set<Long>, () -> Unit) -> Unit,
    onDeleteContact: (ContactEntity) -> Unit,
    onLoadDeviceContacts: () -> Unit,
    onImportDeviceContacts: (List<DevicePhoneContact>, Long?, String?, () -> Unit) -> Unit,
    onParseSpreadsheetUri: (Uri) -> Unit,
    onClearSpreadsheet: () -> Unit,
    onImportSpreadsheetRows: (Int, Int, Int?, Int?, Long?, String?, () -> Unit) -> Unit,
    onDownloadSampleTemplate: () -> Unit,
    onRequestPermissionMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilterGroupId by remember { mutableStateOf<Long?>(null) }

    var showManualDialog by remember { mutableStateOf(false) }
    var editingContact by remember { mutableStateOf<ContactWithGroups?>(null) }
    var showPhoneImportDialog by remember { mutableStateOf(false) }
    var contactToDelete by remember { mutableStateOf<ContactEntity?>(null) }

    val readContactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onLoadDeviceContacts()
            showPhoneImportDialog = true
        } else {
            onRequestPermissionMessage("READ_CONTACTS permission is required to import from phonebook")
        }
    }

    val spreadsheetPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onParseSpreadsheetUri(uri)
        }
    }

    val filteredContacts = remember(contactsWithGroups, searchQuery, selectedFilterGroupId) {
        contactsWithGroups.filter { item ->
            val matchesGroup = selectedFilterGroupId == null ||
                item.groups.any { it.id == selectedFilterGroupId }
            val q = searchQuery.trim().lowercase()
            val matchesSearch = q.isEmpty() ||
                item.contact.name.lowercase().contains(q) ||
                item.contact.phoneNumber.lowercase().contains(q) ||
                item.contact.notes.lowercase().contains(q)
            matchesGroup && matchesSearch
        }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingContact = null
                    showManualDialog = true
                },
                modifier = Modifier.testTag("add_contact_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = strings.addContact)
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
                // Summary + Import Action Bar
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                            Text(
                                text = "${contactsWithGroups.size} Contacts",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "${groupsWithContacts.size} Groups saved",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            if (PermissionHelper.isGranted(context, Manifest.permission.READ_CONTACTS)) {
                                onLoadDeviceContacts()
                                showPhoneImportDialog = true
                            } else {
                                readContactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("import_phone_contacts_button")
                    ) {
                        Icon(
                            Icons.Filled.ContactPhone,
                            contentDescription = strings.importPhone,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.importPhone, maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = {
                            spreadsheetPickerLauncher.launch(
                                arrayOf(
                                    "text/csv",
                                    "text/comma-separated-values",
                                    "application/vnd.ms-excel",
                                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                    "*/*"
                                )
                            )
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("import_excel_csv_button")
                    ) {
                        Icon(
                            Icons.Filled.FileUpload,
                            contentDescription = strings.importExcelCsv,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.importExcelCsv, maxLines = 1)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Search Bar + Template link
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(strings.searchContacts) },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("contacts_search_input")
                    )
                    IconButton(
                        onClick = onDownloadSampleTemplate,
                        modifier = Modifier.testTag("download_csv_template_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Download,
                            contentDescription = "Save sample CSV template to Downloads",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                // Group filter chips
                if (groupsWithContacts.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(top = 8.dp)
                    ) {
                        FilterChip(
                            selected = selectedFilterGroupId == null,
                            onClick = { selectedFilterGroupId = null },
                            label = { Text("All (${contactsWithGroups.size})") }
                        )
                        groupsWithContacts.forEach { g ->
                            FilterChip(
                                selected = selectedFilterGroupId == g.group.id,
                                onClick = {
                                    selectedFilterGroupId =
                                        if (selectedFilterGroupId == g.group.id) null else g.group.id
                                },
                                label = { Text("${g.group.name} (${g.contacts.size})") }
                            )
                        }
                    }
                }

                if (isParsingSpreadsheet) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 12.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Parsing spreadsheet file...", style = MaterialTheme.typography.bodyMedium)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (contactsWithGroups.isEmpty()) {
                    EmptyStateCard(
                        icon = Icons.Filled.Person,
                        title = strings.emptyContactsTitle,
                        description = strings.emptyContactsDesc
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    editingContact = null
                                    showManualDialog = true
                                },
                                modifier = Modifier.testTag("empty_add_contact_button")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.addContact)
                            }
                            OutlinedButton(
                                onClick = onDownloadSampleTemplate,
                                modifier = Modifier.testTag("empty_download_template_button")
                            ) {
                                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Sample CSV")
                            }
                        }
                    }
                } else if (filteredContacts.isEmpty()) {
                    EmptyStateCard(
                        icon = Icons.Filled.Search,
                        title = "No matching contacts",
                        description = "Try clearing your search or group filter."
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 88.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(filteredContacts, key = { it.contact.id }) { item ->
                            ContactRowCard(
                                item = item,
                                onEdit = {
                                    editingContact = item
                                    showManualDialog = true
                                },
                                onDelete = { contactToDelete = item.contact }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showManualDialog) {
        ManualContactDialog(
            existing = editingContact,
            groups = groupsWithContacts,
            onDismiss = { showManualDialog = false },
            onSave = { name, phone, notes, groupIds ->
                onSaveContact(editingContact?.contact?.id, name, phone, notes, groupIds) {
                    showManualDialog = false
                }
            }
        )
    }

    if (showPhoneImportDialog) {
        PhoneContactsImportDialog(
            deviceContacts = deviceContacts,
            isLoading = isLoadingDeviceContacts,
            groups = groupsWithContacts,
            onDismiss = { showPhoneImportDialog = false },
            onImport = { selected, groupId, newGroupName ->
                onImportDeviceContacts(selected, groupId, newGroupName) {
                    showPhoneImportDialog = false
                }
            }
        )
    }

    if (parsedSpreadsheet != null) {
        SpreadsheetColumnMapperDialog(
            sheet = parsedSpreadsheet,
            groups = groupsWithContacts,
            onDismiss = onClearSpreadsheet,
            onImport = { nameCol, phoneCol, groupCol, notesCol, defaultGroupId, newGroupName ->
                onImportSpreadsheetRows(
                    nameCol, phoneCol, groupCol, notesCol, defaultGroupId, newGroupName
                ) { }
            }
        )
    }

    contactToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { contactToDelete = null },
            title = { Text("Delete Contact") },
            text = { Text("Remove ${target.name} (${target.phoneNumber}) from your contacts?") },
            confirmButton = {
                Button(onClick = {
                    onDeleteContact(target)
                    contactToDelete = null
                }) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { contactToDelete = null }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ContactRowCard(
    item: ContactWithGroups,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val contact = item.contact
    val initials = contact.name.trim().split(" ")
        .filter { it.isNotEmpty() }
        .take(2)
        .joinToString("") { it.first().uppercase() }
        .ifEmpty { "#" }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("contact_card_${contact.id}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer)
            ) {
                Text(
                    text = initials,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = contact.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                MonoText(text = contact.phoneNumber)
                if (contact.notes.isNotBlank()) {
                    Text(
                        text = contact.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (item.groups.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        item.groups.forEach { grp ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = grp.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }

            IconButton(
                onClick = onEdit,
                modifier = Modifier.testTag("edit_contact_${contact.id}")
            ) {
                Icon(Icons.Filled.Edit, contentDescription = "Edit ${contact.name}")
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("delete_contact_${contact.id}")
            ) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = "Delete ${contact.name}",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ManualContactDialog(
    existing: ContactWithGroups?,
    groups: List<GroupWithContacts>,
    onDismiss: () -> Unit,
    onSave: (String, String, String, Set<Long>) -> Unit
) {
    var name by remember { mutableStateOf(existing?.contact?.name ?: "") }
    var phone by remember { mutableStateOf(existing?.contact?.phoneNumber ?: "") }
    var notes by remember { mutableStateOf(existing?.contact?.notes ?: "") }
    var selectedGroupIds by remember {
        mutableStateOf(existing?.groups?.map { it.id }?.toSet() ?: emptySet())
    }

    val normalizedPreview = remember(phone) { PhoneNormalizer.normalize(phone) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Contact" else "Edit Contact") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Full Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_contact_name_input")
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone Number (+91 default)") },
                    placeholder = { Text("9876543210") },
                    singleLine = true,
                    supportingText = {
                        Text(
                            if (normalizedPreview != null) "Normalized: $normalizedPreview"
                            else if (phone.isNotBlank()) "Enter 7–15 digits"
                            else "10-digit numbers normalize to +91"
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_contact_phone_input")
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (Optional)") },
                    maxLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_contact_notes_input")
                )
                if (groups.isNotEmpty()) {
                    Text("Assign Groups", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        groups.forEach { g ->
                            val selected = selectedGroupIds.contains(g.group.id)
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    selectedGroupIds = if (selected) {
                                        selectedGroupIds - g.group.id
                                    } else {
                                        selectedGroupIds + g.group.id
                                    }
                                },
                                label = { Text(g.group.name) },
                                leadingIcon = if (selected) {
                                    { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                } else null
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, phone, notes, selectedGroupIds) },
                enabled = name.isNotBlank() && normalizedPreview != null,
                modifier = Modifier.testTag("save_manual_contact_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun PhoneContactsImportDialog(
    deviceContacts: List<DevicePhoneContact>,
    isLoading: Boolean,
    groups: List<GroupWithContacts>,
    onDismiss: () -> Unit,
    onImport: (List<DevicePhoneContact>, Long?, String?) -> Unit
) {
    var search by remember { mutableStateOf("") }
    val selectedIds = remember { mutableStateListOf<String>() }
    var targetGroupId by remember { mutableStateOf<Long?>(null) }
    var newGroupName by remember { mutableStateOf("") }
    var groupMenuExpanded by remember { mutableStateOf(false) }

    val filtered = remember(deviceContacts, search) {
        val q = search.trim().lowercase()
        if (q.isEmpty()) deviceContacts
        else deviceContacts.filter {
            it.name.lowercase().contains(q) || it.normalizedPhone.contains(q)
        }
    }

    val selectableInFilter = remember(filtered) { filtered.filter { !it.alreadyInDb } }
    val allSelected = selectableInFilter.isNotEmpty() && selectableInFilter.all { selectedIds.contains(it.id) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .height(580.dp)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Phone Contacts (${deviceContacts.size})",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close")
                    }
                }

                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search phonebook...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                ) {
                    TextButton(
                        onClick = {
                            if (allSelected) {
                                selectableInFilter.forEach { selectedIds.remove(it.id) }
                            } else {
                                selectableInFilter.forEach {
                                    if (!selectedIds.contains(it.id)) selectedIds.add(it.id)
                                }
                            }
                        },
                        enabled = selectableInFilter.isNotEmpty(),
                        modifier = Modifier.testTag("phone_import_select_all_button")
                    ) {
                        Icon(Icons.Filled.SelectAll, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (allSelected) "Deselect All" else "Select All New (${selectableInFilter.size})")
                    }

                    Text(
                        text = "${selectedIds.size} selected",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                // Group assignment
                Box(modifier = Modifier.fillMaxWidth()) {
                    val selectedGroupLabel = when {
                        newGroupName.isNotBlank() -> "New group: $newGroupName"
                        targetGroupId != null -> groups.firstOrNull { it.group.id == targetGroupId }?.group?.name ?: "None"
                        else -> "Assign to Group (Optional)"
                    }
                    OutlinedButton(
                        onClick = { groupMenuExpanded = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(selectedGroupLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    DropdownMenu(
                        expanded = groupMenuExpanded,
                        onDismissRequest = { groupMenuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("No Group") },
                            onClick = {
                                targetGroupId = null
                                newGroupName = ""
                                groupMenuExpanded = false
                            }
                        )
                        groups.forEach { g ->
                            DropdownMenuItem(
                                text = { Text(g.group.name) },
                                onClick = {
                                    targetGroupId = g.group.id
                                    newGroupName = ""
                                    groupMenuExpanded = false
                                }
                            )
                        }
                    }
                }

                if (targetGroupId == null) {
                    OutlinedTextField(
                        value = newGroupName,
                        onValueChange = { newGroupName = it },
                        label = { Text("Or create new group name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                if (isLoading) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.weight(1f).fillMaxWidth()) {
                        CircularProgressIndicator()
                    }
                } else if (filtered.isEmpty()) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.weight(1f).fillMaxWidth()) {
                        Text("No phone contacts found on device", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        items(filtered, key = { it.id }) { contact ->
                            val isChecked = selectedIds.contains(contact.id)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(enabled = !contact.alreadyInDb) {
                                        if (isChecked) selectedIds.remove(contact.id)
                                        else selectedIds.add(contact.id)
                                    }
                                    .padding(horizontal = 6.dp, vertical = 6.dp)
                            ) {
                                Checkbox(
                                    checked = isChecked || contact.alreadyInDb,
                                    enabled = !contact.alreadyInDb,
                                    onCheckedChange = { checked ->
                                        if (checked) {
                                            if (!selectedIds.contains(contact.id)) selectedIds.add(contact.id)
                                        } else {
                                            selectedIds.remove(contact.id)
                                        }
                                    }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = contact.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    MonoText(text = contact.normalizedPhone)
                                }
                                if (contact.alreadyInDb) {
                                    StatusPill("Duplicate")
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Button(
                    onClick = {
                        val chosen = deviceContacts.filter { selectedIds.contains(it.id) }
                        onImport(chosen, targetGroupId, newGroupName.trim().ifEmpty { null })
                    },
                    enabled = selectedIds.isNotEmpty(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("confirm_phone_import_button")
                ) {
                    Text("Import ${selectedIds.size} Contact(s)")
                }
            }
        }
    }
}

@Composable
private fun SpreadsheetColumnMapperDialog(
    sheet: ParsedSpreadsheet,
    groups: List<GroupWithContacts>,
    onDismiss: () -> Unit,
    onImport: (Int, Int, Int?, Int?, Long?, String?) -> Unit
) {
    val headers = sheet.headers
    var nameColIdx by remember {
        mutableStateOf(
            headers.indexOfFirst { it.contains("name", ignoreCase = true) }.takeIf { it >= 0 } ?: 0
        )
    }
    var phoneColIdx by remember {
        mutableStateOf(
            headers.indexOfFirst {
                it.contains("phone", ignoreCase = true) ||
                    it.contains("mobile", ignoreCase = true) ||
                    it.contains("number", ignoreCase = true)
            }.takeIf { it >= 0 } ?: (if (headers.size > 1) 1 else 0)
        )
    }
    var groupColIdx by remember {
        mutableStateOf(
            headers.indexOfFirst { it.contains("group", ignoreCase = true) }.takeIf { it >= 0 }
        )
    }
    var notesColIdx by remember {
        mutableStateOf(
            headers.indexOfFirst { it.contains("note", ignoreCase = true) }.takeIf { it >= 0 }
        )
    }

    var fallbackGroupId by remember { mutableStateOf<Long?>(null) }
    var newGroupName by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(18.dp)
            ) {
                Text(
                    text = "Map Columns • ${sheet.fileName}",
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${sheet.rows.size} data rows detected. Match columns before importing:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                ColumnPickerRow(
                    label = "Name Column *",
                    headers = headers,
                    selectedIndex = nameColIdx,
                    allowNone = false,
                    onSelect = { if (it != null) nameColIdx = it }
                )
                ColumnPickerRow(
                    label = "Phone Column *",
                    headers = headers,
                    selectedIndex = phoneColIdx,
                    allowNone = false,
                    onSelect = { if (it != null) phoneColIdx = it }
                )
                ColumnPickerRow(
                    label = "Group Column",
                    headers = headers,
                    selectedIndex = groupColIdx,
                    allowNone = true,
                    onSelect = { groupColIdx = it }
                )
                ColumnPickerRow(
                    label = "Notes Column",
                    headers = headers,
                    selectedIndex = notesColIdx,
                    allowNone = true,
                    onSelect = { notesColIdx = it }
                )

                if (groupColIdx == null) {
                    var grpMenu by remember { mutableStateOf(false) }
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { grpMenu = true }, modifier = Modifier.fillMaxWidth()) {
                            val label = groups.firstOrNull { it.group.id == fallbackGroupId }?.group?.name
                                ?: "Target Group (Optional)"
                            Text(label)
                        }
                        DropdownMenu(expanded = grpMenu, onDismissRequest = { grpMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("None") },
                                onClick = { fallbackGroupId = null; grpMenu = false }
                            )
                            groups.forEach { g ->
                                DropdownMenuItem(
                                    text = { Text(g.group.name) },
                                    onClick = {
                                        fallbackGroupId = g.group.id
                                        newGroupName = ""
                                        grpMenu = false
                                    }
                                )
                            }
                        }
                    }
                    if (fallbackGroupId == null) {
                        OutlinedTextField(
                            value = newGroupName,
                            onValueChange = { newGroupName = it },
                            label = { Text("Or new group for all imported rows") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // Sample preview
                val firstRow = sheet.rows.firstOrNull()
                if (firstRow != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val previewPhone = firstRow.getOrNull(phoneColIdx).orEmpty()
                        val normalized = PhoneNormalizer.normalize(previewPhone) ?: "Invalid"
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text("Row 1 Preview:", style = MaterialTheme.typography.labelSmall)
                            Text(
                                text = "${firstRow.getOrNull(nameColIdx).orEmpty()} • $normalized",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            onImport(
                                nameColIdx,
                                phoneColIdx,
                                groupColIdx,
                                notesColIdx,
                                fallbackGroupId,
                                newGroupName.trim().ifEmpty { null }
                            )
                        },
                        enabled = sheet.rows.isNotEmpty(),
                        modifier = Modifier.testTag("confirm_spreadsheet_import_button")
                    ) {
                        Text("Import ${sheet.rows.size} Rows")
                    }
                }
            }
        }
    }
}

@Composable
private fun ColumnPickerRow(
    label: String,
    headers: List<String>,
    selectedIndex: Int?,
    allowNone: Boolean,
    onSelect: (Int?) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Box {
            OutlinedButton(onClick = { expanded = true }) {
                val text = if (selectedIndex == null) "None"
                else headers.getOrElse(selectedIndex) { "Col ${selectedIndex + 1}" }
                Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                if (allowNone) {
                    DropdownMenuItem(
                        text = { Text("None") },
                        onClick = { onSelect(null); expanded = false }
                    )
                }
                headers.forEachIndexed { index, title ->
                    DropdownMenuItem(
                        text = { Text("${index + 1}. $title") },
                        onClick = { onSelect(index); expanded = false }
                    )
                }
            }
        }
    }
}
