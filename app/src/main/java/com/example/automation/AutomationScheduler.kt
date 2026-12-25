package com.example.automation

import android.content.Context
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.data.db.AutomationEntity
import com.example.data.models.AutomationFrequency
import java.util.concurrent.TimeUnit

/**
 * Schedules battery-friendly background AI tasks through WorkManager.
 * Avoids persistent foreground services and respects Android Doze mode.
 */
object AutomationScheduler {

    private fun workName(automationId: String) = "airdeck_auto_$automationId"
    private fun immediateWorkName(automationId: String) = "airdeck_auto_now_$automationId"

    fun sync(context: Context, automation: AutomationEntity) {
        val manager = WorkManager.getInstance(context)
        if (!automation.enabled) {
            manager.cancelUniqueWork(workName(automation.id))
            return
        }
        val freq = AutomationFrequency.entries.find { it.name == automation.frequency }
            ?: AutomationFrequency.DAILY
        val constraints = buildConstraints(automation)
        val input = Data.Builder()
            .putString(AutomationWorker.KEY_AUTOMATION_ID, automation.id)
            .build()

        val interval = freq.intervalMinutes
        if (interval == null) {
            val request = OneTimeWorkRequestBuilder<AutomationWorker>()
                .setConstraints(constraints)
                .setInputData(input)
                .build()
            manager.enqueueUniqueWork(
                workName(automation.id),
                ExistingWorkPolicy.REPLACE,
                request
            )
        } else {
            val request = PeriodicWorkRequestBuilder<AutomationWorker>(
                interval.coerceAtLeast(15L),
                TimeUnit.MINUTES
            )
                .setConstraints(constraints)
                .setInputData(input)
                .build()
            manager.enqueueUniquePeriodicWork(
                workName(automation.id),
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }
    }

    fun runNow(context: Context, automation: AutomationEntity) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val input = Data.Builder()
            .putString(AutomationWorker.KEY_AUTOMATION_ID, automation.id)
            .build()
        val request = OneTimeWorkRequestBuilder<AutomationWorker>()
            .setConstraints(constraints)
            .setInputData(input)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            immediateWorkName(automation.id),
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun cancel(context: Context, automationId: String) {
        val manager = WorkManager.getInstance(context)
        manager.cancelUniqueWork(workName(automationId))
        manager.cancelUniqueWork(immediateWorkName(automationId))
    }

    fun cancelAll(context: Context) {
        WorkManager.getInstance(context).cancelAllWork()
    }

    private fun buildConstraints(automation: AutomationEntity): Constraints {
        val network = if (automation.requireWifi) NetworkType.UNMETERED else NetworkType.CONNECTED
        return Constraints.Builder()
            .setRequiredNetworkType(network)
            .setRequiresCharging(automation.requireCharging)
            .setRequiresBatteryNotLow(automation.requireBatteryNotLow)
            .build()
    }
}
