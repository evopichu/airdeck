package com.example.ai

import com.example.data.models.AutomationFrequency
import org.json.JSONObject

sealed interface TaskCommand {
    data class Create(
        val name: String,
        val prompt: String,
        val frequency: AutomationFrequency,
        val runImmediately: Boolean = false,
        val requireWifi: Boolean = false,
        val requireCharging: Boolean = false,
        val requireBatteryNotLow: Boolean = true,
        val notifyOnFinish: Boolean = false
    ) : TaskCommand

    data class Edit(
        val matchId: String?,
        val matchName: String?,
        val name: String?,
        val prompt: String?,
        val frequency: AutomationFrequency?,
        val enabled: Boolean?,
        val requireWifi: Boolean?,
        val requireCharging: Boolean?,
        val requireBatteryNotLow: Boolean?,
        val notifyOnFinish: Boolean?
    ) : TaskCommand

    data class Delete(
        val matchId: String?,
        val matchName: String?
    ) : TaskCommand

    data class Run(
        val matchId: String?,
        val matchName: String?
    ) : TaskCommand
}

data class ParsedAgentResponse(
    val cleanText: String,
    val actionType: String? = null,
    val actionLabel: String? = null,
    val actionValue: String? = null,
    val taskCommand: TaskCommand? = null
)

/**
 * Resilient parser for AI task commands (create, edit, delete, run) and safe device actions.
 * Accepts <airdeck_task> tags and tolerates slight key/casing variations from any LLM provider.
 */
object AgentParser {

    private val ACTION_REGEX = Regex(
        pattern = "<airdeck_action>\\s*(\\{.*?})\\s*</airdeck_action>",
        options = setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )
    private val TASK_TAG_REGEX = Regex(
        pattern = "<airdeck_task>\\s*(\\{.*?})\\s*</airdeck_task>",
        options = setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )
    private val FENCED_TASK_REGEX = Regex(
        pattern = "```(?:json|airdeck_task)?\\s*(\\{\\s*\"(?:op|action)\"\\s*:[^`]*})\\s*```",
        options = setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )
    private val ALLOWED_DEVICE_ACTIONS = setOf(
        "open_app", "open_url", "web_search", "youtube_search",
        "play_media", "maps_search", "alarm", "timer", "dial", "share"
    )

    fun parse(rawText: String): ParsedAgentResponse {
        var cleaned = rawText
        var taskCmd: TaskCommand? = null
        var actionType: String? = null
        var actionLabel: String? = null
        var actionValue: String? = null

        TASK_TAG_REGEX.find(cleaned)?.let { match ->
            cleaned = cleaned.replace(match.value, "")
            taskCmd = parseTaskCommand(match.groupValues[1])
        }

        if (taskCmd == null) {
            FENCED_TASK_REGEX.find(cleaned)?.let { match ->
                val candidate = parseTaskCommand(match.groupValues[1])
                if (candidate != null) {
                    cleaned = cleaned.replace(match.value, "")
                    taskCmd = candidate
                }
            }
        }

        ACTION_REGEX.find(cleaned)?.let { match ->
            cleaned = cleaned.replace(match.value, "")
            try {
                val json = JSONObject(match.groupValues[1])
                val type = json.optString("type").trim().lowercase()
                val label = json.optString("label").trim().take(36)
                val value = json.optString("value").trim().take(500)
                if (type in ALLOWED_DEVICE_ACTIONS && value.isNotBlank()) {
                    actionType = type
                    actionLabel = label.ifBlank { defaultLabelFor(type) }
                    actionValue = value
                }
            } catch (_: Exception) {
            }
        }

        return ParsedAgentResponse(
            cleanText = cleaned.trim(),
            actionType = actionType,
            actionLabel = actionLabel,
            actionValue = actionValue,
            taskCommand = taskCmd
        )
    }

