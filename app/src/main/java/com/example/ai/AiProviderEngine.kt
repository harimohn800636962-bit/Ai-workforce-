package com.example.ai

import android.util.Log
import com.example.core.buildAppCheckRemediation
import com.example.core.isAppCheckError
import com.example.core.logServiceAppCheckFailure
import com.example.data.AgentRecord
import com.example.data.ProviderRecord
import com.example.data.ProviderType
import com.example.data.RiskLevel
import com.example.data.TaskPriority
import com.example.data.safeEnum
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.InetAddress
import java.net.URI
import java.util.concurrent.TimeUnit

private const val TAG = "AiProviderEngine"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

data class PlannedTaskDraft(
    val title: String,
    val description: String,
    val agentName: String,
    val priority: TaskPriority,
    val dependencies: List<String>,
    val requiresApproval: Boolean,
    val riskLevel: RiskLevel,
    val riskDetails: String
)

data class ManagerPlanResult(
    val summary: String,
    val tasks: List<PlannedTaskDraft>,
    val assumptions: List<String>,
    val estimatedTokens: Long,
    val modelUsed: String
)

data class GeneratedAgentDraft(
    val name: String,
    val role: String,
    val category: String,
    val description: String,
    val capabilities: List<String>,
    val tags: List<String>,
    val systemInstructions: String,
    val tools: List<String>,
    val permissions: List<String>
)

data class AiExecutionResult(
    val text: String,
    val estimatedTokens: Long,
    val latencyMs: Long,
    val modelUsed: String
)

