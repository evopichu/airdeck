package com.example.data.repository

import android.content.Context
import com.example.core.AppPreferences
import com.example.core.SecureKeyStore
import com.example.core.UserSettings
import com.example.data.db.AirdeckDatabase
import com.example.data.db.AutomationEntity
import com.example.data.db.AutomationLogEntity
import com.example.data.db.ConversationEntity
import com.example.data.db.MessageEntity
import com.example.data.db.ProviderEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class VaultStats(
    val encryptedKeyCount: Int,
    val databaseSizeBytes: Long
)

class AirdeckRepository(
    private val context: Context,
    private val db: AirdeckDatabase,
    val keyStore: SecureKeyStore,
    val preferences: AppPreferences
) {
    val settings: StateFlow<UserSettings> = preferences.settings

    val providers: Flow<List<ProviderEntity>> = db.providerDao().observeAll()
    val conversations: Flow<List<ConversationEntity>> = db.conversationDao().observeAll()
    val conversationCount: Flow<Int> = db.conversationDao().observeCount()
    val messageCount: Flow<Int> = db.messageDao().observeCount()
    val automations: Flow<List<AutomationEntity>> = db.automationDao().observeAll()
    val automationCount: Flow<Int> = db.automationDao().observeCount()
    val automationLogs: Flow<List<AutomationLogEntity>> = db.automationLogDao().observeRecent()
    val logCount: Flow<Int> = db.automationLogDao().observeCount()

    fun observeMessages(conversationId: String): Flow<List<MessageEntity>> =
        db.messageDao().observeByConversation(conversationId)

    suspend fun getProvider(id: String): ProviderEntity? = db.providerDao().getById(id)

    suspend fun getAllProviders(): List<ProviderEntity> = db.providerDao().getAll()

    suspend fun getMessages(conversationId: String): List<MessageEntity> =
        db.messageDao().getByConversation(conversationId)

    suspend fun saveProvider(provider: ProviderEntity, newApiKey: String?) {
        db.providerDao().upsert(provider)
        if (newApiKey != null) {
            keyStore.saveApiKey(provider.id, newApiKey)
        }
        val currentActive = settings.value.activeProviderId
        if (currentActive.isBlank()) {
            preferences.update { it.copy(activeProviderId = provider.id) }
        }
    }

    suspend fun updateProviderHealth(id: String, latencyMs: Long?, status: String) {
        val existing = db.providerDao().getById(id) ?: return
        db.providerDao().upsert(
            existing.copy(
                lastLatencyMs = latencyMs,
                lastCheckedAt = System.currentTimeMillis(),
                lastStatus = status
            )
        )
    }

    suspend fun deleteProvider(id: String) {
        db.providerDao().deleteById(id)
        keyStore.removeApiKey(id)
        if (settings.value.activeProviderId == id) {
            val next = db.providerDao().getAll().firstOrNull()?.id.orEmpty()
            preferences.update { it.copy(activeProviderId = next) }
        }
    }

    fun setActiveProvider(id: String) {
        preferences.update { it.copy(activeProviderId = id) }
    }

    suspend fun createConversation(providerId: String, title: String = "New command"): ConversationEntity {
        val entity = ConversationEntity(
            id = UUID.randomUUID().toString(),
            title = title.take(60),
            providerId = providerId
        )
        db.conversationDao().upsert(entity)
        return entity
    }

    suspend fun updateConversationTitle(id: String, title: String) {
        db.conversationDao().updateTitle(id, title.take(60), System.currentTimeMillis())
    }

    suspend fun deleteConversation(id: String) {
        db.conversationDao().deleteById(id)
    }

    suspend fun addMessage(message: MessageEntity) {
        db.messageDao().insert(message)
        db.conversationDao().touch(message.conversationId, System.currentTimeMillis())
    }

    suspend fun getAutomation(id: String): AutomationEntity? = db.automationDao().getById(id)

    suspend fun saveAutomation(automation: AutomationEntity) {
        db.automationDao().upsert(automation)
    }

    suspend fun deleteAutomation(id: String) {
        db.automationDao().deleteById(id)
    }

    suspend fun recordAutomationRun(
        automation: AutomationEntity,
        status: String,
        summary: String,
        providerLabel: String,
        durationMs: Long
    ) {
        val now = System.currentTimeMillis()
        db.automationDao().updateLastRun(automation.id, now, status)
        db.automationLogDao().insert(
            AutomationLogEntity(
                id = UUID.randomUUID().toString(),
                automationId = automation.id,
                automationName = automation.name,
                status = status,
                summary = summary.take(800),
                providerLabel = providerLabel,
                durationMs = durationMs,
                executedAt = now
            )
        )
    }

    suspend fun clearConversations() {
        db.messageDao().clearAll()
        db.conversationDao().clearAll()
    }

    suspend fun clearLogs() {
        db.automationLogDao().clearAll()
    }

    suspend fun wipeAllLocalData() {
        db.messageDao().clearAll()
        db.conversationDao().clearAll()
        db.automationLogDao().clearAll()
        db.automationDao().clearAll()
        db.providerDao().clearAll()
        keyStore.wipeAll()
        preferences.resetDefaults()
    }

    fun getVaultStats(): VaultStats {
        val dbFile: File = context.getDatabasePath(AirdeckDatabase.DB_NAME)
        val size = if (dbFile.exists()) dbFile.length() else 0L
        return VaultStats(
            encryptedKeyCount = keyStore.keyCount(),
            databaseSizeBytes = size
        )
    }

    /**
     * Exports conversations, automations, and logs as JSON.
     * API keys are intentionally excluded so exports are always safe to back up.
     */
    suspend fun exportSafeJson(): String = withContext(Dispatchers.IO) {
        val root = JSONObject()
        root.put("app", "Airdeck")
        root.put("exportedAt", System.currentTimeMillis())
        root.put("note", "API keys are excluded for your security.")

        val convArray = JSONArray()
        val messagesByConv = db.messageDao().getAll().groupBy { it.conversationId }
        db.conversationDao().getAll().forEach { conv ->
            val convObj = JSONObject()
                .put("id", conv.id)
                .put("title", conv.title)
                .put("updatedAt", conv.updatedAt)
            val msgArray = JSONArray()
            messagesByConv[conv.id].orEmpty().forEach { msg ->
                msgArray.put(
                    JSONObject()
                        .put("role", msg.role)
                        .put("content", msg.content)
                        .put("provider", msg.providerLabel ?: "")
                        .put("createdAt", msg.createdAt)
                )
            }
            convObj.put("messages", msgArray)
            convArray.put(convObj)
        }
        root.put("conversations", convArray)

        val autoArray = JSONArray()
        db.automationDao().getAll().forEach { a ->
            autoArray.put(
                JSONObject()
                    .put("name", a.name)
                    .put("prompt", a.prompt)
                    .put("frequency", a.frequency)
                    .put("enabled", a.enabled)
                    .put("requireWifi", a.requireWifi)
                    .put("requireCharging", a.requireCharging)
                    .put("requireBatteryNotLow", a.requireBatteryNotLow)
            )
        }
        root.put("automations", autoArray)

        val logArray = JSONArray()
        db.automationLogDao().getAll().forEach { log ->
            logArray.put(
                JSONObject()
                    .put("automationName", log.automationName)
                    .put("status", log.status)
                    .put("summary", log.summary)
                    .put("providerLabel", log.providerLabel)
                    .put("durationMs", log.durationMs)
                    .put("executedAt", log.executedAt)
            )
        }
        root.put("logs", logArray)

        root.toString(2)
    }
}
