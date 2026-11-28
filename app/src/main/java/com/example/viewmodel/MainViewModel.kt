package com.example.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.AutoVoiceApp
import com.example.data.local.entity.CampaignLogEntity
import com.example.data.local.entity.ContactEntity
import com.example.data.local.entity.ContactWithGroups
import com.example.data.local.entity.GroupEntity
import com.example.data.local.entity.GroupWithContacts
import com.example.data.local.entity.VoiceClipEntity
import com.example.data.repository.ImportContactRow
import com.example.service.CampaignCoordinator
import com.example.service.CampaignJobConfig
import com.example.service.CampaignMode
import com.example.service.CampaignRuntimeState
import com.example.service.OutreachCampaignService
import com.example.util.AppLang
import com.example.util.AudioRecorderHelper
import com.example.util.DevicePhoneContact
import com.example.util.ParsedSpreadsheet
import com.example.util.PermissionHelper
import com.example.util.PermissionStatusItem
import com.example.util.PhoneContactsLoader
import com.example.util.SpreadsheetParser
import com.example.util.WhatsAppAttachment
import com.example.util.WhatsAppLauncher
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class WhatsAppQueueState(
    val contacts: List<ContactEntity> = emptyList(),
    val groupName: String = "",
    val currentIndex: Int = 0,
    val messageTemplate: String = "Hello {name}, ",
    val attachment: WhatsAppAttachment? = null,
    val awaitingReturn: Boolean = false,
    val showAutoAdvancePrompt: Boolean = false,
    val sentCount: Int = 0,
    val isFinished: Boolean = false
) {
    val currentContact: ContactEntity? get() = contacts.getOrNull(currentIndex)
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as AutoVoiceApp
    private val repository = app.repository
    val audioHelper = AudioRecorderHelper(application)

    private val _appLang = MutableStateFlow(AppLang.EN)
    val appLang: StateFlow<AppLang> = _appLang.asStateFlow()

    val contactsWithGroups: StateFlow<List<ContactWithGroups>> =
        repository.contactsWithGroups.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val groupsWithContacts: StateFlow<List<GroupWithContacts>> =
        repository.groupsWithContacts.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val logs: StateFlow<List<CampaignLogEntity>> =
        repository.allLogs.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val voiceClips: StateFlow<List<VoiceClipEntity>> =
        repository.allVoiceClips.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val campaignState: StateFlow<CampaignRuntimeState> = CampaignCoordinator.state

    private val _permissionStatuses = MutableStateFlow(PermissionHelper.getStatuses(application))
    val permissionStatuses: StateFlow<List<PermissionStatusItem>> = _permissionStatuses.asStateFlow()

    private val _snackbarMessage = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessage: SharedFlow<String> = _snackbarMessage.asSharedFlow()

    // Phone import state
    private val _deviceContacts = MutableStateFlow<List<DevicePhoneContact>>(emptyList())
    val deviceContacts: StateFlow<List<DevicePhoneContact>> = _deviceContacts.asStateFlow()
    private val _isLoadingDeviceContacts = MutableStateFlow(false)
    val isLoadingDeviceContacts: StateFlow<Boolean> = _isLoadingDeviceContacts.asStateFlow()

    // Spreadsheet import state
    private val _parsedSpreadsheet = MutableStateFlow<ParsedSpreadsheet?>(null)
    val parsedSpreadsheet: StateFlow<ParsedSpreadsheet?> = _parsedSpreadsheet.asStateFlow()
    private val _isParsingSpreadsheet = MutableStateFlow(false)
    val isParsingSpreadsheet: StateFlow<Boolean> = _isParsingSpreadsheet.asStateFlow()

    // Voice studio state
    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()
    private val _recordingElapsedSec = MutableStateFlow(0)
    val recordingElapsedSec: StateFlow<Int> = _recordingElapsedSec.asStateFlow()
    private var recordingTimerJob: Job? = null

    private val _playingClipId = MutableStateFlow<Long?>(null)
    val playingClipId: StateFlow<Long?> = _playingClipId.asStateFlow()

    private val _selectedClipId = MutableStateFlow<Long?>(null)
    val selectedClipId: StateFlow<Long?> = _selectedClipId.asStateFlow()

    // Campaign target state
    private val _selectedCampaignTab = MutableStateFlow(0) // 0=Call, 1=SMS, 2=WhatsApp
    val selectedCampaignTab: StateFlow<Int> = _selectedCampaignTab.asStateFlow()

    private val _selectedGroupId = MutableStateFlow<Long?>(null)
    val selectedGroupId: StateFlow<Long?> = _selectedGroupId.asStateFlow()

    private val _customSelectedContactIds = MutableStateFlow<Set<Long>>(emptySet())
    val customSelectedContactIds: StateFlow<Set<Long>> = _customSelectedContactIds.asStateFlow()

    // WhatsApp Queue state
    private val _whatsAppQueue = MutableStateFlow(WhatsAppQueueState())
    val whatsAppQueue: StateFlow<WhatsAppQueueState> = _whatsAppQueue.asStateFlow()

    fun toggleLanguage() {
        _appLang.value = if (_appLang.value == AppLang.EN) AppLang.HI else AppLang.EN
    }

    fun refreshPermissions() {
        _permissionStatuses.value = PermissionHelper.getStatuses(app)
    }

    fun emitMessage(msg: String) {
        _snackbarMessage.tryEmit(msg)
    }

    // --- Contacts & Groups ---

    fun observeGroup(groupId: Long): Flow<GroupWithContacts?> = repository.observeGroupWithContacts(groupId)

    fun saveContact(
        existingId: Long? = null,
        name: String,
        phone: String,
        notes: String,
        groupIds: Set<Long>,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            val result = repository.upsertManualContact(existingId, name, phone, notes, groupIds)
            result.fold(
                onSuccess = {
                    emitMessage(if (existingId == null) "Contact saved" else "Contact updated")
                    onSuccess()
                },
                onFailure = { emitMessage(it.message ?: "Failed to save contact") }
            )
        }
    }

    fun deleteContact(contact: ContactEntity) {
        viewModelScope.launch {
            repository.deleteContact(contact)
            _customSelectedContactIds.update { it - contact.id }
            emitMessage("Deleted ${contact.name}")
        }
    }

    fun createGroup(name: String, description: String, onSuccess: (Long) -> Unit = {}) {
        viewModelScope.launch {
            repository.createGroup(name, description).fold(
                onSuccess = { id ->
                    emitMessage("Group \"$name\" created")
                    onSuccess(id)
                },
                onFailure = { emitMessage(it.message ?: "Failed to create group") }
            )
        }
    }

    fun renameGroup(group: GroupEntity, newName: String, newDesc: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            repository.renameGroup(group, newName, newDesc).fold(
                onSuccess = {
                    emitMessage("Group updated")
                    onSuccess()
                },
                onFailure = { emitMessage(it.message ?: "Failed to update group") }
            )
        }
    }

    fun deleteGroup(group: GroupEntity) {
        viewModelScope.launch {
            repository.deleteGroup(group.id)
            if (_selectedGroupId.value == group.id) {
                _selectedGroupId.value = null
            }
            emitMessage("Group \"${group.name}\" deleted")
        }
    }

    fun addContactsToGroup(groupId: Long, contactIds: List<Long>) {
        viewModelScope.launch {
            repository.addContactsToGroup(groupId, contactIds)
            emitMessage("Added ${contactIds.size} contact(s) to group")
        }
    }

    fun removeContactFromGroup(groupId: Long, contactId: Long) {
        viewModelScope.launch {
            repository.removeContactFromGroup(groupId, contactId)
            emitMessage("Removed contact from group")
        }
    }

    // --- Phone Contacts Import ---

    fun loadDevicePhoneContacts() {
        viewModelScope.launch {
            _isLoadingDeviceContacts.value = true
            val existing = repository.getAllExistingNormalizedPhones()
            PhoneContactsLoader.loadDeviceContacts(app, existing).fold(
                onSuccess = { _deviceContacts.value = it },
                onFailure = { emitMessage(it.message ?: "Unable to read phone contacts") }
            )
            _isLoadingDeviceContacts.value = false
        }
    }

    fun importSelectedDeviceContacts(
        contacts: List<DevicePhoneContact>,
        targetGroupId: Long?,
        newGroupName: String?,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            val rows = contacts.map {
                ImportContactRow(name = it.name, rawPhone = it.normalizedPhone)
            }
            val result = repository.bulkImportContacts(rows, targetGroupId, newGroupName)
            emitMessage(
                "Imported ${result.insertedCount} contacts (${result.skippedDuplicates} duplicates skipped)"
            )
            onDone()
        }
    }

    // --- Excel / CSV Import ---

    fun parseSpreadsheetUri(uri: Uri) {
        viewModelScope.launch {
            _isParsingSpreadsheet.value = true
            SpreadsheetParser.parseUri(app, uri).fold(
                onSuccess = { _parsedSpreadsheet.value = it },
                onFailure = { emitMessage("Parse failed: ${it.message}") }
            )
            _isParsingSpreadsheet.value = false
        }
    }

    fun clearParsedSpreadsheet() {
        _parsedSpreadsheet.value = null
    }

    fun importSpreadsheetRows(
        nameColIdx: Int,
        phoneColIdx: Int,
        groupColIdx: Int?,
        notesColIdx: Int?,
        defaultGroupId: Long?,
        newGroupName: String?,
        onDone: () -> Unit
    ) {
        val sheet = _parsedSpreadsheet.value ?: return
        viewModelScope.launch {
            val rows = sheet.rows.mapNotNull { row ->
                val rawPhone = row.getOrNull(phoneColIdx)?.trim().orEmpty()
                if (rawPhone.isEmpty()) return@mapNotNull null
                val rawName = row.getOrNull(nameColIdx)?.trim().orEmpty()
                val rawGroup = groupColIdx?.let { row.getOrNull(it)?.trim() }
                val rawNotes = notesColIdx?.let { row.getOrNull(it)?.trim() }.orEmpty()
                ImportContactRow(
                    name = rawName,
                    rawPhone = rawPhone,
                    groupName = rawGroup,
                    notes = rawNotes
                )
            }
            val res = repository.bulkImportContacts(rows, defaultGroupId, newGroupName)
            emitMessage(
                "Imported ${res.insertedCount} contacts • ${res.skippedDuplicates} duplicates • ${res.skippedInvalid} invalid"
            )
            _parsedSpreadsheet.value = null
            onDone()
        }
    }

    fun downloadSampleCsvTemplate() {
        viewModelScope.launch {
            SpreadsheetParser.saveSampleTemplateToDownloads(app).fold(
                onSuccess = { path -> emitMessage("Saved template to $path") },
                onFailure = { emitMessage("Template save failed: ${it.message}") }
            )
        }
    }

    // --- Voice Studio ---

    fun startVoiceRecording() {
        if (_isRecording.value) return
        audioHelper.startRecording().fold(
            onSuccess = {
                _isRecording.value = true
                _recordingElapsedSec.value = 0
                recordingTimerJob?.cancel()
                recordingTimerJob = viewModelScope.launch {
                    while (true) {
                        delay(1000L)
                        _recordingElapsedSec.update { it + 1 }
                    }
                }
            },
            onFailure = { emitMessage("Recording failed: ${it.message}") }
        )
    }

    fun stopAndSaveRecording(customTitle: String? = null) {
        recordingTimerJob?.cancel()
        recordingTimerJob = null
        _isRecording.value = false
        val file = audioHelper.stopRecording()
        if (file == null) {
            emitMessage("Recording was empty or too short")
            return
        }
        viewModelScope.launch {
            val durationMs = audioHelper.getAudioDurationMs(file.absolutePath)
            val stamp = SimpleDateFormat("dd MMM HH:mm", Locale.getDefault()).format(Date())
            val title = customTitle?.trim()?.ifEmpty { null } ?: "Voice Recording ($stamp)"
            val id = repository.insertVoiceClip(
                VoiceClipEntity(
                    title = title,
                    filePath = file.absolutePath,
                    sourceType = "RECORDED",
                    durationMs = durationMs
                )
            )
            _selectedClipId.value = id
            emitMessage("Saved recording (${audioHelper.formatDuration(durationMs)})")
        }
    }

    fun cancelRecording() {
        recordingTimerJob?.cancel()
        recordingTimerJob = null
        _isRecording.value = false
        _recordingElapsedSec.value = 0
        audioHelper.cancelRecording()
    }

    fun importAudioFile(uri: Uri) {
        viewModelScope.launch {
            audioHelper.importAudioUri(uri).fold(
                onSuccess = { (displayName, file) ->
                    val durationMs = audioHelper.getAudioDurationMs(file.absolutePath)
                    val id = repository.insertVoiceClip(
                        VoiceClipEntity(
                            title = displayName,
                            filePath = file.absolutePath,
                            sourceType = "IMPORTED",
                            durationMs = durationMs
                        )
                    )
                    _selectedClipId.value = id
                    emitMessage("Loaded audio: $displayName (${audioHelper.formatDuration(durationMs)})")
                },
                onFailure = { emitMessage("Audio import failed: ${it.message}") }
            )
        }
    }

    fun togglePlayClip(clip: VoiceClipEntity) {
        if (_playingClipId.value == clip.id) {
            audioHelper.stopPlayback()
            _playingClipId.value = null
        } else {
            _playingClipId.value = clip.id
            audioHelper.playFile(
                filePath = clip.filePath,
                onCompleted = { _playingClipId.value = null },
                onError = { err ->
                    _playingClipId.value = null
                    emitMessage(err)
                }
            )
        }
    }

    fun selectClip(clipId: Long) {
        _selectedClipId.value = clipId
    }

    fun deleteClip(clip: VoiceClipEntity) {
        viewModelScope.launch {
            if (_playingClipId.value == clip.id) {
                audioHelper.stopPlayback()
                _playingClipId.value = null
            }
            if (_selectedClipId.value == clip.id) {
                _selectedClipId.value = null
            }
            repository.deleteVoiceClip(clip)
            emitMessage("Deleted audio clip")
        }
    }

    // --- Campaign Target & Execution ---

    fun setCampaignTab(tab: Int) {
        _selectedCampaignTab.value = tab
    }

    fun selectTargetGroup(groupId: Long?) {
        _selectedGroupId.value = groupId
        if (groupId != null) {
            val group = groupsWithContacts.value.firstOrNull { it.group.id == groupId }
            if (group != null) {
                syncWhatsAppQueueWithTargets(group.contacts, group.group.name)
            }
        }
    }

    fun setCustomSelectedContacts(ids: Set<Long>) {
        _customSelectedContactIds.value = ids
        if (ids.isNotEmpty()) {
            _selectedGroupId.value = null
            val selectedContacts = contactsWithGroups.value
                .map { it.contact }
                .filter { ids.contains(it.id) }
            syncWhatsAppQueueWithTargets(selectedContacts, "Custom Selection")
        }
    }

    fun launchCampaignForGroup(groupId: Long, modeTab: Int) {
        _selectedGroupId.value = groupId
        _selectedCampaignTab.value = modeTab
        val group = groupsWithContacts.value.firstOrNull { it.group.id == groupId }
        if (group != null) {
            syncWhatsAppQueueWithTargets(group.contacts, group.group.name)
        }
    }

    fun resolveTargetContacts(): Pair<String, List<ContactEntity>> {
        val gid = _selectedGroupId.value
        if (gid != null) {
            val group = groupsWithContacts.value.firstOrNull { it.group.id == gid }
            if (group != null) {
                return group.group.name to group.contacts
            }
        }
        val customIds = _customSelectedContactIds.value
        if (customIds.isNotEmpty()) {
            val list = contactsWithGroups.value.map { it.contact }.filter { customIds.contains(it.id) }
            return "Custom Selection" to list
        }
        return "" to emptyList()
    }

    fun startVoiceCallCampaign(answerDelaySec: Int, ringTimeoutSec: Int, cooldownSec: Int) {
        if (campaignState.value.isRunning) {
            emitMessage("A campaign is already running")
            return
        }
        val (groupName, targets) = resolveTargetContacts()
        if (targets.isEmpty()) {
            emitMessage("Select a group or contacts with at least 1 recipient")
            return
        }
        val clip = voiceClips.value.firstOrNull { it.id == _selectedClipId.value }
        if (clip == null || !File(clip.filePath).exists()) {
            emitMessage("Record or pick a voice audio file first")
            return
        }
        if (_playingClipId.value != null) {
            audioHelper.stopPlayback()
            _playingClipId.value = null
        }

        OutreachCampaignService.startCampaign(
            app,
            CampaignJobConfig(
                mode = CampaignMode.CALL,
                groupName = groupName,
                contacts = targets,
                audioFilePath = clip.filePath,
                answerDelaySec = answerDelaySec,
                ringTimeoutSec = ringTimeoutSec,
                cooldownSec = cooldownSec
            )
        )
    }

    fun startSmsCampaign(template: String, delaySec: Int) {
        if (campaignState.value.isRunning) {
            emitMessage("A campaign is already running")
            return
        }
        if (template.isBlank()) {
            emitMessage("Enter an SMS message before starting")
            return
        }
        val (groupName, targets) = resolveTargetContacts()
        if (targets.isEmpty()) {
            emitMessage("Select a group or contacts with at least 1 recipient")
            return
        }

        OutreachCampaignService.startCampaign(
            app,
            CampaignJobConfig(
                mode = CampaignMode.SMS,
                groupName = groupName,
                contacts = targets,
                smsTemplate = template.trim(),
                smsDelaySec = delaySec
            )
        )
    }

    fun pauseCampaign() {
        OutreachCampaignService.sendAction(app, OutreachCampaignService.ACTION_PAUSE)
    }

    fun resumeCampaign() {
        OutreachCampaignService.sendAction(app, OutreachCampaignService.ACTION_RESUME)
    }

    fun stopCampaign() {
        OutreachCampaignService.sendAction(app, OutreachCampaignService.ACTION_STOP)
    }

    // --- WhatsApp Queue ---

    fun syncWhatsAppQueueWithTargets(contacts: List<ContactEntity>, groupName: String) {
        _whatsAppQueue.update { current ->
            current.copy(
                contacts = contacts,
                groupName = groupName,
                currentIndex = 0,
                awaitingReturn = false,
                showAutoAdvancePrompt = false,
                sentCount = 0,
                isFinished = false
            )
        }
    }

    fun setWhatsAppMessage(text: String) {
        _whatsAppQueue.update { it.copy(messageTemplate = text) }
    }

    fun pickWhatsAppAttachment(uri: Uri) {
        viewModelScope.launch {
            WhatsAppLauncher.copyAttachmentToAppStorage(app, uri).fold(
                onSuccess = { att ->
                    _whatsAppQueue.update { it.copy(attachment = att) }
                    emitMessage("Attached ${att.displayName}")
                },
                onFailure = { emitMessage("Attachment failed: ${it.message}") }
            )
        }
    }

    fun clearWhatsAppAttachment() {
        val oldPath = _whatsAppQueue.value.attachment?.localFilePath
        _whatsAppQueue.update { it.copy(attachment = null) }
        if (oldPath != null) {
            try { File(oldPath).delete() } catch (_: Exception) {}
        }
    }

    fun sendCurrentWhatsApp() {
        val q = _whatsAppQueue.value
        val contact = q.currentContact ?: run {
            emitMessage("No contact selected in WhatsApp queue")
            return
        }
        val personalized = q.messageTemplate.replace("{name}", contact.name, ignoreCase = true)
        if (personalized.isBlank() && q.attachment == null) {
            emitMessage("Enter a message or attach a file")
            return
        }

        WhatsAppLauncher.launchWhatsApp(
            context = app,
            phoneNumber = contact.phoneNumber,
            message = personalized,
            attachment = q.attachment
        ).fold(
            onSuccess = { info ->
                viewModelScope.launch {
                    repository.insertLog(
                        contactName = contact.name,
                        phoneNumber = contact.phoneNumber,
                        groupName = q.groupName.ifEmpty { "Direct Selection" },
                        actionType = "WHATSAPP",
                        status = "Launched",
                        details = buildString {
                            append(personalized.take(60))
                            if (q.attachment != null) {
                                if (isNotEmpty()) append(" • ")
                                append("File: ${q.attachment.displayName}")
                            }
                        }
                    )
                }
                _whatsAppQueue.update {
                    it.copy(
                        awaitingReturn = true,
                        showAutoAdvancePrompt = false,
                        sentCount = it.sentCount + 1
                    )
                }
                emitMessage(info)
            },
            onFailure = { err ->
                viewModelScope.launch {
                    repository.insertLog(
                        contactName = contact.name,
                        phoneNumber = contact.phoneNumber,
                        groupName = q.groupName.ifEmpty { "Direct Selection" },
                        actionType = "WHATSAPP",
                        status = "Failed",
                        details = err.message ?: "Unable to launch WhatsApp"
                    )
                }
                emitMessage(err.message ?: "Unable to open WhatsApp")
            }
        )
    }

    fun onAppResumed() {
        refreshPermissions()
        val q = _whatsAppQueue.value
        if (q.awaitingReturn && q.contacts.isNotEmpty()) {
            val nextIdx = q.currentIndex + 1
            if (nextIdx < q.contacts.size) {
                _whatsAppQueue.update {
                    it.copy(
                        currentIndex = nextIdx,
                        awaitingReturn = false,
                        showAutoAdvancePrompt = true
                    )
                }
            } else {
                _whatsAppQueue.update {
                    it.copy(
                        awaitingReturn = false,
                        showAutoAdvancePrompt = false,
                        isFinished = true
                    )
                }
            }
        }
    }

    fun skipWhatsAppNext() {
        _whatsAppQueue.update { q ->
            val nextIdx = q.currentIndex + 1
            if (nextIdx < q.contacts.size) {
                q.copy(currentIndex = nextIdx, showAutoAdvancePrompt = false)
            } else {
                q.copy(showAutoAdvancePrompt = false, isFinished = true)
            }
        }
    }

    fun previousWhatsApp() {
        _whatsAppQueue.update { q ->
            q.copy(
                currentIndex = (q.currentIndex - 1).coerceAtLeast(0),
                isFinished = false,
                showAutoAdvancePrompt = false
            )
        }
    }

    fun resetWhatsAppQueue() {
        _whatsAppQueue.update {
            it.copy(
                currentIndex = 0,
                awaitingReturn = false,
                showAutoAdvancePrompt = false,
                sentCount = 0,
                isFinished = false
            )
        }
    }

    fun dismissAutoAdvancePrompt() {
        _whatsAppQueue.update { it.copy(showAutoAdvancePrompt = false) }
    }

    // --- Logs ---

    fun exportLogsToCsv(filteredLogs: List<CampaignLogEntity>) {
        if (filteredLogs.isEmpty()) {
            emitMessage("No logs to export")
            return
        }
        viewModelScope.launch {
            SpreadsheetParser.exportLogsCsvToDownloads(app, filteredLogs).fold(
                onSuccess = { path -> emitMessage("Exported ${filteredLogs.size} logs to $path") },
                onFailure = { emitMessage("CSV export failed: ${it.message}") }
            )
        }
    }

    fun clearAllLogs() {
        viewModelScope.launch {
            repository.clearAllLogs()
            emitMessage("Campaign logs cleared")
        }
    }

    override fun onCleared() {
        audioHelper.stopPlayback()
        if (_isRecording.value) {
            audioHelper.cancelRecording()
        }
        super.onCleared()
    }
}
