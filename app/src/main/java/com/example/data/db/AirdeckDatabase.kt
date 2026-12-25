package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ProviderEntity::class,
        ConversationEntity::class,
        MessageEntity::class,
        AutomationEntity::class,
        AutomationLogEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AirdeckDatabase : RoomDatabase() {
    abstract fun providerDao(): ProviderDao
    abstract fun conversationDao(): ConversationDao
    abstract fun messageDao(): MessageDao
    abstract fun automationDao(): AutomationDao
    abstract fun automationLogDao(): AutomationLogDao

    companion object {
        const val DB_NAME = "airdeck.db"

        @Volatile
        private var instance: AirdeckDatabase? = null

        fun getInstance(context: Context): AirdeckDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AirdeckDatabase::class.java,
                    DB_NAME
                ).build().also { instance = it }
            }
        }
    }
}
