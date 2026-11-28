package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.data.local.entity.CampaignLogEntity
import com.example.data.local.entity.ContactEntity
import com.example.data.local.entity.ContactWithGroups
import com.example.data.local.entity.GroupContactCrossRef
import com.example.data.local.entity.GroupEntity
import com.example.data.local.entity.GroupWithContacts
import com.example.data.local.entity.VoiceClipEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ContactDao {
    @Transaction
    @Query("SELECT * FROM contacts ORDER BY name COLLATE NOCASE ASC")
    fun observeContactsWithGroups(): Flow<List<ContactWithGroups>>

    @Query("SELECT * FROM contacts ORDER BY name COLLATE NOCASE ASC")
    fun observeAllContacts(): Flow<List<ContactEntity>>

    @Query("SELECT * FROM contacts WHERE phoneNumber = :phone LIMIT 1")
    suspend fun getByPhone(phone: String): ContactEntity?

    @Query("SELECT phoneNumber FROM contacts")
    suspend fun getAllPhoneNumbers(): List<String>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(contact: ContactEntity): Long

    @Update
    suspend fun update(contact: ContactEntity)

    @Delete
    suspend fun delete(contact: ContactEntity)

    @Query("DELETE FROM contacts WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface GroupDao {
    @Transaction
    @Query("SELECT * FROM groups ORDER BY name COLLATE NOCASE ASC")
    fun observeGroupsWithContacts(): Flow<List<GroupWithContacts>>

    @Transaction
    @Query("SELECT * FROM groups WHERE id = :groupId LIMIT 1")
    fun observeGroupWithContacts(groupId: Long): Flow<GroupWithContacts?>

    @Transaction
    @Query("SELECT * FROM groups WHERE id = :groupId LIMIT 1")
    suspend fun getGroupWithContacts(groupId: Long): GroupWithContacts?

    @Query("SELECT * FROM groups WHERE name = :name COLLATE NOCASE LIMIT 1")
    suspend fun getByName(name: String): GroupEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertGroup(group: GroupEntity): Long

    @Update
    suspend fun updateGroup(group: GroupEntity)

    @Query("DELETE FROM groups WHERE id = :groupId")
    suspend fun deleteGroupById(groupId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addContactToGroup(crossRef: GroupContactCrossRef)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addContactsToGroup(crossRefs: List<GroupContactCrossRef>)

    @Query("DELETE FROM group_contact_cross_ref WHERE groupId = :groupId AND contactId = :contactId")
    suspend fun removeContactFromGroup(groupId: Long, contactId: Long)

    @Query("DELETE FROM group_contact_cross_ref WHERE contactId = :contactId")
    suspend fun clearGroupsForContact(contactId: Long)
}

@Dao
interface CampaignLogDao {
    @Query("SELECT * FROM campaign_logs ORDER BY timestamp DESC")
    fun observeAllLogs(): Flow<List<CampaignLogEntity>>

    @Insert
    suspend fun insertLog(log: CampaignLogEntity): Long

    @Query("UPDATE campaign_logs SET status = :status, details = :details WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String, details: String)

    @Query("DELETE FROM campaign_logs")
    suspend fun clearAll()
}

@Dao
interface VoiceClipDao {
    @Query("SELECT * FROM voice_clips ORDER BY createdAt DESC")
    fun observeAllClips(): Flow<List<VoiceClipEntity>>

    @Insert
    suspend fun insertClip(clip: VoiceClipEntity): Long

    @Query("DELETE FROM voice_clips WHERE id = :id")
    suspend fun deleteClipById(id: Long)
}
