package com.example.agent

import android.content.Context
import com.example.ai.AiClient
import com.example.ai.TaskCommand
import com.example.core.DeviceActions
import com.example.data.db.ProviderEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

data class AgentRunResult(
    val finalMessage: String,
    val stepsTaken: Int,
    val totalLatencyMs: Long,
    val needsScreenControl: Boolean = false,
    val taskCommand: TaskCommand? = null,
    val traceSummary: String = ""
)

/**
 * Autonomous Observe -> Think -> Act loop driven strictly by live screen state
 * and the user's configured AI model. No app-specific hardcoded scripts.
 */
class ScreenAgentEngine(private val aiClient: AiClient) {

    suspend fun runGoal(
        context: Context,
        provider: ProviderEntity,
        apiKey: String,
        goal: String,
        recentConversation: String,
        tasksSummary: String,
        userCustomPrompt: String,
        maxTokensCap: Int,
        perStepTimeoutSec: Long,
        maxSteps: Int = 14,
        isPaused: () -> Boolean,
        onProgress: (step: Int, maxSteps: Int, status: String, liveLog: String) -> Unit
    ): AgentRunResult {
        val startedAt = System.currentTimeMillis()
        val installedApps = DeviceActions.listInstalledAppNames(context)
        val installedSummary = installedApps.take(55).joinToString(", ")
        val historyLines = mutableListOf<String>()
        val traceLines = mutableListOf<String>()
        var lastScreenHash = ""
        var lastActionSignature = ""
        var stuckRepeats = 0

        // Respect explicit time bounds like "stop after 5 minutes" dynamically
        val deadlineMs = parseDurationDeadlineMs(goal)?.let { startedAt + it }
        val effectiveMaxSteps = if (deadlineMs != null || goal.contains("until i stop", ignoreCase = true)) {
            36
        } else {
            maxSteps
        }

        for (step in 1..effectiveMaxSteps) {
            if (deadlineMs != null && System.currentTimeMillis() >= deadlineMs) {
                return AgentRunResult(
                    finalMessage = "Stopped as requested after reaching the time limit.",
                    stepsTaken = step - 1,
                    totalLatencyMs = System.currentTimeMillis() - startedAt,
                    traceSummary = traceLines.joinToString("\n")
                )
            }

            while (isPaused()) {
                delay(250L)
            }

            val service = AirdeckAccessibilityService.instance()
            val screenEnabled = service != null
            val snapshot = if (service != null) {
                withContext(Dispatchers.Main) { service.captureScreen() }
            } else {
                ScreenSnapshot(
                    packageName = "unavailable",
                    width = 0,
                    height = 0,
                    summaryText = "Screen reading unavailable (Screen Control is off in Settings).",
                    elementCount = 0
                )
            }

            val stepStatus = if (step == 1) {
                "Analyzing situation…"
            } else {
                "Step $step · Checking ${shortAppName(snapshot.packageName)}…"
            }
            onProgress(step, effectiveMaxSteps, stepStatus, traceLines.joinToString("\n"))

            val systemPrompt = AgentProtocol.buildAgentSystemPrompt(
                screenControlEnabled = screenEnabled,
                installedAppsSummary = if (step == 1) installedSummary else "",
                tasksSummary = tasksSummary,
                userCustomPrompt = userCustomPrompt
            )

            val userPrompt = buildString {
                appendLine("Goal: $goal")
                if (step == 1 && recentConversation.isNotBlank()) {
                    appendLine("Recent context:\n$recentConversation")
                }
                appendLine("Step: $step / $effectiveMaxSteps")
                if (historyLines.isNotEmpty()) {
                    appendLine("Actions so far:")
                    historyLines.takeLast(8).forEach { appendLine("- $it") }
                }
                if (stuckRepeats >= 1) {
                    appendLine("Notice: Screen did not change after your previous action. Re-evaluate the screen and try a different element, scroll, go back, or ask the user.")
                }
                appendLine()
                appendLine("Current live screen:")
                append(snapshot.summaryText)
            }

            val (rawReply, _) = aiClient.completeOnce(
                provider = provider,
                apiKey = apiKey,
                systemPrompt = systemPrompt,
                prompt = userPrompt,
                maxTokensCap = maxTokensCap.coerceIn(256, 1280),
                timeoutSeconds = perStepTimeoutSec.coerceIn(18L, 35L)
            )

            val decision = AgentProtocol.parseDecision(rawReply)
            val thoughtNote = decision.thought.takeIf { it.isNotBlank() }?.let { " — $it" }.orEmpty()

            when (decision) {
                is AgentDecision.Done -> {
                    return AgentRunResult(
                        finalMessage = decision.message,
                        stepsTaken = step,
                        totalLatencyMs = System.currentTimeMillis() - startedAt,
                        taskCommand = decision.taskCommand,
                        traceSummary = traceLines.joinToString("\n")
                    )
                }
                is AgentDecision.AskUser -> {
                    return AgentRunResult(
                        finalMessage = decision.message,
                        stepsTaken = step,
                        totalLatencyMs = System.currentTimeMillis() - startedAt,
                        traceSummary = traceLines.joinToString("\n")
                    )
                }
                is AgentDecision.OpenApp -> {
                    val outcome = withContext(Dispatchers.Main) {
                        DeviceActions.launchInstalledApp(context, decision.app)
                    }
                    val note = "Opened app \"${decision.app}\": ${outcome.message}"
                    historyLines.add(note)
                    traceLines.add("$step. ${outcome.message}$thoughtNote")
                    onProgress(step, effectiveMaxSteps, outcome.message, traceLines.joinToString("\n"))

                    if (!screenEnabled) {
                        return AgentRunResult(
                            finalMessage = if (outcome.success) {
                                "${outcome.message} Turn on Screen Control so I can see and interact inside apps automatically."
                            } else {
                                outcome.message
                            },
                            stepsTaken = step,
                            totalLatencyMs = System.currentTimeMillis() - startedAt,
                            needsScreenControl = outcome.success && looksMultiStep(goal),
                            traceSummary = traceLines.joinToString("\n")
                        )
                    }
                    delay(1200L)
                }
                is AgentDecision.OpenUrl -> {
                    val outcome = withContext(Dispatchers.Main) {
                        DeviceActions.openWebUrl(context, decision.url)
                    }
                    historyLines.add("open_url(${decision.url}): ${outcome.message}")
                    traceLines.add("$step. ${outcome.message}$thoughtNote")
                    onProgress(step, effectiveMaxSteps, outcome.message, traceLines.joinToString("\n"))
                    if (!screenEnabled) {
                        return AgentRunResult(
                            finalMessage = outcome.message,
                            stepsTaken = step,
                            totalLatencyMs = System.currentTimeMillis() - startedAt,
                            traceSummary = traceLines.joinToString("\n")
                        )
                    }
                    delay(1200L)
                }
                is AgentDecision.Wait -> {
                    traceLines.add("$step. Waiting ${decision.ms}ms$thoughtNote")
                    onProgress(step, effectiveMaxSteps, "Waiting for screen…", traceLines.joinToString("\n"))
                    historyLines.add("waited ${decision.ms}ms")
                    delay(decision.ms)
                }
                is AgentDecision.Tap,
                is AgentDecision.LongPress,
                is AgentDecision.TapXY,
                is AgentDecision.Type,
                is AgentDecision.Scroll,
                is AgentDecision.Swipe,
                is AgentDecision.GlobalNav -> {
                    if (service == null) {
                        return AgentRunResult(
                            finalMessage = "To read the screen and react step-by-step, turn on Screen Control in Settings (or tap Enable below).",
                            stepsTaken = step,
                            totalLatencyMs = System.currentTimeMillis() - startedAt,
                            needsScreenControl = true,
                            traceSummary = traceLines.joinToString("\n")
                        )
                    }

                    val (ok, actionSummary) = withContext(Dispatchers.Main) {
                        when (decision) {
                            is AgentDecision.Tap -> service.tapNode(decision.id)
                            is AgentDecision.LongPress -> service.longPressNode(decision.id)
                            is AgentDecision.TapXY -> service.tapCoords(decision.x, decision.y)
                            is AgentDecision.Type -> service.typeText(decision.id, decision.text, decision.submit)
                            is AgentDecision.Scroll -> service.scroll(decision.direction)
                            is AgentDecision.Swipe -> service.swipe(decision.x1, decision.y1, decision.x2, decision.y2)
                            is AgentDecision.GlobalNav -> service.performGlobal(decision.key)
                        }
                    }

                    val screenHash = snapshot.summaryText.hashCode().toString()
                    val sig = "$screenHash|$actionSummary"
                    if (screenHash == lastScreenHash || sig == lastActionSignature) {
                        stuckRepeats++
                    } else {
                        stuckRepeats = 0
                    }
                    lastScreenHash = screenHash
                    lastActionSignature = sig

                    historyLines.add(if (ok) actionSummary else "Failed: $actionSummary")
                    traceLines.add("$step. $actionSummary$thoughtNote")
                    onProgress(step, effectiveMaxSteps, "Step $step · $actionSummary", traceLines.joinToString("\n"))

                    delay(if (decision is AgentDecision.Type && decision.submit) 1300L else 850L)
                }
            }
        }

        return AgentRunResult(
            finalMessage = "Paused after $effectiveMaxSteps steps. Tell me if you want me to continue or adjust.",
            stepsTaken = effectiveMaxSteps,
            totalLatencyMs = System.currentTimeMillis() - startedAt,
            traceSummary = traceLines.joinToString("\n")
        )
    }

    internal fun parseDurationDeadlineMs(goal: String): Long? {
        val m = Regex("(?:after|for|in)\\s+(\\d+)\\s*(s|sec|secs|second|seconds|m|min|mins|minute|minutes)\\b", RegexOption.IGNORE_CASE)
            .find(goal) ?: return null
        val amount = m.groupValues[1].toLongOrNull() ?: return null
        val unit = m.groupValues[2].lowercase()
        val ms = if (unit.startsWith("m")) amount * 60_000L else amount * 1_000L
        return ms.coerceIn(5_000L, 15 * 60_000L)
    }

    private fun looksMultiStep(goal: String): Boolean {
        val lower = goal.lowercase()
        return lower.contains(" and ") || lower.contains(" then ") ||
            lower.contains("search") || lower.contains("play") ||
            lower.contains("tap") || lower.contains("click") ||
            lower.contains("scroll") || lower.contains("close")
    }

    private fun shortAppName(pkg: String): String {
        val tail = pkg.substringAfterLast('.')
        return tail.ifBlank { pkg }
    }
}