    private fun parseTaskCommand(rawJson: String): TaskCommand? {
        return try {
            val obj = JSONObject(rawJson.trim())
            val op = obj.optString("op").ifBlank { obj.optString("action") }.trim().lowercase()
            when (op) {
                "create", "add", "new", "schedule" -> {
                    val name = obj.optString("name")
                        .ifBlank { obj.optString("title") }
                        .trim()
                        .take(60)
                    val prompt = obj.optString("prompt")
                        .ifBlank { obj.optString("instruction") }
                        .ifBlank { obj.optString("task") }
                        .trim()
                        .take(1000)
                    if (name.isBlank() && prompt.isBlank()) return null
                    val freq = parseFrequency(
                        obj.optString("frequency")
                            .ifBlank { obj.optString("schedule") }
                            .ifBlank { obj.optString("interval") }
                    ) ?: AutomationFrequency.DAILY
                    val runNow = obj.optBoolean("runNow", false) ||
                        obj.optBoolean("runImmediately", false) ||
                        freq == AutomationFrequency.ONCE
                    TaskCommand.Create(
                        name = name.ifBlank { prompt.take(36) },
                        prompt = prompt.ifBlank { name },
                        frequency = freq,
                        runImmediately = runNow,
                        requireWifi = obj.optBoolean("requireWifi", false),
                        requireCharging = obj.optBoolean("requireCharging", false),
                        requireBatteryNotLow = obj.optBoolean("requireBatteryNotLow", true),
                        notifyOnFinish = obj.optBoolean("notifyOnFinish", false)
                    )
                }
                "edit", "update", "modify", "change" -> {
                    val id = obj.optString("id").takeIf { it.isNotBlank() }
                    val matchName = obj.optString("matchName")
                        .ifBlank { obj.optString("target") }
                        .ifBlank { obj.optString("oldName") }
                        .takeIf { it.isNotBlank() }
                    if (id == null && matchName == null) return null
                    val rawFreq = obj.optString("frequency")
                        .ifBlank { obj.optString("schedule") }
                    TaskCommand.Edit(
                        matchId = id,
                        matchName = matchName,
                        name = obj.optString("name").ifBlank { obj.optString("title") }.takeIf { it.isNotBlank() }?.take(60),
                        prompt = obj.optString("prompt").ifBlank { obj.optString("instruction") }.takeIf { it.isNotBlank() }?.take(1000),
                        frequency = rawFreq.takeIf { it.isNotBlank() }?.let { parseFrequency(it) },
                        enabled = if (obj.has("enabled")) obj.optBoolean("enabled") else null,
                        requireWifi = if (obj.has("requireWifi")) obj.optBoolean("requireWifi") else null,
                        requireCharging = if (obj.has("requireCharging")) obj.optBoolean("requireCharging") else null,
                        requireBatteryNotLow = if (obj.has("requireBatteryNotLow")) obj.optBoolean("requireBatteryNotLow") else null,
                        notifyOnFinish = if (obj.has("notifyOnFinish")) obj.optBoolean("notifyOnFinish") else null
                    )
                }
                "delete", "remove", "cancel" -> {
                    val id = obj.optString("id").takeIf { it.isNotBlank() }
                    val matchName = obj.optString("matchName")
                        .ifBlank { obj.optString("name") }
                        .ifBlank { obj.optString("title") }
                        .takeIf { it.isNotBlank() }
                    if (id == null && matchName == null) return null
                    TaskCommand.Delete(matchId = id, matchName = matchName)
                }
                "run", "execute", "start" -> {
                    val id = obj.optString("id").takeIf { it.isNotBlank() }
                    val matchName = obj.optString("matchName")
                        .ifBlank { obj.optString("name") }
                        .ifBlank { obj.optString("title") }
                        .takeIf { it.isNotBlank() }
                    if (id == null && matchName == null) return null
                    TaskCommand.Run(matchId = id, matchName = matchName)
                }
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun parseFrequency(raw: String): AutomationFrequency? {
        val norm = raw.trim().uppercase()
        return when {
            norm.contains("ONCE") || norm.contains("ONE_TIME") || norm == "ONE" || norm.contains("NOW") -> AutomationFrequency.ONCE
            norm.contains("6") || norm.contains("SIX") -> AutomationFrequency.EVERY_6_HOURS
            norm.contains("HOUR") -> AutomationFrequency.HOURLY
            norm.contains("WEEK") -> AutomationFrequency.WEEKLY
            norm.contains("DAY") || norm.contains("DAILY") -> AutomationFrequency.DAILY
            else -> null
        }
    }

    private fun defaultLabelFor(type: String): String = when (type) {
        "open_app" -> "Open app"
        "open_url" -> "Open link"
        "web_search" -> "Search web"
        "youtube_search" -> "Open YouTube"
        "play_media" -> "Play media"
        "maps_search" -> "Open Maps"
        "alarm" -> "Set alarm"
        "timer" -> "Set timer"
        "dial" -> "Open dialer"
        "share" -> "Share"
        else -> "Open"
    }
}
