package com.example.data.repository

import com.example.data.local.AppDatabase
import com.example.data.local.entity.CampaignLogEntity
import com.example.data.local.entity.ContactEntity
import com.example.data.local.entity.ContactWithGroups
import com.example.data.local.entity.GroupContactCrossRef
import com.example.data.local.entity.GroupEntity
import com.example.data.local.entity.GroupWithContacts
import com.example.data.local.entity.VoiceClipEntity
import com.example.util.PhoneNormalizer
import kotlinx.coroutines.flow.Flow

data class BulkImportResult(
    val insertedCount: Int,
    val skippedDuplicates: Int,
    val skippedInvalid: Int,
    val createdGroupsCount: Int
)

data class ImportContactRow(
    val name: String,
    val rawPhone: String,
    val groupName: String? = null,
    val notes: String = ""
)

class OutreachRepository(private val db: AppDatabase) {
    private val contactDao = db.contactDao()
    private val groupDao = db.groupDao()
    private val logDao = db.campaignLogDao()
    private val voiceClipDao = db.voiceClipDao()

    val contactsWithGroups: Flow<List<ContactWithGroups>> = contactDao.observeContactsWithGroups()
    val allContacts: Flow<List<ContactEntity>> = contactDao.observeAllContacts()
    val groupsWithContacts: Flow<List<GroupWithContacts>> = groupDao.observeGroupsWithContacts()
    val allLogs: Flow<List<CampaignLogEntity>> = logDao.observeAllLogs()
    val allVoiceClips: Flow<List<VoiceClipEntity>> = voiceClipDao.observeAllClips()

    fun observeGroupWithContacts(groupId: Long): Flow<GroupWithContacts?> =
        groupDao.observeGroupWithContacts(groupId)

    suspend fun getAllExistingNormalizedPhones(): Set<String> =
        contactDao.getAllPhoneNumbers().toSet()

    suspend fun upsertManualContact(
        existingId: Long? = null,
        name: String,
        rawPhone: String,
        notes: String,
        groupIds: Set<Long>
    ): Result<Long> {
        val trimmedName = name.trim()
        if (trimmedName.isEmpty()) {
            return Result.failure(IllegalArgumentException("Name cannot be empty"))
        }
        val normalized = PhoneNormalizer.normalize(rawPhone)
            ?: return Result.failure(IllegalArgumentException("Enter a valid phone number"))

        val duplicate = contactDao.getByPhone(normalized)
        if (duplicate != null && duplicate.id != existingId) {
            return Result.failure(IllegalArgumentException("Phone number $normalized already exists (${duplicate.name})"))
        }

        val contactId = if (existingId != null && existingId > 0L) {
            contactDao.update(
                ContactEntity(
                    id = existingId,
                    name = trimmedName,
                    phoneNumber = normalized,
                    notes = notes.trim()
                )
            )
            groupDao.clearGroupsForContact(existingId)
            existingId
        } else {
            val insertedId = contactDao.insert(
                ContactEntity(
                    name = trimmedName,
                    phoneNumber = normalized,
                    notes = notes.trim()
                )
            )
            if (insertedId <= 0L) {
                return Result.failure(IllegalArgumentException("Could not save contact"))
            }
            insertedId
        }

        if (groupIds.isNotEmpty()) {
            groupDao.addContactsToGroup(
                groupIds.map { gid -> GroupContactCrossRef(groupId = gid, contactId = contactId) }
            )
        }
        return Result.success(contactId)
    }

    suspend fun deleteContact(contact: ContactEntity) {
        contactDao.delete(contact)
    }

