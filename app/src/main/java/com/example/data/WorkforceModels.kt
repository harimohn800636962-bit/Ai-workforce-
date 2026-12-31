package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ProjectStatus { ACTIVE, COMPLETED, ARCHIVED }
enum class TaskPriority { LOW, MEDIUM, HIGH, CRITICAL }
enum class TaskStatus { PENDING, QUEUED, RUNNING, WAITING_APPROVAL, COMPLETED, FAILED, CANCELLED }
enum class MessageType { TASK_REQUEST, UPDATE, RESPONSE, ERROR, APPROVAL_REQUEST, SYSTEM }
enum class MessageStatus { SENT, DELIVERED, ERROR }
enum class MemoryCategory { OBJECTIVE, DECISION, FINDING, VERIFIED_FACT, ASSUMPTION, SOURCE, USER_INPUT }
enum class WorkflowTrigger { MANUAL, SCHEDULE, EVENT }
enum class WorkflowStatus { ACTIVE, PAUSED, DRAFT }
enum class RiskLevel { LOW, MEDIUM, HIGH, CRITICAL }
enum class ApprovalStatus { PENDING, APPROVED, REJECTED }
enum class ConnectorStatus { NOT_CONFIGURED, DISCONNECTED, CONNECTED, ERROR }
enum class ProviderType {
    FIREBASE_AI_LOGIC,
    SARVAM_PROXY,
    OPENAI_PROXY,
    ANTHROPIC_PROXY,
    DEEPSEEK_PROXY,
    CUSTOM_PROXY
}
enum class ProviderStatus { CONNECTED, NOT_CONFIGURED, ERROR }
enum class EventSeverity { INFO, SUCCESS, WARNING, ERROR }

inline fun <reified T : Enum<T>> safeEnum(raw: String, fallback: T): T =
    enumValues<T>().firstOrNull { it.name == raw } ?: fallback

@Keep
@IgnoreExtraProperties
data class AgentRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val role: String = "",
    val description: String = "",
    val category: String = "General",
    val capabilities: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val systemInstructions: String = "",
    val providerId: String = "firebase_ai_logic",
    val modelName: String = "gemini-4-hydrogen",
    val enabled: Boolean = true,
    val tools: List<String> = emptyList(),
    val permissions: List<String> = emptyList(),
    val tasksCompleted: Long = 0L,
    val tasksFailed: Long = 0L,
    val avgLatencyMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TeamRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val description: String = "",
    val focusArea: String = "",
    val agentIds: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ProjectRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val objective: String = "",
    val status: String = ProjectStatus.ACTIVE.name,
    val fileCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ProjectFileRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val name: String = "",
    val mimeType: String = "text/plain",
    val sizeBytes: Long = 0L,
    val extractedText: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TaskRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val title: String = "",
    val description: String = "",
    val agentId: String = "",
    val agentName: String = "",
    val priority: String = TaskPriority.MEDIUM.name,
    val status: String = TaskStatus.PENDING.name,
    val dependencies: List<String> = emptyList(),
    val output: String = "",
    val errorMessage: String = "",
    val retryCount: Long = 0L,
    val tokensUsed: Long = 0L,
    val requiresApproval: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AgentMessageRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val taskId: String = "",
    val sender: String = "",
    val receiver: String = "",
    val messageType: String = MessageType.UPDATE.name,
    val inputContext: String = "",
    val responseContent: String = "",
    val status: String = MessageStatus.SENT.name,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MemoryRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val category: String = MemoryCategory.FINDING.name,
    val title: String = "",
    val content: String = "",
    val sourceRef: String = "",
    val createdBy: String = "",
    val verified: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WorkflowRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val description: String = "",
    val triggerType: String = WorkflowTrigger.MANUAL.name,
    val scheduleLabel: String = "On demand",
    val status: String = WorkflowStatus.DRAFT.name,
    val stepTitles: List<String> = emptyList(),
    val stepKinds: List<String> = emptyList(),
    val runCount: Long = 0L,
    val lastRunStatus: String = "Never run",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ApprovalRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val taskId: String = "",
    val agentName: String = "",
    val actionTitle: String = "",
    val actionDescription: String = "",
    val riskLevel: String = RiskLevel.MEDIUM.name,
    val riskDetails: String = "",
    val status: String = ApprovalStatus.PENDING.name,
    val decidedBy: String = "",
    val decisionNote: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ConnectorRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val connectorType: String = "",
    val description: String = "",
    val endpointUrl: String = "",
    val status: String = ConnectorStatus.NOT_CONFIGURED.name,
    val authType: String = "OAuth / Backend Proxy",
    val allowedAgentIds: List<String> = emptyList(),
    val lastCheckedMessage: String = "Not configured yet.",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ProviderRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val providerType: String = ProviderType.FIREBASE_AI_LOGIC.name,
    val endpointUrl: String = "",
    val modelName: String = "gemini-4-hydrogen",
    val fallbackModelName: String = "gemini-3.5-flash-lite",
    val enabled: Boolean = true,
    val status: String = ProviderStatus.NOT_CONFIGURED.name,
    val requestsCount: Long = 0L,
    val totalTokens: Long = 0L,
    val estimatedCostUsd: Double = 0.0,
    val lastError: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ReportRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val title: String = "",
    val objective: String = "",
    val executionPlan: String = "",
    val agentsInvolved: List<String> = emptyList(),
    val results: String = "",
    val verifiedFacts: String = "",
    val assumptions: String = "",
    val sources: String = "",
    val errorsAndLimitations: String = "",
    val pendingApprovals: String = "",
    val recommendations: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ExecutionEventRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val eventType: String = "",
    val actor: String = "",
    val summary: String = "",
    val severity: String = EventSeverity.INFO.name,
    val tokensUsed: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

sealed interface LoadableState<out T> {
    data object Loading : LoadableState<Nothing>
    data class Success<T>(val data: T) : LoadableState<T>
    data class Error(val message: String) : LoadableState<Nothing>
}
