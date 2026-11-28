package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.local.dao.CampaignLogDao
import com.example.data.local.dao.ContactDao
import com.example.data.local.dao.GroupDao
import com.example.data.local.dao.VoiceClipDao
import com.example.data.local.entity.CampaignLogEntity
import com.example.data.local.entity.ContactEntity
import com.example.data.local.entity.GroupContactCrossRef
import com.example.data.local.entity.GroupEntity
import com.example.data.local.entity.VoiceClipEntity

@Database(
    entities = [
        ContactEntity::class,
        GroupEntity::class,
        GroupContactCrossRef::class,
        CampaignLogEntity::class,
        VoiceClipEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun contactDao(): ContactDao
    abstract fun groupDao(): GroupDao
    abstract fun campaignLogDao(): CampaignLogDao
    abstract fun voiceClipDao(): VoiceClipDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "autovoice_outreach.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
