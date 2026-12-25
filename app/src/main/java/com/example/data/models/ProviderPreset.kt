package com.example.data.models

data class ProviderPreset(
    val id: String,
    val name: String,
    val baseUrl: String,
    val defaultModel: String,
    val suggestedModels: List<String>,
    val apiFormat: ApiFormat,
    val requiresKey: Boolean,
    val notes: String
)

object ProviderPresets {
    val all: List<ProviderPreset> = listOf(
        ProviderPreset(
            id = "openai",
            name = "OpenAI",
            baseUrl = "https://api.openai.com/v1",
            defaultModel = "gpt-4.1-mini",
            suggestedModels = listOf("gpt-4.1-mini", "gpt-4.1", "o4-mini", "gpt-4o-mini"),
            apiFormat = ApiFormat.OPENAI_COMPATIBLE,
            requiresKey = true,
            notes = "Fast, reliable chat & agentic responses."
        ),
        ProviderPreset(
            id = "anthropic",
            name = "Anthropic Claude",
            baseUrl = "https://api.anthropic.com/v1",
            defaultModel = "claude-sonnet-4-20250514",
            suggestedModels = listOf("claude-sonnet-4-20250514", "claude-3-5-haiku-latest"),
            apiFormat = ApiFormat.ANTHROPIC,
            requiresKey = true,
            notes = "Native Anthropic Messages API adapter."
        ),
        ProviderPreset(
            id = "gemini",
            name = "Google Gemini",
            baseUrl = "https://generativelanguage.googleapis.com/v1beta/openai",
            defaultModel = "gemini-2.5-flash",
            suggestedModels = listOf("gemini-2.5-flash", "gemini-2.5-flash-lite", "gemini-2.5-pro"),
            apiFormat = ApiFormat.OPENAI_COMPATIBLE,
            requiresKey = true,
            notes = "Direct Gemini API via OpenAI-compatible endpoint."
        ),
        ProviderPreset(
            id = "groq",
            name = "Groq",
            baseUrl = "https://api.groq.com/openai/v1",
            defaultModel = "llama-3.3-70b-versatile",
            suggestedModels = listOf("llama-3.3-70b-versatile", "llama-3.1-8b-instant", "qwen-qwq-32b"),
            apiFormat = ApiFormat.OPENAI_COMPATIBLE,
            requiresKey = true,
            notes = "Ultra-low latency inference for instant commands."
        ),
        ProviderPreset(
            id = "openrouter",
            name = "OpenRouter",
            baseUrl = "https://openrouter.ai/api/v1",
            defaultModel = "openai/gpt-4.1-mini",
            suggestedModels = listOf(
                "openai/gpt-4.1-mini",
                "anthropic/claude-sonnet-4",
                "google/gemini-2.5-flash",
                "meta-llama/llama-3.3-70b-instruct"
            ),
            apiFormat = ApiFormat.OPENAI_COMPATIBLE,
            requiresKey = true,
            notes = "One key for hundreds of models."
        ),
        ProviderPreset(
            id = "deepseek",
            name = "DeepSeek",
            baseUrl = "https://api.deepseek.com/v1",
            defaultModel = "deepseek-chat",
            suggestedModels = listOf("deepseek-chat", "deepseek-reasoner"),
            apiFormat = ApiFormat.OPENAI_COMPATIBLE,
            requiresKey = true,
            notes = "High-efficiency general & reasoning models."
        ),
        ProviderPreset(
            id = "ollama",
            name = "Ollama (Local)",
            baseUrl = "http://10.0.2.2:11434/v1",
            defaultModel = "llama3.2",
            suggestedModels = listOf("llama3.2", "qwen2.5:7b", "gemma3:4b", "mistral"),
            apiFormat = ApiFormat.OPENAI_COMPATIBLE,
            requiresKey = false,
            notes = "Runs locally on loopback without sending data to the cloud."
        ),
        ProviderPreset(
            id = "custom",
            name = "Custom Endpoint",
            baseUrl = "https://",
            defaultModel = "",
            suggestedModels = emptyList(),
            apiFormat = ApiFormat.OPENAI_COMPATIBLE,
            requiresKey = false,
            notes = "Connect any OpenAI-compatible or Anthropic-compatible server."
        )
    )

    fun byId(id: String): ProviderPreset = all.find { it.id == id } ?: all.last()
}
