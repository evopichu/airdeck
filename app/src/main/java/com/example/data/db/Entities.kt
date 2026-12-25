package com.example.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "providers")
data class ProviderEntity(
    @PrimaryKey val id: String,
    val name: String,
    val presetId: String,
    val baseUrl: String,
    val modelId: String,
    val apiFormat: String, // "OPENAI_COMPATIBLE" or "ANTHROPIC"
    val maxTokens: Int = 1024,
    val temperature: Float = 0.4f,
    val streamingEnabled: Boolean = true,
    val requiresKey: Boolean = true,
    val lastLatencyMs: Long? = null,
    val lastCheckedAt: Long? = null,
    val lastStatus: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey val id: String,
    val title: String,
    val providerId: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(
            entity = ConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("conversationId")]
)
data class MessageEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val role: String, // "user", "assistant", "steer", "system_note"
    val content: String,
    val actionLabel: String? = null,
    val actionType: String? = null,
    val actionValue: String? = null,
    val providerLabel: String? = null,
    val latencyMs: Long? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "automations")
data class AutomationEntity(
    @PrimaryKey val id: String,
    val name: String,
    val prompt: String,
    val providerId: String,
    val frequency: String, // AutomationFrequency.name
    val enabled: Boolean = true,
    val requireWifi: Boolean = true,
    val requireCharging: Boolean = false,
    val requireBatteryNotLow: Boolean = true,
    val notifyOnFinish: Boolean = false,
    val lastRunAt: Long? = null,
    val lastRunStatus: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "automation_logs",
    foreignKeys = [
        ForeignKey(
            entity = AutomationEntity::class,
            parentColumns = ["id"],
            childColumns = ["automationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("automationId")]
)
data class AutomationLogEntity(
    @PrimaryKey val id: String,
    val automationId: String,
    val automationName: String,
    val status: String, // "SUCCESS", "FAILED", "SKIPPED"
    val summary: String,
    val providerLabel: String,
    val durationMs: Long,
    val executedAt: Long = System.currentTimeMillis()
)
