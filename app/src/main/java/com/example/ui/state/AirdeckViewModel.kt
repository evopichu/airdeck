package com.example.ui.state

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AirdeckApplication
import com.example.agent.AirdeckAccessibilityService
import com.example.ai.ModelFetchResult
import com.example.ai.TaskCommand
import com.example.automation.AutomationScheduler
import com.example.core.UserSettings
import com.example.data.db.AutomationEntity
import com.example.data.db.AutomationLogEntity
import com.example.data.db.ConversationEntity
import com.example.data.db.MessageEntity
import com.example.data.db.ProviderEntity
import com.example.data.models.ApiFormat
import com.example.data.models.PowerProfile
import com.example.data.models.ThemeMode
import com.example.data.models.ThemePalette
import com.example.data.repository.VaultStats
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

enum class AppDestination {
    COMMAND,
    SETTINGS
}

enum class RunPhase {
    IDLE,
    RUNNING,
    PAUSED,
    STEERING
}

data class LiveRunState(
    val phase: RunPhase = RunPhase.IDLE,
    val streamingText: String = "",
    val elapsedMs: Long = 0L,
    val activeProviderLabel: String = "",
    val errorMessage: String? = null
)

sealed interface ModelFetchState {
    data object Idle : ModelFetchState
    data object Loading : ModelFetchState
    data class Success(val models: List<String>, val latencyMs: Long) : ModelFetchState
    data class Error(val message: String) : ModelFetchState
}

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class AirdeckViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as AirdeckApplication).container
    private val repo = container.repository
    private val aiClient = container.aiClient
    private val screenAgent = container.screenAgentEngine

    val isScreenControlEnabled: StateFlow<Boolean> = AirdeckAccessibilityService.isConnected

    val settings: StateFlow<UserSettings> = repo.settings

    val providers: StateFlow<List<ProviderEntity>> = repo.providers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val conversations: StateFlow<List<ConversationEntity>> = repo.conversations
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val conversationCount: StateFlow<Int> = repo.conversationCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val messageCount: StateFlow<Int> = repo.messageCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val automations: StateFlow<List<AutomationEntity>> = repo.automations
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val automationCount: StateFlow<Int> = repo.automationCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val automationLogs: StateFlow<List<AutomationLogEntity>> = repo.automationLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val logCount: StateFlow<Int> = repo.logCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    private val _currentConversationId = MutableStateFlow<String?>(null)
    val currentConversationId: StateFlow<String?> = _currentConversationId.asStateFlow()

    val messages: StateFlow<List<MessageEntity>> = _currentConversationId
        .flatMapLatest { id ->
            if (id.isNullOrBlank()) flowOf(emptyList()) else repo.observeMessages(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _liveRun = MutableStateFlow(LiveRunState())
    val liveRun: StateFlow<LiveRunState> = _liveRun.asStateFlow()

    private val _modelFetchState = MutableStateFlow<ModelFetchState>(ModelFetchState.Idle)
    val modelFetchState: StateFlow<ModelFetchState> = _modelFetchState.asStateFlow()

    private val _vaultStats = MutableStateFlow(repo.getVaultStats())
    val vaultStats: StateFlow<VaultStats> = _vaultStats.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _speakEvent = MutableStateFlow<String?>(null)
    val speakEvent: StateFlow<String?> = _speakEvent.asStateFlow()

    private val _isVoiceListening = MutableStateFlow(false)
    val isVoiceListening: StateFlow<Boolean> = _isVoiceListening.asStateFlow()

    private val _wakeGlowPulse = MutableStateFlow(false)
    val wakeGlowPulse: StateFlow<Boolean> = _wakeGlowPulse.asStateFlow()

    private val _composerPrefill = MutableStateFlow<String?>(null)
    val composerPrefill: StateFlow<String?> = _composerPrefill.asStateFlow()

    private var runJob: Job? = null
    private var timerJob: Job? = null
    private var glowJob: Job? = null
    private var isPausedFlag = false
    private val pendingPausedBuffer = StringBuilder()

    init {
        viewModelScope.launch {
            repo.conversations.collect { list ->
                if (_currentConversationId.value == null && list.isNotEmpty()) {
                    _currentConversationId.value = list.first().id
                }
            }
        }
    }

    fun setVoiceListening(active: Boolean) {
        _isVoiceListening.value = active
    }

    fun triggerWakeGlow() {
        glowJob?.cancel()
        _wakeGlowPulse.value = true
        glowJob = viewModelScope.launch {
            delay(2800L)
            if (!_isVoiceListening.value) {
                _wakeGlowPulse.value = false
            }
        }
    }

    fun requestComposerPrefill(text: String) {
        _composerPrefill.value = text
    }

    fun consumeComposerPrefill() {
        _composerPrefill.value = null
    }

    fun consumeToast() {
        _toastMessage.value = null
    }

    fun consumeSpeakEvent() {
        _speakEvent.value = null
    }

    fun refreshVaultStats() {
        _vaultStats.value = repo.getVaultStats()
    }

    fun activeProvider(): ProviderEntity? {
        val list = providers.value
        if (list.isEmpty()) return null
        val id = settings.value.activeProviderId
        return list.find { it.id == id } ?: list.first()
    }

    fun getApiKey(providerId: String): String = repo.keyStore.getApiKey(providerId)

    fun maskedKeyFor(providerId: String): String = repo.keyStore.maskedPreview(providerId)

    fun hasKeyFor(providerId: String): Boolean = repo.keyStore.hasApiKey(providerId)

    fun selectConversation(id: String) {
        stopActiveRun()
        _currentConversationId.value = id
        _liveRun.value = LiveRunState()
    }

    fun startNewSession() {
        stopActiveRun()
        _currentConversationId.value = null
        _liveRun.value = LiveRunState()
    }

    fun deleteConversation(id: String) {
        viewModelScope.launch {
            if (_currentConversationId.value == id) {
                stopActiveRun()
                _currentConversationId.value = null
            }
            repo.deleteConversation(id)
            refreshVaultStats()
        }
    }

    fun sendCommand(rawInput: String) {
        val text = rawInput.trim()
        if (text.isEmpty()) return

        val provider = activeProvider()
        if (provider == null) {
            _liveRun.value = LiveRunState(
                errorMessage = "Connect a provider in Settings first."
            )
            return
        }

        val wasRunning = _liveRun.value.phase == RunPhase.RUNNING ||
            _liveRun.value.phase == RunPhase.PAUSED ||
            _liveRun.value.phase == RunPhase.STEERING
        if (wasRunning) {
            steerActiveRun(text, provider)
            return
        }

        viewModelScope.launch {
            val convId = ensureConversation(provider.id, text)
            repo.addMessage(
                MessageEntity(
                    id = UUID.randomUUID().toString(),
                    conversationId = convId,
                    role = "user",
                    content = text,
                    providerLabel = provider.modelId
                )
            )
            launchAgentRun(convId, goal = text, provider = provider, isSteering = false)
        }
    }

    private fun steerActiveRun(redirectInstruction: String, provider: ProviderEntity) {
        val partialSnapshot = _liveRun.value.streamingText.trim()
        cancelJobsOnly()
        isPausedFlag = false
        pendingPausedBuffer.clear()

        viewModelScope.launch {
            val convId = ensureConversation(provider.id, redirectInstruction)
            if (partialSnapshot.isNotBlank()) {
                repo.addMessage(
                    MessageEntity(
                        id = UUID.randomUUID().toString(),
                        conversationId = convId,
                        role = "assistant",
                        content = partialSnapshot,
                        providerLabel = "${provider.modelId} · redirected"
                    )
                )
            }
            repo.addMessage(
                MessageEntity(
                    id = UUID.randomUUID().toString(),
                    conversationId = convId,
                    role = "steer",
                    content = redirectInstruction,
                    providerLabel = "Redirect"
                )
            )
            launchAgentRun(convId, goal = redirectInstruction, provider = provider, isSteering = true)
        }
    }

    private fun buildTasksSummary(currentTasks: List<AutomationEntity>): String {
        if (currentTasks.isEmpty()) return "none"
        return currentTasks.take(12).joinToString("; ") { t ->
            "${t.id}|${t.name}|${t.frequency}|${if (t.enabled) "on" else "off"}"
        }
    }

    private fun launchAgentRun(
        convId: String,
        goal: String,
        provider: ProviderEntity,
        isSteering: Boolean
    ) {
        cancelJobsOnly()
        isPausedFlag = false
        pendingPausedBuffer.clear()
        val startTime = System.currentTimeMillis()
        val label = provider.modelId
        val power = settings.value.powerProfile
        val apiKey = repo.keyStore.getApiKey(provider.id)

        _liveRun.value = LiveRunState(
            phase = if (isSteering) RunPhase.STEERING else RunPhase.RUNNING,
            streamingText = "",
            elapsedMs = 0L,
            activeProviderLabel = if (isSteering) "Redirecting…" else "Analyzing screen…",
            errorMessage = null
        )

        timerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                if (!isPausedFlag) {
                    _liveRun.value = _liveRun.value.copy(
                        elapsedMs = System.currentTimeMillis() - startTime
                    )
                }
            }
        }

        runJob = viewModelScope.launch {
            try {
                val recentContext = repo.getMessages(convId)
                    .filterNot { it.providerLabel?.endsWith("· error") == true }
                    .dropLast(1)
                    .takeLast(6)
                    .joinToString("\n") { msg ->
                        val who = when (msg.role) {
                            "assistant" -> "Assistant"
                            "steer" -> "Redirect"
                            else -> "User"
                        }
                        "$who: ${msg.content.take(260)}"
                    }

                val result = screenAgent.runGoal(
                    context = getApplication(),
                    provider = provider,
                    apiKey = apiKey,
                    goal = goal,
                    recentConversation = recentContext,
                    tasksSummary = buildTasksSummary(automations.value),
                    userCustomPrompt = settings.value.systemPrompt,
                    maxTokensCap = power.maxTokensCap,
                    perStepTimeoutSec = power.timeoutSeconds.coerceAtMost(35L),
                    isPaused = { isPausedFlag },
                    onProgress = { _, _, status, liveLog ->
                        _liveRun.value = _liveRun.value.copy(
                            phase = if (isPausedFlag) RunPhase.PAUSED else RunPhase.RUNNING,
                            activeProviderLabel = status,
                            streamingText = liveLog
                        )
                    }
                )

                val taskNote = result.taskCommand?.let { cmd ->
                    executeAiTaskCommand(cmd, provider)
                }

                val displayContent = buildString {
                    append(result.finalMessage)
                    if (!taskNote.isNullOrBlank()) {
                        if (isNotEmpty()) append("\n\n")
                        append(taskNote)
                    }
                    if (result.traceSummary.isNotBlank() && result.stepsTaken > 1) {
                        if (isNotEmpty()) append("\n\n")
                        append("Steps:\n")
                        append(result.traceSummary)
                    }
                }.ifBlank { "Done." }

                repo.addMessage(
                    MessageEntity(
                        id = UUID.randomUUID().toString(),
                        conversationId = convId,
                        role = "assistant",
                        content = displayContent,
                        actionType = if (result.needsScreenControl) "enable_screen_control" else null,
                        actionLabel = if (result.needsScreenControl) "Enable Screen Control" else null,
                        actionValue = if (result.needsScreenControl) "accessibility" else null,
                        providerLabel = when {
                            taskNote != null -> "$label · task"
                            result.stepsTaken > 1 -> "$label · ${result.stepsTaken} steps"
                            else -> label
                        },
                        latencyMs = result.totalLatencyMs
                    )
                )
                repo.updateProviderHealth(provider.id, result.totalLatencyMs, "OK")
                if (settings.value.speakReplies) {
                    _speakEvent.value = result.finalMessage
                }
                refreshVaultStats()
                cancelJobsOnly()
                _liveRun.value = LiveRunState()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                cancelJobsOnly()
                val elapsed = System.currentTimeMillis() - startTime
                val msg = e.localizedMessage?.takeIf { it.isNotBlank() } ?: "Request failed."
                repo.updateProviderHealth(provider.id, null, "ERROR")
                repo.addMessage(
                    MessageEntity(
                        id = UUID.randomUUID().toString(),
                        conversationId = convId,
                        role = "assistant",
                        content = "Could not get a reply from ${provider.modelId}: $msg",
                        providerLabel = "${provider.modelId} · error",
                        latencyMs = elapsed
                    )
                )
                refreshVaultStats()
                _liveRun.value = LiveRunState(errorMessage = null)
            }
        }
    }

    private suspend fun executeAiTaskCommand(cmd: TaskCommand, provider: ProviderEntity): String {
        val ctx = getApplication<Application>().applicationContext
        return when (cmd) {
            is TaskCommand.Create -> {
                val entity = AutomationEntity(
                    id = UUID.randomUUID().toString(),
                    name = cmd.name,
                    prompt = cmd.prompt,
                    providerId = provider.id,
                    frequency = cmd.frequency.name,
                    enabled = true,
                    requireWifi = cmd.requireWifi,
                    requireCharging = cmd.requireCharging,
                    requireBatteryNotLow = cmd.requireBatteryNotLow,
                    notifyOnFinish = cmd.notifyOnFinish
                )
                repo.saveAutomation(entity)
                if (cmd.runImmediately) {
                    AutomationScheduler.runNow(ctx, entity)
                    _toastMessage.value = "Running task: ${entity.name}"
                    "Task created & running now · ${entity.name}"
                } else {
                    AutomationScheduler.sync(ctx, entity)
                    _toastMessage.value = "Scheduled: ${entity.name}"
                    "Task scheduled · ${entity.name} (${cmd.frequency.displayName})"
                }
            }
            is TaskCommand.Edit -> {
                val all = automations.value
                val target = cmd.matchId?.let { id -> all.find { it.id == id } }
                    ?: cmd.matchName?.let { name ->
                        all.find { it.name.equals(name, ignoreCase = true) }
                            ?: all.find { it.name.contains(name, ignoreCase = true) }
                    }
                    ?: return "Could not find a matching task to edit."
                val updated = target.copy(
                    name = cmd.name ?: target.name,
                    prompt = cmd.prompt ?: target.prompt,
                    frequency = cmd.frequency?.name ?: target.frequency,
                    enabled = cmd.enabled ?: target.enabled,
                    requireWifi = cmd.requireWifi ?: target.requireWifi,
                    requireCharging = cmd.requireCharging ?: target.requireCharging,
                    requireBatteryNotLow = cmd.requireBatteryNotLow ?: target.requireBatteryNotLow,
                    notifyOnFinish = cmd.notifyOnFinish ?: target.notifyOnFinish
                )
                repo.saveAutomation(updated)
                AutomationScheduler.sync(ctx, updated)
                _toastMessage.value = "Updated: ${updated.name}"
                "Task updated · ${updated.name}"
            }
            is TaskCommand.Delete -> {
                val all = automations.value
                val target = cmd.matchId?.let { id -> all.find { it.id == id } }
                    ?: cmd.matchName?.let { name ->
                        all.find { it.name.equals(name, ignoreCase = true) }
                            ?: all.find { it.name.contains(name, ignoreCase = true) }
                    }
                    ?: return "Could not find a matching task to remove."
                AutomationScheduler.cancel(ctx, target.id)
                repo.deleteAutomation(target.id)
                _toastMessage.value = "Removed: ${target.name}"
                "Task removed · ${target.name}"
            }
            is TaskCommand.Run -> {
                val all = automations.value
                val target = cmd.matchId?.let { id -> all.find { it.id == id } }
                    ?: cmd.matchName?.let { name ->
                        all.find { it.name.equals(name, ignoreCase = true) }
                            ?: all.find { it.name.contains(name, ignoreCase = true) }
                    }
                    ?: return "Could not find a matching task to run."
                AutomationScheduler.runNow(ctx, target)
                _toastMessage.value = "Running: ${target.name}"
                "Task started · ${target.name}"
            }
        }
    }

    fun togglePauseRun() {
        val current = _liveRun.value.phase
        if (current != RunPhase.RUNNING && current != RunPhase.PAUSED && current != RunPhase.STEERING) return
        if (!isPausedFlag) {
            isPausedFlag = true
            _liveRun.value = _liveRun.value.copy(phase = RunPhase.PAUSED)
        } else {
            isPausedFlag = false
            val flushed = _liveRun.value.streamingText + pendingPausedBuffer.toString()
            pendingPausedBuffer.clear()
            _liveRun.value = _liveRun.value.copy(
                phase = RunPhase.RUNNING,
                streamingText = flushed
            )
        }
    }

    fun stopActiveRun() {
        val partial = _liveRun.value.streamingText.trim()
        val convId = _currentConversationId.value
        val providerLabel = _liveRun.value.activeProviderLabel
        val elapsed = _liveRun.value.elapsedMs
        cancelJobsOnly()
        isPausedFlag = false
        pendingPausedBuffer.clear()
        _liveRun.value = LiveRunState()

        if (partial.isNotBlank() && !convId.isNullOrBlank()) {
            viewModelScope.launch {
                repo.addMessage(
                    MessageEntity(
                        id = UUID.randomUUID().toString(),
                        conversationId = convId,
                        role = "assistant",
                        content = partial,
                        providerLabel = "$providerLabel · stopped",
                        latencyMs = elapsed
                    )
                )
            }
        }
    }

    fun dismissRunError() {
        _liveRun.value = _liveRun.value.copy(errorMessage = null)
    }

    private suspend fun ensureConversation(providerId: String, firstPrompt: String): String {
        val existing = _currentConversationId.value
        if (!existing.isNullOrBlank()) return existing
        val created = repo.createConversation(
            providerId = providerId,
            title = firstPrompt.lineSequence().firstOrNull()?.take(48)?.trim().orEmpty().ifBlank { "Session" }
        )
        _currentConversationId.value = created.id
        return created.id
    }

    private fun cancelJobsOnly() {
        runJob?.cancel()
        runJob = null
        timerJob?.cancel()
        timerJob = null
    }

    // ---- Auto-Fetch Models & Providers ----
    fun fetchModels(baseUrl: String, apiKeyInput: String, apiFormat: ApiFormat, fallbackProviderId: String? = null) {
        viewModelScope.launch {
            _modelFetchState.value = ModelFetchState.Loading
            val key = apiKeyInput.trim().ifBlank {
                fallbackProviderId?.let { repo.keyStore.getApiKey(it) }.orEmpty()
            }
            when (val res = aiClient.fetchModels(baseUrl, key, apiFormat)) {
                is ModelFetchResult.Success -> {
                    _modelFetchState.value = ModelFetchState.Success(res.models, res.latencyMs)
                    _toastMessage.value = "Found ${res.models.size} models"
                }
                is ModelFetchResult.Error -> {
                    _modelFetchState.value = ModelFetchState.Error(res.message)
                }
            }
        }
    }

    fun clearModelFetchState() {
        _modelFetchState.value = ModelFetchState.Idle
    }

    fun saveProvider(entity: ProviderEntity, newApiKey: String?, setAsActive: Boolean = true) {
        viewModelScope.launch {
            repo.saveProvider(entity, newApiKey)
            if (setAsActive) {
                repo.setActiveProvider(entity.id)
            }
            refreshVaultStats()
            _toastMessage.value = "Saved ${entity.modelId}"
        }
    }

    fun setActiveProvider(id: String) {
        repo.setActiveProvider(id)
    }

    fun deleteProvider(id: String) {
        viewModelScope.launch {
            repo.deleteProvider(id)
            refreshVaultStats()
            _toastMessage.value = "Provider removed"
        }
    }

    // ---- Automations ----
    fun saveAutomation(context: Context, entity: AutomationEntity) {
        viewModelScope.launch {
            repo.saveAutomation(entity)
            AutomationScheduler.sync(context.applicationContext, entity)
            refreshVaultStats()
            _toastMessage.value = if (entity.enabled) "Saved ${entity.name}" else "Paused ${entity.name}"
        }
    }

    fun toggleAutomation(context: Context, entity: AutomationEntity, enabled: Boolean) {
        saveAutomation(context, entity.copy(enabled = enabled))
    }

    fun runAutomationNow(context: Context, entity: AutomationEntity) {
        AutomationScheduler.runNow(context.applicationContext, entity)
        _toastMessage.value = "Running ${entity.name}"
    }

    fun deleteAutomation(context: Context, id: String) {
        viewModelScope.launch {
            AutomationScheduler.cancel(context.applicationContext, id)
            repo.deleteAutomation(id)
            refreshVaultStats()
            _toastMessage.value = "Task deleted"
        }
    }

    // ---- Appearance, Voice, Power & Vault ----
    fun setPalette(palette: ThemePalette) = repo.preferences.update { it.copy(themePalette = palette) }
    fun setThemeMode(mode: ThemeMode) = repo.preferences.update { it.copy(themeMode = mode) }
    fun setAmoled(enabled: Boolean) = repo.preferences.update { it.copy(amoledTrueBlack = enabled) }
    fun setDynamicColor(enabled: Boolean) = repo.preferences.update { it.copy(dynamicColor = enabled) }
    fun setReduceMotion(enabled: Boolean) = repo.preferences.update { it.copy(reduceMotion = enabled) }
    fun setPowerProfile(profile: PowerProfile) = repo.preferences.update { it.copy(powerProfile = profile) }
    fun setHeyAirdeckEnabled(enabled: Boolean) = repo.preferences.update { it.copy(heyAirdeckEnabled = enabled) }
    fun setSpeakReplies(enabled: Boolean) = repo.preferences.update { it.copy(speakReplies = enabled) }
    fun setNotificationsEnabled(enabled: Boolean) = repo.preferences.update { it.copy(notificationsEnabled = enabled) }

    fun clearConversations() {
        viewModelScope.launch {
            stopActiveRun()
            _currentConversationId.value = null
            repo.clearConversations()
            refreshVaultStats()
            _toastMessage.value = "History cleared"
        }
    }

    fun clearLogs() {
        viewModelScope.launch {
            repo.clearLogs()
            refreshVaultStats()
            _toastMessage.value = "Run logs cleared"
        }
    }

    fun wipeAllData(context: Context) {
        viewModelScope.launch {
            stopActiveRun()
            AutomationScheduler.cancelAll(context.applicationContext)
            _currentConversationId.value = null
            repo.wipeAllLocalData()
            refreshVaultStats()
            _toastMessage.value = "All local data wiped"
        }
    }

    fun exportJsonToUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            try {
                val json = repo.exportSafeJson()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("Unable to open file.")
                }
                _toastMessage.value = "Exported (keys excluded)"
            } catch (e: Exception) {
                _toastMessage.value = e.localizedMessage ?: "Export failed"
            }
        }
    }

    override fun onCleared() {
        cancelJobsOnly()
        super.onCleared()
    }

    class Factory(private val application: Application) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AirdeckViewModel(application) as T
        }
    }
}
