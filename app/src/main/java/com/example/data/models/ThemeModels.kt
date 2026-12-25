package com.example.data.models

enum class ThemePalette(val displayName: String, val tagline: String) {
    SLATE("Slate", "Cool mineral & cobalt"),
    OBSIDIAN("Obsidian", "Crisp ink & sky cyan"),
    NORD("Nord", "Glacier teal & frost"),
    SAGE("Sage", "Calm botanical stone"),
    AMBER("Amber", "Warm charcoal & brass"),
    PLUM("Plum", "Deep twilight & orchid")
}

enum class ThemeMode(val displayName: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class PowerProfile(
    val displayName: String,
    val summary: String,
    val maxTokensCap: Int,
    val timeoutSeconds: Long,
    val streamingDefault: Boolean,
    val preferBatteryConstraints: Boolean
) {
    ECO(
        displayName = "Eco",
        summary = "Lowest battery use, short replies, strict background rules",
        maxTokensCap = 512,
        timeoutSeconds = 30L,
        streamingDefault = false,
        preferBatteryConstraints = true
    ),
    BALANCED(
        displayName = "Balanced",
        summary = "Smooth streaming with smart battery & network pacing",
        maxTokensCap = 1280,
        timeoutSeconds = 45L,
        streamingDefault = true,
        preferBatteryConstraints = true
    ),
    PERFORMANCE(
        displayName = "Fast",
        summary = "Highest token ceiling & rapid live response streaming",
        maxTokensCap = 4096,
        timeoutSeconds = 60L,
        streamingDefault = true,
        preferBatteryConstraints = false
    )
}

enum class ApiFormat(val displayName: String) {
    OPENAI_COMPATIBLE("OpenAI Compatible"),
    ANTHROPIC("Anthropic Messages")
}

enum class AutomationFrequency(val displayName: String, val intervalMinutes: Long?) {
    ONCE("One-time", null),
    HOURLY("Every hour", 60L),
    EVERY_6_HOURS("Every 6 hours", 360L),
    DAILY("Daily", 1440L),
    WEEKLY("Weekly", 10080L)
}
