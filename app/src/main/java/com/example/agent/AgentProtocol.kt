package com.example.agent

import com.example.ai.AgentParser
import com.example.ai.TaskCommand
import org.json.JSONObject

sealed interface AgentDecision {
    val thought: String

    data class Tap(val id: Int, override val thought: String) : AgentDecision
    data class LongPress(val id: Int, override val thought: String) : AgentDecision
    data class TapXY(val x: Int, val y: Int, override val thought: String) : AgentDecision
    data class Type(val id: Int?, val text: String, val submit: Boolean, override val thought: String) : AgentDecision
    data class Scroll(val direction: String, override val thought: String) : AgentDecision
    data class Swipe(val x1: Int, val y1: Int, val x2: Int, val y2: Int, override val thought: String) : AgentDecision
    data class OpenApp(val app: String, override val thought: String) : AgentDecision
    data class OpenUrl(val url: String, override val thought: String) : AgentDecision
    data class GlobalNav(val key: String, override val thought: String) : AgentDecision
    data class Wait(val ms: Long, override val thought: String) : AgentDecision
    data class AskUser(val message: String, override val thought: String) : AgentDecision
    data class Done(val message: String, override val thought: String, val taskCommand: TaskCommand? = null) : AgentDecision
}

/**
 * General-purpose Observe -> Think -> Act protocol.
 * Zero hardcoded app scripts: the model reads the live UI tree and chooses actions dynamically.
 */
object AgentProtocol {

    private val FENCED_JSON_REGEX = Regex("```(?:json)?\\s*(\\{[\\s\\S]*?})\\s*```", RegexOption.IGNORE_CASE)

    fun buildAgentSystemPrompt(
        screenControlEnabled: Boolean,
        installedAppsSummary: String,
        tasksSummary: String,
        userCustomPrompt: String
    ): String {
        val controlMode = if (screenControlEnabled) {
            "LIVE SCREEN CONTROL: ENABLED. You see the real screen elements and act step-by-step."
        } else {
            "LIVE SCREEN CONTROL: OFF. You can open installed apps, open URLs, answer questions, " +
                "schedule background tasks, or return \"action\":\"ask_user\" telling the user to enable Screen Control for tapping/reading inside apps."
        }

        return buildString {
            appendLine("You are Airdeck, an autonomous Android screen-operating assistant.")
            appendLine(controlMode)
            appendLine("Analyze the user's goal and current screen state dynamically. React to what is actually on screen (popups, loading spinners, wrong page, search icons, lists, dialogs).")
            appendLine()
            appendLine("Reply with ONLY ONE compact JSON object per step (no markdown prose outside JSON):")
            appendLine("Available actions:")
            appendLine("- {\"thought\":\"...\",\"action\":\"open_app\",\"app\":\"exact app name\"}")
            appendLine("- {\"thought\":\"...\",\"action\":\"tap\",\"id\":12}")
            appendLine("- {\"thought\":\"...\",\"action\":\"long_press\",\"id\":12}")
            appendLine("- {\"thought\":\"...\",\"action\":\"tap_xy\",\"x\":540,\"y\":1200}")
            appendLine("- {\"thought\":\"...\",\"action\":\"type\",\"id\":5,\"text\":\"query\",\"submit\":true}")
            appendLine("- {\"thought\":\"...\",\"action\":\"scroll\",\"direction\":\"down|up|left|right\"}")
            appendLine("- {\"thought\":\"...\",\"action\":\"swipe\",\"x1\":540,\"y1\":1800,\"x2\":540,\"y2\":400}")
            appendLine("- {\"thought\":\"...\",\"action\":\"global\",\"key\":\"back|home|recents|notifications|quick_settings\"}")
            appendLine("- {\"thought\":\"...\",\"action\":\"open_url\",\"url\":\"https://...\"}")
            appendLine("- {\"thought\":\"...\",\"action\":\"wait\",\"ms\":1200}")
            appendLine("- {\"thought\":\"...\",\"action\":\"ask_user\",\"message\":\"clarifying question\"}")
            appendLine("- {\"thought\":\"...\",\"action\":\"done\",\"message\":\"concise final reply\"}")
            appendLine()
            appendLine("Rules:")
            appendLine("- Never assume fixed coordinates or app layouts; read [id] and labels from the live screen snapshot.")
            appendLine("- If the user asks a normal question (no phone action needed), reply immediately with \"action\":\"done\".")
            appendLine("- If critical info is missing (e.g. which friend to call), use \"action\":\"ask_user\".")
            appendLine("- If the previous action didn't change the screen, try a different element, scroll, go back, or ask the user.")
            appendLine("- If the user asks to create/edit/delete/run a scheduled background task, use \"action\":\"done\" and include ONE <airdeck_task>{...}</airdeck_task> inside \"message\".")
            appendLine("  Task ops: create (name,prompt,frequency:ONCE|HOURLY|EVERY_6_HOURS|DAILY|WEEKLY,runNow), edit (id,matchName,name,prompt,frequency,enabled), delete (matchName), run (matchName).")
            if (installedAppsSummary.isNotBlank()) {
                appendLine("Installed apps on this phone: $installedAppsSummary")
            }
            appendLine("Scheduled tasks: $tasksSummary")
            if (userCustomPrompt.isNotBlank() && !userCustomPrompt.contains("airdeck_action")) {
                appendLine("Notes: ${userCustomPrompt.take(240)}")
            }
        }.trimEnd()
    }

