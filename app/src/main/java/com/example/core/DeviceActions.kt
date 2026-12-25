package com.example.core

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast

data class ActionOutcome(
    val success: Boolean,
    val message: String
)

/**
 * Minimal, general-purpose Android helpers (zero hardcoded per-app task rules).
 * All task planning and screen interaction happens dynamically in ScreenAgentEngine.
 */
object DeviceActions {

    fun copyToClipboard(context: Context, label: String, text: String) {
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
    }

    fun shareText(context: Context, text: String): ActionOutcome {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        return runSafe(context, Intent.createChooser(intent, "Share via"), "Opened share sheet.", "No app available to share.")
    }

    fun openWebUrl(context: Context, rawUrl: String): ActionOutcome {
        val trimmed = rawUrl.trim()
        val schemePrefix = Regex("^([a-zA-Z][a-zA-Z0-9+.-]*):").find(trimmed)?.groupValues?.getOrNull(1)?.lowercase()
        if (schemePrefix != null && schemePrefix != "http" && schemePrefix != "https") {
            return ActionOutcome(false, "Blocked unsafe link.")
        }
        val normalized = if (schemePrefix == null) "https://$trimmed" else trimmed
        if (!UrlValidator.isSafeWebUrl(normalized)) {
            return ActionOutcome(false, "Blocked unsafe link.")
        }
        return runSafe(
            context,
            Intent(Intent.ACTION_VIEW, Uri.parse(normalized.trim())),
            "Opened $normalized",
            "No app found to open this link."
        )
    }

    fun openAccessibilitySettings(context: Context): ActionOutcome {
        return runSafe(
            context,
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
            "Opened Accessibility Settings.",
            "Could not open Accessibility Settings."
        )
    }

    fun listInstalledAppNames(context: Context): List<String> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return try {
            pm.queryIntentActivities(intent, 0)
                .mapNotNull { info ->
                    val label = info.loadLabel(pm).toString().trim()
                    if (label.isNotBlank() && info.activityInfo.packageName != context.packageName) label else null
                }
                .distinctBy { it.lowercase() }
                .sortedBy { it.lowercase() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun launchInstalledApp(context: Context, appName: String): ActionOutcome {
        val target = appName.trim()
        if (target.isEmpty()) return ActionOutcome(false, "No app name given.")

        // Common system Settings shortcut
        if (target.equals("settings", ignoreCase = true)) {
            return runSafe(context, Intent(Settings.ACTION_SETTINGS), "Opened Settings.", "Could not open Settings.")
        }

        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val installed = try {
            pm.queryIntentActivities(intent, 0)
        } catch (_: Exception) {
            emptyList()
        }

        val exact = installed.firstOrNull {
            it.loadLabel(pm).toString().trim().equals(target, ignoreCase = true)
        }
        val partial = exact ?: installed.firstOrNull { info ->
            val label = info.loadLabel(pm).toString().trim().lowercase()
            val query = target.lowercase()
            label.isNotEmpty() && (label.contains(query) || (label.length >= 3 && query.contains(label)))
        }

        if (partial != null) {
            val pkg = partial.activityInfo.packageName
            val launch = pm.getLaunchIntentForPackage(pkg)
            if (launch != null) {
                val label = partial.loadLabel(pm).toString().trim()
                return runSafe(context, launch, "Opened $label.", "Could not launch $label.")
            }
        }

        return ActionOutcome(false, "No installed app matched \"$appName\".")
    }

    private fun runSafe(
        context: Context,
        intent: Intent,
        successMsg: String,
        fallbackError: String
    ): ActionOutcome {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            ActionOutcome(true, successMsg)
        } catch (_: Exception) {
            ActionOutcome(false, fallbackError)
        }
    }
}
