package com.example.ai

import com.example.core.UrlValidator
import com.example.data.db.ProviderEntity
import com.example.data.models.ApiFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class ChatTurn(
    val role: String,
    val content: String
)

sealed interface StreamChunk {
    data object Thinking : StreamChunk
    data class Delta(val text: String) : StreamChunk
    data class Complete(val fullText: String, val latencyMs: Long) : StreamChunk
}

sealed interface ConnectionResult {
    data class Ok(val latencyMs: Long, val detail: String) : ConnectionResult
    data class Error(val message: String) : ConnectionResult
}

sealed interface ModelFetchResult {
    data class Success(val models: List<String>, val latencyMs: Long) : ModelFetchResult
    data class Error(val message: String) : ModelFetchResult
}

/**
 * Fast, resilient OkHttp AI client with:
 * - Auto model discovery (/models)
 * - SSE streaming with embedded-error detection, array content support, and automatic unary fallback
 * - Instant socket cancellation
 */
class AiClient(private val baseClient: OkHttpClient) {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun clientWithTimeout(timeoutSeconds: Long): OkHttpClient {
        return baseClient.newBuilder()
            .connectTimeout(10L, TimeUnit.SECONDS)
            .readTimeout(timeoutSeconds.coerceIn(15L, 90L), TimeUnit.SECONDS)
            .writeTimeout(15L, TimeUnit.SECONDS)
            .build()
    }

