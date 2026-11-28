package com.example.data.local.entity

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Junction
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(
    tableName = "contacts",
    indices = [Index(value = ["phoneNumber"], unique = true)]
)
data class ContactEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phoneNumber: String,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "groups",
    indices = [Index(value = ["name"], unique = true)]
)
data class GroupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "group_contact_cross_ref",
    primaryKeys = ["groupId", "contactId"],
    foreignKeys = [
        ForeignKey(
            entity = GroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["groupId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ContactEntity::class,
            parentColumns = ["id"],
            childColumns = ["contactId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["groupId"]),
        Index(value = ["contactId"])
    ]
)
data class GroupContactCrossRef(
    val groupId: Long,
    val contactId: Long
)

data class ContactWithGroups(
    @Embedded val contact: ContactEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(
            value = GroupContactCrossRef::class,
            parentColumn = "contactId",
            entityColumn = "groupId"
        )
    )
    val groups: List<GroupEntity>
)

data class GroupWithContacts(
    @Embedded val group: GroupEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(
            value = GroupContactCrossRef::class,
            parentColumn = "groupId",
            entityColumn = "contactId"
        )
    )
    val contacts: List<ContactEntity>
)

@Entity(
    tableName = "campaign_logs",
    indices = [Index(value = ["timestamp"]), Index(value = ["actionType"])]
)
data class CampaignLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val contactName: String,
    val phoneNumber: String,
    val groupName: String,
    val actionType: String, // "CALL", "SMS", "WHATSAPP"
    val status: String, // "Completed", "No Answer", "Sent", "Delivered", "Launched", "Failed", "Stopped", "Sending"
    val details: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "voice_clips")
data class VoiceClipEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val filePath: String,
    val sourceType: String, // "RECORDED" or "IMPORTED"
    val durationMs: Long,
    val createdAt: Long = System.currentTimeMillis()
)
