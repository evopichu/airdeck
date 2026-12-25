package com.example.automation

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.AirdeckApplication
import com.example.R

class AutomationWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val id = inputData.getString(KEY_AUTOMATION_ID) ?: return Result.failure()
        val app = applicationContext as? AirdeckApplication ?: return Result.failure()
        val repository = app.container.repository
        val task = repository.getAutomation(id) ?: return Result.success()

        val startTime = System.currentTimeMillis()
        val selectedProvider = repository.getProvider(task.providerId)
            ?: repository.getAllProviders().firstOrNull()

        if (selectedProvider == null) {
            repository.recordAutomationRun(
                automation = task,
                status = "SKIPPED",
                summary = "Add an AI provider first to execute this automation.",
                providerLabel = "Unassigned",
                durationMs = System.currentTimeMillis() - startTime
            )
            return Result.success()
        }

        val token = repository.keyStore.getApiKey(selectedProvider.id)
        val profile = repository.settings.value.powerProfile

        return try {
            val (reply, elapsed) = app.container.aiClient.completeOnce(
                provider = selectedProvider,
                apiKey = token,
                systemPrompt = "Return a brief, clear result for this scheduled task.",
                prompt = task.prompt,
                maxTokensCap = profile.maxTokensCap,
                timeoutSeconds = profile.timeoutSeconds
            )
            val cleanReply = reply.trim()
            repository.recordAutomationRun(
                automation = task,
                status = "SUCCESS",
                summary = cleanReply,
                providerLabel = "${selectedProvider.name} · ${selectedProvider.modelId}",
                durationMs = elapsed
            )
            if (task.notifyOnFinish && repository.settings.value.notificationsEnabled) {
                postCompletionAlert(task.id.hashCode(), task.name, cleanReply.take(160))
            }
            Result.success()
        } catch (err: Exception) {
            repository.recordAutomationRun(
                automation = task,
                status = "FAILED",
                summary = err.localizedMessage ?: "Task execution error.",
                providerLabel = "${selectedProvider.name} · ${selectedProvider.modelId}",
                durationMs = System.currentTimeMillis() - startTime
            )
            Result.success()
        }
    }

    private fun postCompletionAlert(id: Int, title: String, preview: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val allowed = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!allowed) return
        }
        val nm = applicationContext.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                AUTOMATION_CHANNEL_ID,
                applicationContext.getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = applicationContext.getString(R.string.notif_channel_desc)
            }
            nm?.createNotificationChannel(channel)
        }
        val alert = NotificationCompat.Builder(applicationContext, AUTOMATION_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(preview)
            .setStyle(NotificationCompat.BigTextStyle().bigText(preview))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(applicationContext).notify(id, alert)
    }

    companion object {
        const val KEY_AUTOMATION_ID = "automation_id"
        private const val AUTOMATION_CHANNEL_ID = "airdeck_bg_tasks"
    }
}