    suspend fun fetchModels(
        rawBaseUrl: String,
        apiKey: String,
        apiFormat: ApiFormat
    ): ModelFetchResult = withContext(Dispatchers.IO) {
        val urlResult = UrlValidator.validateApiBaseUrl(rawBaseUrl)
        if (urlResult is UrlValidator.Result.Invalid) {
            return@withContext ModelFetchResult.Error(urlResult.reason)
        }
        val baseUrl = (urlResult as UrlValidator.Result.Valid).normalizedUrl
        val startedAt = System.currentTimeMillis()
        val client = clientWithTimeout(20L)

        val requestBuilder = Request.Builder()
            .url("$baseUrl/models")
            .get()
            .header("Accept", "application/json")

        when (apiFormat) {
            ApiFormat.OPENAI_COMPATIBLE -> {
                if (apiKey.isNotBlank()) {
                    requestBuilder.header("Authorization", "Bearer ${apiKey.trim()}")
                }
            }
            ApiFormat.ANTHROPIC -> {
                if (apiKey.isNotBlank()) {
                    requestBuilder.header("x-api-key", apiKey.trim())
                }
                requestBuilder.header("anthropic-version", "2023-06-01")
            }
        }

        return@withContext try {
            client.newCall(requestBuilder.build()).awaitCancellable().use { res ->
                val elapsed = System.currentTimeMillis() - startedAt
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    return@withContext ModelFetchResult.Error(extractFriendlyError(res.code, body))
                }
                val models = parseModelList(body)
                if (models.isEmpty()) {
                    ModelFetchResult.Error("Connected, but this endpoint returned no models.")
                } else {
                    ModelFetchResult.Success(models, elapsed)
                }
            }
        } catch (e: Exception) {
            ModelFetchResult.Error(e.localizedMessage ?: "Could not reach provider.")
        }
    }

    private fun parseModelList(rawJson: String): List<String> {
        val results = linkedSetOf<String>()
        try {
            val trimmed = rawJson.trim()
            val arr = if (trimmed.startsWith("[")) {
                JSONArray(trimmed)
            } else {
                val obj = JSONObject(trimmed)
                obj.optJSONArray("data") ?: obj.optJSONArray("models") ?: return emptyList()
            }
            for (i in 0 until arr.length()) {
                when (val item = arr.opt(i)) {
                    is JSONObject -> {
                        val id = item.optString("id").ifBlank { item.optString("name") }
                        if (id.isNotBlank()) results.add(id.removePrefix("models/"))
                    }
                    is String -> if (item.isNotBlank()) results.add(item)
                }
            }
        } catch (_: Exception) {
            return emptyList()
        }
        return results.sortedBy { it.lowercase() }
    }

    fun streamCompletion(
        provider: ProviderEntity,
        apiKey: String,
        systemPrompt: String,
        turns: List<ChatTurn>,
        maxTokensCap: Int,
        timeoutSeconds: Long,
        useStreaming: Boolean
    ): Flow<StreamChunk> = flow {
        val urlResult = UrlValidator.validateApiBaseUrl(provider.baseUrl)
        if (urlResult is UrlValidator.Result.Invalid) {
            throw IllegalArgumentException(urlResult.reason)
        }
        val baseUrl = (urlResult as UrlValidator.Result.Valid).normalizedUrl
        val format = ApiFormat.entries.find { it.name == provider.apiFormat }
            ?: ApiFormat.OPENAI_COMPATIBLE
        val effectiveMaxTokens = minOf(provider.maxTokens, maxTokensCap).coerceIn(64, 8192)
        val startedAt = System.currentTimeMillis()
        val client = clientWithTimeout(timeoutSeconds)

        if (provider.requiresKey && apiKey.isBlank()) {
            throw IllegalStateException("Add an API key in Settings first.")
        }

        var sawReasoning = false
        val streamed = executeRequest(
            client = client,
            format = format,
            baseUrl = baseUrl,
            apiKey = apiKey,
            modelId = provider.modelId,
            systemPrompt = systemPrompt,
            turns = turns,
            maxTokens = effectiveMaxTokens,
            temperature = provider.temperature,
            useStreaming = useStreaming,
            startedAt = startedAt,
            onThinking = {
                sawReasoning = true
                emit(StreamChunk.Thinking)
            },
            onDelta = { emit(StreamChunk.Delta(it)) }
        )

        if (streamed != null) {
            emit(StreamChunk.Complete(streamed, System.currentTimeMillis() - startedAt))
            return@flow
        }

        val elapsedMs = System.currentTimeMillis() - startedAt
        if (sawReasoning) {
            val sec = (elapsedMs / 1000L).coerceAtLeast(1L)
            throw IOException(
                "${provider.modelId} spent ${sec}s reasoning without outputting an answer. " +
                    "Try switching to a faster non-reasoning model in Settings."
            )
        }

        // Only retry non-streaming when SSE failed quickly with no reasoning output.
        if (useStreaming && elapsedMs <= 12_000L) {
            emit(StreamChunk.Thinking)
            val fallback = executeRequest(
                client = client,
                format = format,
                baseUrl = baseUrl,
                apiKey = apiKey,
                modelId = provider.modelId,
                systemPrompt = systemPrompt,
                turns = turns,
                maxTokens = effectiveMaxTokens,
                temperature = provider.temperature,
                useStreaming = false,
                startedAt = startedAt,
                onThinking = {},
                onDelta = { emit(StreamChunk.Delta(it)) }
            )
            if (fallback != null) {
                emit(StreamChunk.Complete(fallback, System.currentTimeMillis() - startedAt))
                return@flow
            }
        }

        if (elapsedMs > 12_000L) {
            val sec = (elapsedMs / 1000L).coerceAtLeast(1L)
            throw IOException(
                "${provider.modelId} timed out after ${sec}s without replying. " +
                    "Try switching to a faster model in Settings."
            )
        }

        throw IOException("${provider.modelId} returned an empty response. Try switching models in Settings.")
    }.flowOn(Dispatchers.IO)

    private suspend fun executeRequest(
        client: OkHttpClient,
        format: ApiFormat,
        baseUrl: String,
        apiKey: String,
        modelId: String,
        systemPrompt: String,
        turns: List<ChatTurn>,
        maxTokens: Int,
        temperature: Float,
        useStreaming: Boolean,
        startedAt: Long,
        onThinking: suspend () -> Unit,
        onDelta: suspend (String) -> Unit
    ): String? {
        val request = when (format) {
            ApiFormat.OPENAI_COMPATIBLE -> buildOpenAiRequest(
                baseUrl, apiKey, modelId, systemPrompt, turns, maxTokens, temperature, useStreaming
            )
            ApiFormat.ANTHROPIC -> buildAnthropicRequest(
                baseUrl, apiKey, modelId, systemPrompt, turns, maxTokens, temperature, useStreaming
            )
        }

        client.newCall(request).awaitCancellable().use { res ->
            if (!res.isSuccessful) {
                val errBody = res.body?.string().orEmpty()
                throw IOException(extractFriendlyError(res.code, errBody))
            }
            val body = res.body ?: return null
            val contentType = res.header("Content-Type").orEmpty().lowercase()
            val treatAsSse = useStreaming && (contentType.contains("event-stream") || contentType.isBlank())

            if (!treatAsSse) {
                val raw = body.string()
                checkEmbeddedError(raw)
                val text = when (format) {
                    ApiFormat.OPENAI_COMPATIBLE -> parseOpenAiUnary(raw)
                    ApiFormat.ANTHROPIC -> parseAnthropicUnary(raw)
                }
                if (text.isBlank()) return null
                onDelta(text)
                return text
            } else {
                val accumulated = StringBuilder()
                val rawFallback = StringBuilder()
                var sawSseData = false
                var emittedThinking = false

                BufferedReader(InputStreamReader(body.byteStream(), Charsets.UTF_8), 4096).use { reader ->
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        val current = line?.trim().orEmpty()
                        if (current.isEmpty()) continue
                        if (!current.startsWith("data:")) {
                            if (!sawSseData && rawFallback.length < 32_768) {
                                rawFallback.append(current)
                            }
                            continue
                        }
                        sawSseData = true
                        val payload = current.removePrefix("data:").trim()
                        if (payload == "[DONE]") break

                        checkEmbeddedError(payload)
                        val token = when (format) {
                            ApiFormat.OPENAI_COMPATIBLE -> parseOpenAiSseDelta(payload)
                            ApiFormat.ANTHROPIC -> parseAnthropicSseDelta(payload)
                        }
                        if (token != null) {
                            if (token.isThinking && !emittedThinking && accumulated.isEmpty()) {
                                emittedThinking = true
                                onThinking()
                            } else if (token.text.isNotEmpty()) {
                                accumulated.append(token.text)
                                onDelta(token.text)
                            }
                        }
                    }
                }

                if (accumulated.isNotEmpty()) {
                    return accumulated.toString()
                }
                if (!sawSseData && rawFallback.isNotBlank()) {
                    val raw = rawFallback.toString()
                    checkEmbeddedError(raw)
                    val text = try {
                        when (format) {
                            ApiFormat.OPENAI_COMPATIBLE -> parseOpenAiUnary(raw)
                            ApiFormat.ANTHROPIC -> parseAnthropicUnary(raw)
                        }
                    } catch (_: Exception) {
                        ""
                    }
                    if (text.isNotBlank()) {
                        onDelta(text)
                        return text
                    }
                }
                return null
            }
        }
    }

    suspend fun completeOnce(
        provider: ProviderEntity,
        apiKey: String,
        systemPrompt: String,
        prompt: String,
        maxTokensCap: Int,
        timeoutSeconds: Long
    ): Pair<String, Long> = withContext(Dispatchers.IO) {
        var result = ""
        var latency = 0L
        streamCompletion(
            provider = provider,
            apiKey = apiKey,
            systemPrompt = systemPrompt,
            turns = listOf(ChatTurn(role = "user", content = prompt)),
            maxTokensCap = maxTokensCap,
            timeoutSeconds = timeoutSeconds,
            useStreaming = false
        ).collect { chunk ->
            if (chunk is StreamChunk.Complete) {
                result = chunk.fullText
                latency = chunk.latencyMs
            }
        }
        result to latency
    }

    private fun checkEmbeddedError(rawJson: String) {
        if (!rawJson.contains("\"error\"")) return
        try {
            val obj = JSONObject(rawJson)
            if (obj.has("error") && !obj.isNull("error")) {
                val err = obj.get("error")
                val msg = when (err) {
                    is JSONObject -> err.optString("message", err.toString())
                    else -> err.toString()
                }
                if (msg.isNotBlank()) throw IOException(msg)
            }
        } catch (io: IOException) {
            throw io
        } catch (_: Exception) {
        }
    }

    private fun buildOpenAiRequest(
        baseUrl: String,
        apiKey: String,
        modelId: String,
        systemPrompt: String,
        turns: List<ChatTurn>,
        maxTokens: Int,
        temperature: Float,
        stream: Boolean
    ): Request {
        val messages = JSONArray()
        if (systemPrompt.isNotBlank()) {
            messages.put(JSONObject().put("role", "system").put("content", systemPrompt))
        }
        turns.forEach { turn ->
            messages.put(
                JSONObject()
                    .put("role", if (turn.role == "assistant") "assistant" else "user")
                    .put("content", turn.content)
            )
        }
        val payload = JSONObject()
            .put("model", modelId)
            .put("messages", messages)
            .put("max_tokens", maxTokens)
            .put("temperature", temperature.toDouble())
            .put("stream", stream)

        val builder = Request.Builder()
            .url("$baseUrl/chat/completions")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .header("Content-Type", "application/json")
        if (stream) {
            builder.header("Accept", "text/event-stream, application/json")
        }
        if (apiKey.isNotBlank()) {
            builder.header("Authorization", "Bearer ${apiKey.trim()}")
        }
        return builder.build()
    }

    private fun buildAnthropicRequest(
        baseUrl: String,
        apiKey: String,
        modelId: String,
        systemPrompt: String,
        turns: List<ChatTurn>,
        maxTokens: Int,
        temperature: Float,
        stream: Boolean
    ): Request {
        val messages = JSONArray()
        turns.forEach { turn ->
            messages.put(
                JSONObject()
                    .put("role", if (turn.role == "assistant") "assistant" else "user")
                    .put("content", turn.content)
            )
        }
        val payload = JSONObject()
            .put("model", modelId)
            .put("messages", messages)
            .put("max_tokens", maxTokens)
            .put("temperature", temperature.toDouble())
            .put("stream", stream)
        if (systemPrompt.isNotBlank()) {
            payload.put("system", systemPrompt)
        }
        return Request.Builder()
            .url("$baseUrl/messages")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .header("Content-Type", "application/json")
            .header("anthropic-version", "2023-06-01")
            .header("x-api-key", apiKey.trim())
            .build()
    }

    private data class SseToken(val text: String, val isThinking: Boolean = false)

    private fun parseOpenAiSseDelta(jsonPayload: String): SseToken? {
        return try {
            val obj = JSONObject(jsonPayload)
            val choices = obj.optJSONArray("choices") ?: return null
            if (choices.length() == 0) return null
            val choice = choices.getJSONObject(0)
            val delta = choice.optJSONObject("delta") ?: choice.optJSONObject("message") ?: return null
            val extracted = extractContentValue(delta)
            if (extracted.isNotEmpty()) return SseToken(extracted)
            if (!delta.isNull("reasoning_content") && delta.optString("reasoning_content").isNotEmpty()) {
                return SseToken("", isThinking = true)
            }
            if (!delta.isNull("reasoning") && delta.optString("reasoning").isNotEmpty()) {
                return SseToken("", isThinking = true)
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun parseOpenAiUnary(raw: String): String {
        val obj = JSONObject(raw)
        val choices = obj.optJSONArray("choices") ?: return ""
        if (choices.length() == 0) return ""
        val message = choices.getJSONObject(0).optJSONObject("message") ?: return ""
        return extractContentValue(message)
    }

    private fun extractContentValue(obj: JSONObject): String {
        if (obj.isNull("content")) return ""
        return when (val content = obj.opt("content")) {
            is String -> content
            is JSONArray -> {
                val sb = StringBuilder()
                for (i in 0 until content.length()) {
                    val item = content.opt(i)
                    if (item is JSONObject) {
                        sb.append(item.optString("text", ""))
                    } else if (item is String) {
                        sb.append(item)
                    }
                }
                sb.toString()
            }
            else -> ""
        }
    }

    private fun parseAnthropicSseDelta(jsonPayload: String): SseToken? {
        return try {
            val obj = JSONObject(jsonPayload)
            if (obj.optString("type") != "content_block_delta") return null
            val delta = obj.optJSONObject("delta") ?: return null
            when (delta.optString("type")) {
                "text_delta" -> {
                    val t = delta.optString("text", "")
                    if (t.isNotEmpty()) SseToken(t) else null
                }
                "thinking_delta" -> SseToken("", isThinking = true)
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun parseAnthropicUnary(raw: String): String {
        val obj = JSONObject(raw)
        val content = obj.optJSONArray("content") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until content.length()) {
            val block = content.optJSONObject(i) ?: continue
            if (block.optString("type") == "text") {
                sb.append(block.optString("text", ""))
            }
        }
        return sb.toString()
    }

    private fun extractFriendlyError(code: Int, rawBody: String): String {
        val parsedMessage = try {
            val obj = JSONObject(rawBody)
            when {
                obj.has("error") -> {
                    val err = obj.get("error")
                    if (err is JSONObject) err.optString("message", "") else err.toString()
                }
                obj.has("message") -> obj.optString("message", "")
                else -> ""
            }
        } catch (_: Exception) {
            ""
        }
        return when (code) {
            401, 403 -> "Invalid API key or access denied (HTTP $code)."
            404 -> "Endpoint or model not found (HTTP 404)."
            429 -> "Rate limit reached (HTTP 429). Try another model or retry."
            in 500..599 -> "Provider server error (HTTP $code)."
            else -> if (parsedMessage.isNotBlank()) "HTTP $code: $parsedMessage" else "Request failed (HTTP $code)."
        }
    }

    private suspend fun Call.awaitCancellable(): Response = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation {
            try {
                cancel()
            } catch (_: Exception) {
            }
        }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                if (cont.isActive) cont.resume(response) else response.close()
            }
        })
    }
}