    suspend fun createGroup(name: String, description: String = ""): Result<Long> {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Group name cannot be empty"))
        }
        val existing = groupDao.getByName(trimmed)
        if (existing != null) {
            return Result.failure(IllegalArgumentException("Group \"$trimmed\" already exists"))
        }
        val id = groupDao.insertGroup(GroupEntity(name = trimmed, description = description.trim()))
        return if (id > 0L) Result.success(id) else Result.failure(IllegalArgumentException("Unable to create group"))
    }

    suspend fun renameGroup(group: GroupEntity, newName: String, newDescription: String): Result<Unit> {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Group name cannot be empty"))
        }
        val existing = groupDao.getByName(trimmed)
        if (existing != null && existing.id != group.id) {
            return Result.failure(IllegalArgumentException("Group \"$trimmed\" already exists"))
        }
        groupDao.updateGroup(group.copy(name = trimmed, description = newDescription.trim()))
        return Result.success(Unit)
    }

    suspend fun deleteGroup(groupId: Long) {
        groupDao.deleteGroupById(groupId)
    }

    suspend fun addContactsToGroup(groupId: Long, contactIds: List<Long>) {
        if (contactIds.isEmpty()) return
        groupDao.addContactsToGroup(
            contactIds.map { cid -> GroupContactCrossRef(groupId = groupId, contactId = cid) }
        )
    }

    suspend fun removeContactFromGroup(groupId: Long, contactId: Long) {
        groupDao.removeContactFromGroup(groupId, contactId)
    }

    suspend fun bulkImportContacts(
        rows: List<ImportContactRow>,
        defaultGroupId: Long? = null,
        newGroupName: String? = null
    ): BulkImportResult {
        var inserted = 0
        var skippedDuplicates = 0
        var skippedInvalid = 0
        var createdGroups = 0

        val groupCache = mutableMapOf<String, Long>()
        var targetGroupId = defaultGroupId

        val cleanNewGroup = newGroupName?.trim().orEmpty()
        if (targetGroupId == null && cleanNewGroup.isNotEmpty()) {
            val existingGroup = groupDao.getByName(cleanNewGroup)
            targetGroupId = if (existingGroup != null) {
                existingGroup.id
            } else {
                val createdId = groupDao.insertGroup(GroupEntity(name = cleanNewGroup))
                if (createdId > 0) {
                    createdGroups++
                    createdId
                } else {
                    groupDao.getByName(cleanNewGroup)?.id
                }
            }
        }

        val seenInBatch = mutableSetOf<String>()
        val existingPhones = contactDao.getAllPhoneNumbers().toMutableSet()

        for (row in rows) {
            val normalized = PhoneNormalizer.normalize(row.rawPhone)
            if (normalized == null) {
                skippedInvalid++
                continue
            }
            val cleanName = row.name.trim().ifEmpty { normalized }

            val contactId: Long? = if (existingPhones.contains(normalized) || seenInBatch.contains(normalized)) {
                skippedDuplicates++
                // Still assign existing contact to target group if user chose one explicitly
                contactDao.getByPhone(normalized)?.id
            } else {
                val newId = contactDao.insert(
                    ContactEntity(
                        name = cleanName,
                        phoneNumber = normalized,
                        notes = row.notes.trim()
                    )
                )
                if (newId > 0L) {
                    inserted++
                    seenInBatch.add(normalized)
                    existingPhones.add(normalized)
                    newId
                } else {
                    skippedDuplicates++
                    contactDao.getByPhone(normalized)?.id
                }
            }

            if (contactId != null && contactId > 0L) {
                // Assign to row-specific group if mapped, else targetGroupId
                val rowGroupName = row.groupName?.trim().orEmpty()
                val resolvedGroupId: Long? = when {
                    rowGroupName.isNotEmpty() -> {
                        val key = rowGroupName.lowercase()
                        groupCache[key] ?: run {
                            val existing = groupDao.getByName(rowGroupName)
                            val gid = existing?.id ?: run {
                                val created = groupDao.insertGroup(GroupEntity(name = rowGroupName))
                                if (created > 0L) {
                                    createdGroups++
                                    created
                                } else {
                                    groupDao.getByName(rowGroupName)?.id
                                }
                            }
                            if (gid != null) groupCache[key] = gid
                            gid
                        }
                    }
                    else -> targetGroupId
                }
                if (resolvedGroupId != null) {
                    groupDao.addContactToGroup(GroupContactCrossRef(resolvedGroupId, contactId))
                }
            }
        }

        return BulkImportResult(
            insertedCount = inserted,
            skippedDuplicates = skippedDuplicates,
            skippedInvalid = skippedInvalid,
            createdGroupsCount = createdGroups
        )
    }

    suspend fun insertLog(
        contactName: String,
        phoneNumber: String,
        groupName: String,
        actionType: String,
        status: String,
        details: String = ""
    ): Long {
        return logDao.insertLog(
            CampaignLogEntity(
                contactName = contactName,
                phoneNumber = phoneNumber,
                groupName = groupName,
                actionType = actionType,
                status = status,
                details = details
            )
        )
    }

    suspend fun updateLogStatus(logId: Long, status: String, details: String) {
        logDao.updateStatus(logId, status, details)
    }

    suspend fun clearAllLogs() {
        logDao.clearAll()
    }

    suspend fun insertVoiceClip(clip: VoiceClipEntity): Long = voiceClipDao.insertClip(clip)

    suspend fun deleteVoiceClip(clip: VoiceClipEntity) {
        voiceClipDao.deleteClipById(clip.id)
        try {
            java.io.File(clip.filePath).delete()
        } catch (_: Exception) {
        }
    }
}