class AiProviderEngine {

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    private val planSchema = Schema.obj(
        properties = mapOf(
            "summary" to Schema.string(description = "Executive summary of how the objective will be executed"),
            "assumptions" to Schema.array(
                items = Schema.string(),
                description = "Explicit unverified assumptions that need human awareness"
            ),
            "tasks" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Concise actionable task title"),
                        "description" to Schema.string(description = "Detailed instructions for the assigned agent"),
                        "agentName" to Schema.string(description = "Exact name of the best enabled agent"),
                        "priority" to Schema.enumeration(listOf("LOW", "MEDIUM", "HIGH", "CRITICAL")),
                        "dependencies" to Schema.array(items = Schema.string(), description = "Titles of prerequisite tasks if any"),
                        "requiresApproval" to Schema.boolean(description = "True if task triggers external sending, publishing, purchasing, deletion, or system changes"),
                        "riskLevel" to Schema.enumeration(listOf("LOW", "MEDIUM", "HIGH", "CRITICAL")),
                        "riskDetails" to Schema.string(description = "Why approval is needed or potential impact")
                    )
                ),
                description = "Ordered list of 3 to 6 concrete subtasks"
            )
        )
    )

    private val agentFactorySchema = Schema.obj(
        properties = mapOf(
            "name" to Schema.string(),
            "role" to Schema.string(),
            "category" to Schema.string(),
            "description" to Schema.string(),
            "capabilities" to Schema.array(items = Schema.string()),
            "tags" to Schema.array(items = Schema.string()),
            "systemInstructions" to Schema.string(),
            "tools" to Schema.array(items = Schema.string()),
            "permissions" to Schema.array(items = Schema.string())
        )
    )

    private fun primaryTextModel(systemPrompt: String): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            },
            systemInstruction = content { text(systemPrompt) }
        )

    private fun fallbackTextModel(systemPrompt: String): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            },
            systemInstruction = content { text(systemPrompt) }
        )

    private val primaryPlanModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = planSchema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            },
            systemInstruction = content {
                text("You are the central Manager AI of AI Workforce. Understand commands in English, Hindi, and Hinglish naturally. Decompose user objectives into concrete, realistic tasks assigned ONLY to enabled agents provided. Never fabricate completed actions or claim unsupported integrations are connected. Flag any external or destructive actions (sending emails, deleting, publishing, token updates) with requiresApproval=true. Always surface unverified assumptions explicitly.")
            }
        )
    }

    private val fallbackPlanModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = planSchema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            },
            systemInstruction = content {
                text("You are the central Manager AI of AI Workforce. Understand commands in English, Hindi, and Hinglish naturally. Decompose user objectives into concrete, realistic tasks assigned ONLY to enabled agents provided. Never fabricate completed actions or claim unsupported integrations are connected. Flag any external or destructive actions (sending emails, deleting, publishing, token updates) with requiresApproval=true. Always surface unverified assumptions explicitly.")
            }
        )
    }

    private val primaryFactoryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = agentFactorySchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            },
            systemInstruction = content {
                text("You are the Agent Factory inside AI Workforce. Design specialized, safe, well-scoped AI agent definitions following least-privilege permissions. Never grant unrestricted autonomous external actions without READ_MEMORY and REQUEST_APPROVAL.")
            }
        )
    }

    private val fallbackFactoryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = agentFactorySchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            },
            systemInstruction = content {
                text("You are the Agent Factory inside AI Workforce. Design specialized, safe, well-scoped AI agent definitions following least-privilege permissions. Never grant unrestricted autonomous external actions without READ_MEMORY and REQUEST_APPROVAL.")
            }
        )
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (isAppCheckError(e)) return false
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if (NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel, String) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary, "gemini-4-hydrogen") }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; falling back to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isAppCheckError(e)) {
                logServiceAppCheckFailure("Firebase AI Logic", e)
                throw IllegalStateException(
                    buildAppCheckRemediation("Firebase AI Logic", e.message.orEmpty()),
                    e
                )
            }
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model transient failure; falling back to gemini-3.5-flash-lite", e)
        }
        return try {
            withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback, "gemini-3.5-flash-lite") }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isAppCheckError(e)) {
                logServiceAppCheckFailure("Firebase AI Logic", e)
                throw IllegalStateException(
                    buildAppCheckRemediation("Firebase AI Logic", e.message.orEmpty()),
                    e
                )
            }
            throw e
        }
    }

    private fun estimateTokens(vararg parts: String): Long =
        (parts.sumOf { it.length } / 4L).coerceAtLeast(12L)

    suspend fun planObjective(
        objective: String,
        projectContext: String,
        enabledAgents: List<AgentRecord>
    ): ManagerPlanResult {
        val roster = enabledAgents.joinToString("\n") {
            "- ${it.name} (${it.role}): capabilities=${it.capabilities.joinToString(", ")}"
        }
        val prompt = buildString {
            appendLine("OBJECTIVE:")
            appendLine(objective)
            if (projectContext.isNotBlank()) {
                appendLine("\nRELEVANT SHARED CONTEXT:")
                appendLine(projectContext.take(4000))
            }
            appendLine("\nENABLED AGENTS:")
            appendLine(roster.ifBlank { "- Research Agent (Research)\n- Business Analyst (Strategy)" })
            appendLine("\nProduce 3 to 5 sequential/parallel tasks. Assign each task to an exact agent name from the enabled list.")
        }

        val (rawJson, modelUsed) = runWithFallback(primaryPlanModel, fallbackPlanModel) { model, modelId ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            Pair(sb.toString(), modelId)
        }

        require(rawJson.isNotBlank()) { "Manager AI returned an empty plan." }
        val json = JSONObject(rawJson)
        val summary = json.optString("summary", "Plan generated for objective.")
        val assumptionsJson = json.optJSONArray("assumptions") ?: JSONArray()
        val assumptions = (0 until assumptionsJson.length()).mapNotNull {
            assumptionsJson.optString(it).takeIf(String::isNotBlank)
        }
        val tasksJson = json.optJSONArray("tasks") ?: JSONArray()
        val tasks = (0 until tasksJson.length()).map { idx ->
            val obj = tasksJson.getJSONObject(idx)
            val depsArr = obj.optJSONArray("dependencies") ?: JSONArray()
            val deps = (0 until depsArr.length()).mapNotNull { depsArr.optString(it).takeIf(String::isNotBlank) }
            PlannedTaskDraft(
                title = obj.optString("title", "Task ${idx + 1}"),
                description = obj.optString("description", objective),
                agentName = obj.optString("agentName", enabledAgents.firstOrNull()?.name ?: "Research Agent"),
                priority = safeEnum(obj.optString("priority", "MEDIUM"), TaskPriority.MEDIUM),
                dependencies = deps,
                requiresApproval = obj.optBoolean("requiresApproval", false),
                riskLevel = safeEnum(obj.optString("riskLevel", "LOW"), RiskLevel.LOW),
                riskDetails = obj.optString("riskDetails", "")
            )
        }
        return ManagerPlanResult(
            summary = summary,
            tasks = tasks,
            assumptions = assumptions,
            estimatedTokens = estimateTokens(prompt, rawJson),
            modelUsed = modelUsed
        )
    }

    suspend fun runAgentTaskStream(
        agent: AgentRecord,
        prompt: String,
        sharedContext: String,
        onStreamUpdate: (String) -> Unit
    ): AiExecutionResult {
        val startMs = System.currentTimeMillis()
        val fullPrompt = buildString {
            if (sharedContext.isNotBlank()) {
                appendLine("RELEVANT SHARED MEMORY / FILES:")
                appendLine(sharedContext.take(4500))
                appendLine()
            }
            appendLine("TASK INPUT:")
            appendLine(prompt)
            appendLine("\nClearly distinguish VERIFIED FACTS (from provided context only) vs ASSUMPTIONS. Never claim external actions succeeded unless confirmed by a human or connected tool.")
        }

        val (text, modelUsed) = runWithFallback(
            primaryTextModel(agent.systemInstructions.ifBlank { "You are ${agent.name}." }),
            fallbackTextModel(agent.systemInstructions.ifBlank { "You are ${agent.name}." })
        ) { model, modelId ->
            val sb = StringBuilder()
            model.generateContentStream(fullPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    sb.append(delta)
                    onStreamUpdate(sb.toString())
                }
            }
            Pair(sb.toString(), modelId)
        }

        val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        require(text.isNotBlank()) { "${agent.name} returned an empty response." }
        return AiExecutionResult(
            text = text,
            estimatedTokens = estimateTokens(agent.systemInstructions, fullPrompt, text),
            latencyMs = elapsed,
            modelUsed = modelUsed
        )
    }

    suspend fun generateAgentDefinition(description: String): GeneratedAgentDraft {
        val prompt = "Create a specialized AI agent definition for this requirement:\n$description"
        val rawJson = runWithFallback(primaryFactoryModel, fallbackFactoryModel) { model, _ ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk -> sb.append(chunk.text.orEmpty()) }
            sb.toString()
        }
        require(rawJson.isNotBlank()) { "Agent Factory returned empty output." }
        val json = JSONObject(rawJson)
        fun arr(key: String): List<String> {
            val a = json.optJSONArray(key) ?: return emptyList()
            return (0 until a.length()).mapNotNull { a.optString(it).takeIf(String::isNotBlank) }
        }
        return GeneratedAgentDraft(
            name = json.optString("name", "Custom Specialist"),
            role = json.optString("role", "Domain Specialist"),
            category = json.optString("category", "Custom"),
            description = json.optString("description", description),
            capabilities = arr("capabilities").ifEmpty { listOf("Analysis") },
            tags = arr("tags").ifEmpty { listOf("custom") },
            systemInstructions = json.optString("systemInstructions", "You are a helpful specialized agent."),
            tools = arr("tools").ifEmpty { listOf("Shared Memory") },
            permissions = arr("permissions").ifEmpty { listOf("READ_MEMORY") }
        )
    }

    suspend fun chatWithAiHeadStream(
        history: List<Pair<String, String>>, // Pair(role="user"|"model", text)
        userMessage: String,
        workspaceContext: String,
        onStreamUpdate: (String) -> Unit
    ): AiExecutionResult {
        val startMs = System.currentTimeMillis()
        val systemText = buildString {
            appendLine("You are AI HEAD — the JARVIS-style central voice intelligence of AI Workforce.")
            appendLine("Respond naturally, concisely (2-5 clear sentences suitable for voice playback unless details are requested), in the user's language (English, Hindi, or Hinglish).")
            appendLine("Never claim an external action (sending email, placing calls, changing tokens, connecting apps) already happened unless confirmed by the user or backend.")
            if (workspaceContext.isNotBlank()) {
                appendLine("\nLIVE WORKSPACE STATE:")
                appendLine(workspaceContext.take(2500))
            }
        }
        val fbHistory = history.takeLast(12).map { (role, text) ->
            content(role) { text(text) }
        }
        val (reply, modelUsed) = runWithFallback(
            primaryTextModel(systemText),
            fallbackTextModel(systemText)
        ) { model, modelId ->
            val chat = model.startChat(history = fbHistory)
            val sb = StringBuilder()
            chat.sendMessageStream(userMessage).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    sb.append(delta)
                    onStreamUpdate(sb.toString())
                }
            }
            Pair(sb.toString(), modelId)
        }
        require(reply.isNotBlank()) { "AI HEAD returned an empty response." }
        return AiExecutionResult(
            text = reply,
            estimatedTokens = estimateTokens(systemText, userMessage, reply),
            latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L),
            modelUsed = modelUsed
        )
    }

    suspend fun runCoordinationMeeting(
        topic: String,
        agents: List<AgentRecord>,
        workspaceContext: String,
        onStreamUpdate: (String) -> Unit
    ): AiExecutionResult {
        val startMs = System.currentTimeMillis()
        val roster = agents.filter { it.enabled }.joinToString("\n") {
            "- ${it.name} (${it.role}): completed=${it.tasksCompleted}, failed=${it.tasksFailed}"
        }
        val prompt = buildString {
            appendLine("Run a concise, structured AI Agent Coordination Meeting on:")
            appendLine(topic.ifBlank { "Current workspace priorities, blockers, and next actions" })
            appendLine("\nPARTICIPATING AGENTS:")
            appendLine(roster.ifBlank { "- Research Agent\n- Developer Agent\n- Project Manager Agent" })
            if (workspaceContext.isNotBlank()) {
                appendLine("\nLIVE CONTEXT:")
                appendLine(workspaceContext.take(3500))
            }
            appendLine("\nFormat output with sections: 1) Agent Updates 2) Decisions & Dependencies 3) Risks & Assumptions 4) Pending Human Approvals 5) Next Delegated Actions. Never fabricate completed external actions.")
        }
        return runAgentTaskStream(
            agent = AgentRecord(
                name = "AI Workforce Meeting Chair",
                systemInstructions = "You chair internal coordination meetings for AI Workforce agents. Understand English, Hindi, and Hinglish. Synthesize real context strictly, flag assumptions, and keep outputs executive-ready."
            ),
            prompt = prompt,
            sharedContext = "",
            onStreamUpdate = onStreamUpdate
        ).copy(latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L))
    }

    suspend fun testProviderConnection(provider: ProviderRecord): Result<String> {
        val type = safeEnum(provider.providerType, ProviderType.CUSTOM_PROXY)
        return try {
            if (type == ProviderType.FIREBASE_AI_LOGIC) {
                val res = runWithFallback(
                    primaryTextModel("Respond with OK only."),
                    fallbackTextModel("Respond with OK only.")
                ) { model, modelId ->
                    val sb = StringBuilder()
                    model.generateContentStream("Reply with: CONNECTION_VERIFIED").collect { sb.append(it.text.orEmpty()) }
                    "$modelId responded: ${sb.toString().trim().take(60)}"
                }
                Result.success(res)
            } else {
                val url = provider.endpointUrl.trim()
                validateSafeHttpsUrl(url)
                withContext(Dispatchers.IO) {
                    val payload = JSONObject().apply {
                        put("model", provider.modelName)
                        put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", "ping")))
                        put("max_tokens", 16)
                    }
                    val req = Request.Builder()
                        .url(url)
                        .post(payload.toString().toRequestBody("application/json".toMediaType()))
                        .build()
                    httpClient.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) {
                            Result.success("HTTP ${resp.code} from ${provider.name} proxy endpoint.")
                        } else {
                            Result.failure(IllegalStateException("Proxy returned HTTP ${resp.code}: ${resp.message}"))
                        }
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Provider test failed for ${provider.name}", e)
            Result.failure(e)
        }
    }

    // Strict SSRF guard for user-configurable HTTPS proxy URLs
    fun validateSafeHttpsUrl(rawUrl: String) {
        require(rawUrl.isNotBlank()) { "Endpoint URL is not configured. Provide your server-side HTTPS proxy URL." }
        val uri = URI(rawUrl)
        require(uri.scheme.equals("https", ignoreCase = true)) {
            "Only HTTPS endpoints are permitted for external AI provider proxies."
        }
        val host = uri.host ?: throw IllegalArgumentException("Invalid proxy URL host.")
        val lower = host.lowercase()
        require(lower != "localhost" && lower != "127.0.0.1" && lower != "::1" && lower != "169.254.169.254") {
            "Private or loopback proxy hosts are blocked for security."
        }
        try {
            val addr = InetAddress.getByName(host)
            require(!addr.isLoopbackAddress && !addr.isSiteLocalAddress && !addr.isLinkLocalAddress && !addr.isAnyLocalAddress) {
                "Private network proxy addresses are blocked for security."
            }
        } catch (e: IllegalArgumentException) {
            throw e
        } catch (_: Exception) {
            // DNS will fail cleanly during OkHttp call if unreachable
        }
    }
}
