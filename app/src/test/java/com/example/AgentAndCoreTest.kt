package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.agent.AgentDecision
import com.example.agent.AgentProtocol
import com.example.agent.ScreenAgentEngine
import com.example.ai.AgentParser
import com.example.ai.AiClient
import com.example.ai.ChatTurn
import com.example.ai.ModelFetchResult
import com.example.ai.StreamChunk
import com.example.ai.TaskCommand
import com.example.core.DeviceActions
import com.example.core.UrlValidator
import com.example.data.db.ProviderEntity
import com.example.data.models.ApiFormat
import com.example.data.models.AutomationFrequency
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AgentAndCoreTest {

    private fun fakeProvider(
        format: ApiFormat = ApiFormat.OPENAI_COMPATIBLE,
        baseUrl: String = "https://api.example.com/v1",
        modelId: String = "gpt-4o-mini"
    ) = ProviderEntity(
        id = "p1",
        name = "TestProvider",
        presetId = "custom",
        baseUrl = baseUrl,
        modelId = modelId,
        apiFormat = format.name,
        maxTokens = 1024,
        temperature = 0.2f,
        streamingEnabled = true,
        requiresKey = true,
        createdAt = 1L
    )

    private fun mockClient(handler: (okhttp3.Request) -> Response): AiClient {
        val http = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain -> handler(chain.request()) })
            .build()
        return AiClient(http)
    }

    private fun jsonResponse(request: okhttp3.Request, code: Int, body: String, contentType: String = "application/json") =
        Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code in 200..299) "OK" else "Error")
            .header("Content-Type", contentType)
            .body(body.toResponseBody(contentType.toMediaType()))
            .build()

    // --- AgentProtocol random/complex decision tests ---

    @Test
    fun `parseDecision handles nested braces inside thought without truncating`() {
        val raw = """
            Sure, executing step 1:
            {"thought":"Target JSON payload looks like {\"video\":2, \"sort\":\"latest\"}","action":"open_app","app":"YouTube"}
        """.trimIndent()
        val decision = AgentProtocol.parseDecision(raw)
        assertTrue("Expected OpenApp, got $decision", decision is AgentDecision.OpenApp)
        assertEquals("YouTube", (decision as AgentDecision.OpenApp).app)
    }

    @Test
    fun `parseDecision handles fenced json and wait clamping`() {
        val raw = """
            ```json
            {"thought":"Loading feed","action":"wait","ms":99999}
            ```
        """.trimIndent()
        val decision = AgentProtocol.parseDecision(raw) as AgentDecision.Wait
        assertEquals(4000L, decision.ms)

        val tooShort = AgentProtocol.parseDecision("""{"action":"wait","ms":10}""") as AgentDecision.Wait
        assertEquals(250L, tooShort.ms)
    }

    @Test
    fun `parseDecision handles invalid tap id and malformed json safely`() {
        val invalidTap = AgentProtocol.parseDecision("""{"thought":"guess","action":"tap","id":0}""")
        assertTrue(invalidTap is AgentDecision.AskUser)

        val brokenJson = AgentProtocol.parseDecision("""{"thought":"broken","action":"tap", oops""")
        assertTrue(brokenJson is AgentDecision.Done)

        val plainText = AgentProtocol.parseDecision("The weather in Tokyo is 18C and sunny.")
        assertTrue(plainText is AgentDecision.Done)
        assertEquals("The weather in Tokyo is 18C and sunny.", (plainText as AgentDecision.Done).message)
    }

    @Test
    fun `parseDecision preserves embedded airdeck_task inside done response`() {
        val raw = """
            {"thought":"Schedule requested","action":"done","message":"Created your check.<airdeck_task>{"op":"create","name":"Battery Watch","prompt":"Check battery","frequency":"EVERY_6_HOURS"}</airdeck_task>"}
        """.trimIndent()
        val decision = AgentProtocol.parseDecision(raw) as AgentDecision.Done
        val cmd = decision.taskCommand as TaskCommand.Create
        assertEquals("Battery Watch", cmd.name)
        assertEquals(AutomationFrequency.EVERY_6_HOURS, cmd.frequency)
    }

    @Test
    fun `AgentParser correctly distinguishes EVERY_6_HOURS from HOURLY`() {
        val every6 = AgentParser.parse(
            """Done <airdeck_task>{"op":"create","name":"Check","prompt":"ping","frequency":"EVERY_6_HOURS"}</airdeck_task>"""
        ).taskCommand as TaskCommand.Create
        assertEquals(AutomationFrequency.EVERY_6_HOURS, every6.frequency)

        val hourly = AgentParser.parse(
            """Done <airdeck_task>{"op":"create","name":"Check","prompt":"ping","frequency":"HOURLY"}</airdeck_task>"""
        ).taskCommand as TaskCommand.Create
        assertEquals(AutomationFrequency.HOURLY, hourly.frequency)

        val weekly = AgentParser.parse(
            """Done <airdeck_task>{"op":"edit","matchName":"Check","frequency":"WEEKLY","enabled":false}</airdeck_task>"""
        ).taskCommand as TaskCommand.Edit
        assertEquals(AutomationFrequency.WEEKLY, weekly.frequency)
        assertEquals(false, weekly.enabled)

        val del = AgentParser.parse(
            """```json
            {"op":"delete","matchName":"Old Task"}
            ```"""
        ).taskCommand as TaskCommand.Delete
        assertEquals("Old Task", del.matchName)
    }

    // --- URL & Security validation tests ---

    @Test
    fun `UrlValidator enforces HTTPS remotely and allows HTTP on loopback`() {
        assertTrue(UrlValidator.validateApiBaseUrl("https://api.openai.com/v1/") is UrlValidator.Result.Valid)
        assertEquals(
            "https://api.openai.com/v1",
            (UrlValidator.validateApiBaseUrl("https://api.openai.com/v1/") as UrlValidator.Result.Valid).normalizedUrl
        )
        assertTrue(UrlValidator.validateApiBaseUrl("http://127.0.0.1:11434/v1") is UrlValidator.Result.Valid)
        assertTrue(UrlValidator.validateApiBaseUrl("http://localhost:8080/v1") is UrlValidator.Result.Valid)
        assertTrue(UrlValidator.validateApiBaseUrl("http://10.0.2.2:1234/v1") is UrlValidator.Result.Valid)
        assertTrue(UrlValidator.validateApiBaseUrl("http://api.openai.com/v1") is UrlValidator.Result.Invalid)
        assertTrue(UrlValidator.validateApiBaseUrl("ftp://example.com") is UrlValidator.Result.Invalid)
        assertTrue(UrlValidator.validateApiBaseUrl("   ") is UrlValidator.Result.Invalid)
    }

    @Test
    fun `DeviceActions blocks dangerous URL schemes`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertFalse(DeviceActions.openWebUrl(context, "javascript:alert(1)").success)
        assertFalse(DeviceActions.openWebUrl(context, "file:///etc/passwd").success)
        assertFalse(DeviceActions.openWebUrl(context, "intent://scan/#Intent;end").success)
        assertFalse(DeviceActions.openWebUrl(context, "data:text/html,<h1>x</h1>").success)
    }

    // --- Duration parsing & complex multi-step ScreenAgentEngine tests ---

    @Test
    fun `ScreenAgentEngine parses duration bounds accurately`() {
        val engine = ScreenAgentEngine(mockClient { jsonResponse(it, 200, "{}") })
        assertEquals(5 * 60_000L, engine.parseDurationDeadlineMs("stop after 5 minutes"))
        assertEquals(2 * 60_000L, engine.parseDurationDeadlineMs("run for 2 mins"))
        assertEquals(30_000L, engine.parseDurationDeadlineMs("stop in 30 secs"))
        assertEquals(5_000L, engine.parseDurationDeadlineMs("stop after 1 second")) // clamped min
        assertEquals(15 * 60_000L, engine.parseDurationDeadlineMs("run for 99 minutes")) // clamped max
        assertNull(engine.parseDurationDeadlineMs("open youtube and play video"))
    }

    @Test
    fun `ScreenAgentEngine prompts for Screen Control when model requests tap with service off`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val client = mockClient { req ->
            jsonResponse(
                req,
                200,
                """{"choices":[{"message":{"content":"{\"thought\":\"Tap search icon\",\"action\":\"tap\",\"id\":7}"}}]}"""
            )
        }
        val engine = ScreenAgentEngine(client)
        val result = engine.runGoal(
            context = context,
            provider = fakeProvider(),
            apiKey = "sk-test",
            goal = "Open YouTube and play latest video",
            recentConversation = "",
            tasksSummary = "None",
            userCustomPrompt = "",
            maxTokensCap = 512,
            perStepTimeoutSec = 20L,
            isPaused = { false },
            onProgress = { _, _, _, _ -> }
        )
        assertTrue(result.needsScreenControl)
        assertEquals(1, result.stepsTaken)
        assertTrue(result.finalMessage.contains("Screen Control", ignoreCase = true))
    }

    @Test
    fun `ScreenAgentEngine executes complex task-scheduling flow and returns parsed TaskCommand`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        var calls = 0
        val client = mockClient { req ->
            calls++
            val content = if (calls == 1) {
                """{"thought":"Checking timing","action":"wait","ms":250}"""
            } else {
                """{"thought":"Creating automation","action":"done","message":"Scheduled daily summary.<airdeck_task>{\"op\":\"create\",\"name\":\"Daily Brief\",\"prompt\":\"Summarize top headlines\",\"frequency\":\"EVERY_6_HOURS\",\"runNow\":false}</airdeck_task>"}"""
            }
            val payload = org.json.JSONObject()
                .put(
                    "choices",
                    org.json.JSONArray().put(
                        org.json.JSONObject().put(
                            "message",
                            org.json.JSONObject().put("content", content)
                        )
                    )
                ).toString()
            jsonResponse(req, 200, payload)
        }
        val engine = ScreenAgentEngine(client)
        val progressEvents = mutableListOf<String>()
        val result = engine.runGoal(
            context = context,
            provider = fakeProvider(),
            apiKey = "sk-test",
            goal = "Create a task called Daily Brief every 6 hours to summarize top headlines",
            recentConversation = "",
            tasksSummary = "None",
            userCustomPrompt = "",
            maxTokensCap = 512,
            perStepTimeoutSec = 20L,
            isPaused = { false },
            onProgress = { _, _, status, _ -> progressEvents.add(status) }
        )
        assertEquals(2, result.stepsTaken)
        assertEquals(2, calls)
        assertTrue(progressEvents.isNotEmpty())
        val cmd = result.taskCommand as TaskCommand.Create
        assertEquals("Daily Brief", cmd.name)
        assertEquals(AutomationFrequency.EVERY_6_HOURS, cmd.frequency)
    }

    // --- AiClient resilience tests ---

    @Test
    fun `AiClient fetchModels parses, strips prefix, and sorts models`() = runTest {
        val client = mockClient { req ->
            assertTrue(req.url.toString().endsWith("/models"))
            assertEquals("Bearer sk-abc", req.header("Authorization"))
            jsonResponse(
                req,
                200,
                """{"data":[{"id":"models/gemini-2.5-pro"},{"id":"alpha-fast"},{"id":"beta-lite"}]}"""
            )
        }
        val res = client.fetchModels("https://api.example.com/v1", "sk-abc", ApiFormat.OPENAI_COMPATIBLE)
        assertTrue(res is ModelFetchResult.Success)
        val models = (res as ModelFetchResult.Success).models
        assertEquals(listOf("alpha-fast", "beta-lite", "gemini-2.5-pro"), models)
    }

    @Test
    fun `AiClient detects embedded HTTP 200 error JSON`() = runTest {
        val client = mockClient { req ->
            jsonResponse(req, 200, """{"error":{"message":"Quota exceeded on free tier"}}""")
        }
        var caught: Throwable? = null
        try {
            client.completeOnce(
                provider = fakeProvider(),
                apiKey = "sk-test",
                systemPrompt = "sys",
                prompt = "hi",
                maxTokensCap = 256,
                timeoutSeconds = 20L
            )
        } catch (t: Throwable) {
            caught = t
        }
        assertNotNull(caught)
        assertTrue(caught is IOException)
        assertTrue(caught!!.message!!.contains("Quota exceeded"))
    }

    @Test
    fun `AiClient decodes OpenAI JSONArray content and Anthropic unary responses`() = runTest {
        val openAiArrayClient = mockClient { req ->
            jsonResponse(
                req,
                200,
                """{"choices":[{"message":{"content":[{"type":"text","text":"Part 1 "},{"type":"text","text":"Part 2"}]}}]}"""
            )
        }
        val (oText, _) = openAiArrayClient.completeOnce(
            provider = fakeProvider(ApiFormat.OPENAI_COMPATIBLE),
            apiKey = "sk-test",
            systemPrompt = "sys",
            prompt = "hi",
            maxTokensCap = 256,
            timeoutSeconds = 20L
        )
        assertEquals("Part 1 Part 2", oText)

        val anthropicClient = mockClient { req ->
            assertEquals("sk-ant", req.header("x-api-key"))
            assertEquals("2023-06-01", req.header("anthropic-version"))
            jsonResponse(
                req,
                200,
                """{"content":[{"type":"text","text":"Hello from Anthropic format"}]}"""
            )
        }
        val (aText, _) = anthropicClient.completeOnce(
            provider = fakeProvider(ApiFormat.ANTHROPIC, "https://api.anthropic.com/v1", "claude-3-5-sonnet"),
            apiKey = "sk-ant",
            systemPrompt = "sys",
            prompt = "hi",
            maxTokensCap = 256,
            timeoutSeconds = 20L
        )
        assertEquals("Hello from Anthropic format", aText)
    }

    @Test
    fun `AiClient SSE streaming fails cleanly on reasoning-only stall`() = runTest {
        val client = mockClient { req ->
            val sse = """
                data: {"choices":[{"delta":{"reasoning_content":"Thinking deeply..."}}]}

                data: [DONE]
            """.trimIndent()
            jsonResponse(req, 200, sse, "text/event-stream")
        }
        var caught: Throwable? = null
        try {
            client.streamCompletion(
                provider = fakeProvider(),
                apiKey = "sk-test",
                systemPrompt = "sys",
                turns = listOf(ChatTurn("user", "solve complex puzzle")),
                maxTokensCap = 256,
                timeoutSeconds = 20L,
                useStreaming = true
            ).toList()
        } catch (t: Throwable) {
            caught = t
        }
        assertNotNull(caught)
        assertTrue(caught!!.message!!.contains("reasoning", ignoreCase = true))
    }

    @Test
    fun `AiClient SSE streaming aggregates token deltas properly`() = runTest {
        val client = mockClient { req ->
            val sse = """
                data: {"choices":[{"delta":{"content":"Hello "}}]}

                data: {"choices":[{"delta":{"content":"Airdeck!"}}]}

                data: [DONE]
            """.trimIndent()
            jsonResponse(req, 200, sse, "text/event-stream")
        }
        val chunks = client.streamCompletion(
            provider = fakeProvider(),
            apiKey = "sk-test",
            systemPrompt = "sys",
            turns = listOf(ChatTurn("user", "hi")),
            maxTokensCap = 256,
            timeoutSeconds = 20L,
            useStreaming = true
        ).toList()
        val complete = chunks.filterIsInstance<StreamChunk.Complete>().single()
        assertEquals("Hello Airdeck!", complete.fullText)
    }

    @Test
    fun `AiClient maps HTTP 401 and 429 errors cleanly`() = runTest {
        val c401 = mockClient { jsonResponse(it, 401, """{"error":"bad key"}""") }
        val r401 = c401.fetchModels("https://api.example.com/v1", "bad", ApiFormat.OPENAI_COMPATIBLE) as ModelFetchResult.Error
        assertTrue(r401.message.contains("401"))

        val c429 = mockClient { jsonResponse(it, 429, """{"error":"too many"}""") }
        val r429 = c429.fetchModels("https://api.example.com/v1", "k", ApiFormat.OPENAI_COMPATIBLE) as ModelFetchResult.Error
        assertTrue(r429.message.contains("429"))
    }
}