    fun parseDecision(rawOutput: String): AgentDecision {
        // First try decoding outer JSON directly so properly escaped <airdeck_task> inside "message" unescapes cleanly.
        tryParseDecisionJson(rawOutput, outerTask = null)?.let { return it }

        // Second pass: strip <airdeck_task> first (handles LLMs that forget to escape quotes inside the embedded tag).
        val parsedFallback = AgentParser.parse(rawOutput)
        if (parsedFallback.cleanText != rawOutput) {
            tryParseDecisionJson(parsedFallback.cleanText, outerTask = parsedFallback.taskCommand)?.let { return it }
        }

        // Plain-text reply from models that answer conversationally instead of JSON
        return AgentDecision.Done(
            message = parsedFallback.cleanText.ifBlank { "Done." },
            thought = "",
            taskCommand = parsedFallback.taskCommand
        )
    }

    private fun tryParseDecisionJson(source: String, outerTask: TaskCommand?): AgentDecision? {
        val jsonText = extractJsonObject(source.trim()) ?: return null
        return try {
            val obj = JSONObject(jsonText)
            val thought = obj.optString("thought").trim().take(200)
            val action = obj.optString("action").trim().lowercase()
            val fallbackTask = outerTask ?: AgentParser.parse(source).taskCommand
            when (action) {
                "tap", "click" -> {
                    val id = obj.optInt("id", -1)
                    if (id > 0) AgentDecision.Tap(id, thought)
                    else AgentDecision.AskUser("I couldn't identify which element to tap.", thought)
                }
                "long_press", "longpress" -> {
                    val id = obj.optInt("id", -1)
                    if (id > 0) AgentDecision.LongPress(id, thought)
                    else AgentDecision.AskUser("I couldn't identify which element to long-press.", thought)
                }
                "tap_xy" -> AgentDecision.TapXY(
                    x = obj.optInt("x", 0),
                    y = obj.optInt("y", 0),
                    thought = thought
                )
                "type", "input", "set_text" -> AgentDecision.Type(
                    id = if (obj.has("id") && !obj.isNull("id")) obj.optInt("id", -1).takeIf { it > 0 } else null,
                    text = obj.optString("text"),
                    submit = obj.optBoolean("submit", false),
                    thought = thought
                )
                "scroll" -> AgentDecision.Scroll(
                    direction = obj.optString("direction", "down").lowercase(),
                    thought = thought
                )
                "swipe" -> AgentDecision.Swipe(
                    x1 = obj.optInt("x1", 540),
                    y1 = obj.optInt("y1", 1600),
                    x2 = obj.optInt("x2", 540),
                    y2 = obj.optInt("y2", 500),
                    thought = thought
                )
                "open_app", "launch_app", "launch" -> {
                    val app = obj.optString("app").ifBlank { obj.optString("name") }.trim()
                    if (app.isNotBlank()) AgentDecision.OpenApp(app, thought)
                    else AgentDecision.AskUser("Which app would you like me to open?", thought)
                }
                "open_url", "url" -> {
                    val url = obj.optString("url").ifBlank { obj.optString("value") }.trim()
                    if (url.isNotBlank()) AgentDecision.OpenUrl(url, thought)
                    else AgentDecision.Done(source.trim().ifBlank { "Done." }, thought, fallbackTask)
                }
                "global", "nav", "press" -> AgentDecision.GlobalNav(
                    key = obj.optString("key").ifBlank { obj.optString("button") }.lowercase(),
                    thought = thought
                )
                "wait", "sleep" -> AgentDecision.Wait(
                    ms = obj.optLong("ms", 1000L).coerceIn(250L, 4000L),
                    thought = thought
                )
                "ask_user", "ask" -> AgentDecision.AskUser(
                    message = obj.optString("message").ifBlank { "What would you like me to do next?" },
                    thought = thought
                )
                "done", "finish", "reply", "answer" -> {
                    val rawMsg = obj.optString("message").ifBlank { thought }.ifBlank { "Done." }
                    val innerParsed = AgentParser.parse(rawMsg)
                    AgentDecision.Done(
                        message = innerParsed.cleanText.ifBlank { "Done." },
                        thought = thought,
                        taskCommand = innerParsed.taskCommand ?: fallbackTask
                    )
                }
                else -> {
                    val rawMsg = obj.optString("message").ifBlank { source }
                    val innerParsed = AgentParser.parse(rawMsg)
                    AgentDecision.Done(
                        message = innerParsed.cleanText.ifBlank { "Done." },
                        thought = thought,
                        taskCommand = innerParsed.taskCommand ?: fallbackTask
                    )
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun extractJsonObject(text: String): String? {
        val trimmed = text.trim()
        if (trimmed.startsWith("{") && trimmed.endsWith("}")) return trimmed
        FENCED_JSON_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }

        // Balanced-brace scan (string & escape aware) so nested objects inside thoughts/messages parse cleanly
        var searchFrom = 0
        while (searchFrom < trimmed.length) {
            val start = trimmed.indexOf('{', searchFrom)
            if (start < 0) break
            var depth = 0
            var inString = false
            var escaped = false
            var foundEnd = -1
            for (i in start until trimmed.length) {
                val c = trimmed[i]
                if (escaped) {
                    escaped = false
                    continue
                }
                if (c == '\\' && inString) {
                    escaped = true
                    continue
                }
                if (c == '"') {
                    inString = !inString
                    continue
                }
                if (!inString) {
                    if (c == '{') depth++
                    else if (c == '}') {
                        depth--
                        if (depth == 0) {
                            foundEnd = i
                            break
                        }
                    }
                }
            }
            if (foundEnd > start) {
                val candidate = trimmed.substring(start, foundEnd + 1)
                if (candidate.contains("\"action\"", ignoreCase = true) ||
                    candidate.contains("\"thought\"", ignoreCase = true)
                ) {
                    return candidate
                }
                searchFrom = foundEnd + 1
            } else {
                break
            }
        }
        return null
    }
}
