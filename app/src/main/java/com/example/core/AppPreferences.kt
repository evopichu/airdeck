package com.example.core

import android.content.Context
import com.example.data.models.PowerProfile
import com.example.data.models.ThemeMode
import com.example.data.models.ThemePalette
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class UserSettings(
    val themePalette: ThemePalette = ThemePalette.OBSIDIAN,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val amoledTrueBlack: Boolean = false,
    val dynamicColor: Boolean = false,
    val reduceMotion: Boolean = false,
    val powerProfile: PowerProfile = PowerProfile.BALANCED,
    val heyAirdeckEnabled: Boolean = false,
    val speakReplies: Boolean = false,
    val notificationsEnabled: Boolean = false,
    val activeProviderId: String = "",
    val systemPrompt: String = DEFAULT_SYSTEM_PROMPT,
    val onboardingDismissed: Boolean = false
) {
    companion object {
        const val DEFAULT_SYSTEM_PROMPT =
            "You are Airdeck, a fast, concise Android assistant. Reply briefly.\n" +
                "When the user asks to create, edit, delete, or run a background task, append ONE tag:\n" +
                "<airdeck_task>{\"op\":\"create\",\"name\":\"Name\",\"prompt\":\"Prompt\",\"frequency\":\"ONCE|HOURLY|EVERY_6_HOURS|DAILY|WEEKLY\",\"runNow\":false}</airdeck_task>\n" +
                "For edit: {\"op\":\"edit\",\"id\":\"...\",\"matchName\":\"...\",\"name\":\"...\",\"prompt\":\"...\",\"frequency\":\"...\",\"enabled\":true}\n" +
                "For delete: {\"op\":\"delete\",\"matchName\":\"...\"}  For run: {\"op\":\"run\",\"matchName\":\"...\"}\n" +
                "Optional device action tag (auto-executed when safe): " +
                "<airdeck_action>{\"type\":\"open_app|youtube_search|play_media|maps_search|web_search|open_url|alarm|timer|dial|share\",\"label\":\"Label\",\"value\":\"val\"}</airdeck_action>"
    }
}

class AppPreferences(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<UserSettings> = _settings.asStateFlow()

    private fun load(): UserSettings {
        val paletteName = prefs.getString(KEY_PALETTE, ThemePalette.OBSIDIAN.name)
        val modeName = prefs.getString(KEY_MODE, ThemeMode.DARK.name)
        val powerName = prefs.getString(KEY_POWER, PowerProfile.BALANCED.name)
        return UserSettings(
            themePalette = ThemePalette.entries.find { it.name == paletteName } ?: ThemePalette.OBSIDIAN,
            themeMode = ThemeMode.entries.find { it.name == modeName } ?: ThemeMode.DARK,
            amoledTrueBlack = prefs.getBoolean(KEY_AMOLED, false),
            dynamicColor = prefs.getBoolean(KEY_DYNAMIC, false),
            reduceMotion = prefs.getBoolean(KEY_REDUCE_MOTION, false),
            powerProfile = PowerProfile.entries.find { it.name == powerName } ?: PowerProfile.BALANCED,
            heyAirdeckEnabled = prefs.getBoolean(KEY_HEY_AIRDECK, false),
            speakReplies = prefs.getBoolean(KEY_SPEAK_REPLIES, false),
            notificationsEnabled = prefs.getBoolean(KEY_NOTIFICATIONS, false),
            activeProviderId = prefs.getString(KEY_ACTIVE_PROVIDER, "") ?: "",
            systemPrompt = prefs.getString(KEY_SYSTEM_PROMPT, UserSettings.DEFAULT_SYSTEM_PROMPT)
                ?: UserSettings.DEFAULT_SYSTEM_PROMPT,
            onboardingDismissed = prefs.getBoolean(KEY_ONBOARDING, false)
        )
    }

    fun update(transform: (UserSettings) -> UserSettings) {
        val next = transform(_settings.value)
        prefs.edit()
            .putString(KEY_PALETTE, next.themePalette.name)
            .putString(KEY_MODE, next.themeMode.name)
            .putBoolean(KEY_AMOLED, next.amoledTrueBlack)
            .putBoolean(KEY_DYNAMIC, next.dynamicColor)
            .putBoolean(KEY_REDUCE_MOTION, next.reduceMotion)
            .putString(KEY_POWER, next.powerProfile.name)
            .putBoolean(KEY_HEY_AIRDECK, next.heyAirdeckEnabled)
            .putBoolean(KEY_SPEAK_REPLIES, next.speakReplies)
            .putBoolean(KEY_NOTIFICATIONS, next.notificationsEnabled)
            .putString(KEY_ACTIVE_PROVIDER, next.activeProviderId)
            .putString(KEY_SYSTEM_PROMPT, next.systemPrompt)
            .putBoolean(KEY_ONBOARDING, next.onboardingDismissed)
            .apply()
        _settings.value = next
    }

    fun resetDefaults() {
        prefs.edit().clear().apply()
        _settings.value = UserSettings()
    }

    companion object {
        private const val PREFS_NAME = "airdeck_preferences"
        private const val KEY_PALETTE = "theme_palette"
        private const val KEY_MODE = "theme_mode"
        private const val KEY_AMOLED = "amoled_black"
        private const val KEY_DYNAMIC = "dynamic_color"
        private const val KEY_REDUCE_MOTION = "reduce_motion"
        private const val KEY_POWER = "power_profile"
        private const val KEY_HEY_AIRDECK = "hey_airdeck_enabled"
        private const val KEY_SPEAK_REPLIES = "speak_replies"
        private const val KEY_NOTIFICATIONS = "notifications_enabled"
        private const val KEY_ACTIVE_PROVIDER = "active_provider_id"
        private const val KEY_SYSTEM_PROMPT = "system_prompt"
        private const val KEY_ONBOARDING = "onboarding_dismissed"
    }
}
