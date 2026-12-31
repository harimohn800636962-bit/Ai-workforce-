package com.example.data

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class WorkforceRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    private fun newId(prefix: String): String =
        "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(16)}"

    private inline fun <reified T : Any> observeCollection(
        collectionName: String,
        orderByField: String? = null,
        descending: Boolean = true,
        limitCount: Long = 100L
    ): Flow<List<T>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/$collectionName"
        var query: Query = userDoc(uid).collection(collectionName)
        if (orderByField != null) {
            query = query.orderBy(
                orderByField,
                if (descending) Query.Direction.DESCENDING else Query.Direction.ASCENDING
            )
        }
        query = query.limit(limitCount)
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(T::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeAgents(): Flow<List<AgentRecord>> = observeCollection("agents", "name", descending = false)
    fun observeTeams(): Flow<List<TeamRecord>> = observeCollection("teams", "name", descending = false)
    fun observeProjects(): Flow<List<ProjectRecord>> = observeCollection("projects", "updatedAt", descending = true)
    fun observeFiles(): Flow<List<ProjectFileRecord>> = observeCollection("files", "createdAt", descending = true)
    fun observeTasks(): Flow<List<TaskRecord>> = observeCollection("tasks", "createdAt", descending = true)
    fun observeMessages(): Flow<List<AgentMessageRecord>> = observeCollection("messages", "createdAt", descending = true, limitCount = 150L)
    fun observeMemories(): Flow<List<MemoryRecord>> = observeCollection("memories", "updatedAt", descending = true)
    fun observeWorkflows(): Flow<List<WorkflowRecord>> = observeCollection("workflows", "updatedAt", descending = true)
    fun observeApprovals(): Flow<List<ApprovalRecord>> = observeCollection("approvals", "createdAt", descending = true)
    fun observeConnectors(): Flow<List<ConnectorRecord>> = observeCollection("connectors", "name", descending = false)
    fun observeProviders(): Flow<List<ProviderRecord>> = observeCollection("providers", "name", descending = false)
    fun observeReports(): Flow<List<ReportRecord>> = observeCollection("reports", "createdAt", descending = true)
    fun observeEvents(): Flow<List<ExecutionEventRecord>> = observeCollection("events", "createdAt", descending = true, limitCount = 150L)

    suspend fun ensureDefaultSeeds(): Result<Unit> = runMutation("seed_defaults") { uid ->
        val existingAgents = userDoc(uid).collection("agents").limit(1).get().await()
        if (existingAgents.isEmpty) {
            val batch = db.batch()
            DefaultSeeds.defaultAgents.forEach { (id, _, a) ->
                batch.set(userDoc(uid).collection("agents").document(id), agentCreateMap(uid, a))
            }
            DefaultSeeds.defaultTeams.forEach { (id, _, t) ->
                batch.set(userDoc(uid).collection("teams").document(id), teamCreateMap(uid, t))
            }
            DefaultSeeds.defaultProviders.forEach { (id, _, p) ->
                batch.set(userDoc(uid).collection("providers").document(id), providerCreateMap(uid, p))
            }
            DefaultSeeds.defaultConnectors.forEach { (id, _, c) ->
                batch.set(userDoc(uid).collection("connectors").document(id), connectorCreateMap(uid, c))
            }
            DefaultSeeds.defaultWorkflows.forEach { (id, _, w) ->
                batch.set(userDoc(uid).collection("workflows").document(id), workflowCreateMap(uid, w))
            }
            batch.commit().await()
            logEvent(uid, "", "SYSTEM_SEED", "AI Workforce OS", "Initialized 10 specialized agents, 6 teams, 5 AI provider adapters, 6 connectors, and 2 workflow templates.", EventSeverity.SUCCESS, 0L)
        }
    }

    private suspend fun <T> runMutation(
        pathHint: String,
        opType: OperationType = OperationType.WRITE,
        block: suspend (uid: String) -> T
    ): Result<T> {
        val uid = auth.currentUser?.uid
        val fullPath = "users/${uid ?: "unauthenticated"}/$pathHint"
        return try {
            val verifiedUid = requireUserId()
            Result.success(block(verifiedUid))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, opType, fullPath)
            Result.failure(e)
        }
    }

    private fun bounded(value: String, max: Int): String = value.trim().take(max)

    // --- Map builders aligned 1:1 with firestore.rules ---
    private fun agentCreateMap(uid: String, a: AgentRecord): Map<String, Any> = mapOf(
        "userId" to uid,
        "name" to bounded(a.name.ifBlank { "Custom Agent" }, 100),
        "role" to bounded(a.role.ifBlank { "Specialist" }, 100),
        "description" to bounded(a.description, 1000),
        "category" to bounded(a.category.ifBlank { "General" }, 60),
        "capabilities" to a.capabilities.filter { it.isNotBlank() }.take(20),
        "tags" to a.tags.filter { it.isNotBlank() }.take(15),
        "systemInstructions" to bounded(a.systemInstructions.ifBlank { "Assist the user accurately." }, 6000),
        "providerId" to bounded(a.providerId.ifBlank { "firebase_ai_logic" }, 128),
        "modelName" to bounded(a.modelName.ifBlank { "gemini-4-hydrogen" }, 120),
        "enabled" to a.enabled,
        "tools" to a.tools.filter { it.isNotBlank() }.take(20),
        "permissions" to a.permissions.filter { it.isNotBlank() }.take(20),
        "tasksCompleted" to a.tasksCompleted.coerceAtLeast(0L),
        "tasksFailed" to a.tasksFailed.coerceAtLeast(0L),
        "avgLatencyMs" to a.avgLatencyMs.coerceAtLeast(0L),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )

    private fun teamCreateMap(uid: String, t: TeamRecord): Map<String, Any> = mapOf(
        "userId" to uid,
        "name" to bounded(t.name.ifBlank { "Custom Team" }, 100),
        "description" to bounded(t.description, 1000),
        "focusArea" to bounded(t.focusArea.ifBlank { "General" }, 100),
        "agentIds" to t.agentIds.filter { it.isNotBlank() }.take(25),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )

    private fun providerCreateMap(uid: String, p: ProviderRecord): Map<String, Any> = mapOf(
        "userId" to uid,
        "name" to bounded(p.name.ifBlank { "AI Provider" }, 120),
        "providerType" to p.providerType,
        "endpointUrl" to bounded(p.endpointUrl, 500),
        "modelName" to bounded(p.modelName.ifBlank { "gemini-4-hydrogen" }, 120),
        "fallbackModelName" to bounded(p.fallbackModelName, 120),
        "enabled" to p.enabled,
        "status" to p.status,
        "requestsCount" to p.requestsCount.coerceAtLeast(0L),
        "totalTokens" to p.totalTokens.coerceAtLeast(0L),
        "estimatedCostUsd" to p.estimatedCostUsd.coerceAtLeast(0.0),
        "lastError" to bounded(p.lastError, 1000),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )

    private fun connectorCreateMap(uid: String, c: ConnectorRecord): Map<String, Any> = mapOf(
        "userId" to uid,
        "name" to bounded(c.name.ifBlank { "Connector" }, 120),
        "connectorType" to bounded(c.connectorType.ifBlank { "External" }, 80),
        "description" to bounded(c.description, 1000),
        "endpointUrl" to bounded(c.endpointUrl, 500),
        "status" to c.status,
        "authType" to bounded(c.authType.ifBlank { "OAuth / Proxy" }, 80),
        "allowedAgentIds" to c.allowedAgentIds.filter { it.isNotBlank() }.take(25),
        "lastCheckedMessage" to bounded(c.lastCheckedMessage, 500),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )

    private fun workflowCreateMap(uid: String, w: WorkflowRecord): Map<String, Any> = mapOf(
        "userId" to uid,
        "name" to bounded(w.name.ifBlank { "Workflow" }, 120),
        "description" to bounded(w.description, 1000),
        "triggerType" to w.triggerType,
        "scheduleLabel" to bounded(w.scheduleLabel, 120),
        "status" to w.status,
        "stepTitles" to w.stepTitles.filter { it.isNotBlank() }.take(20),
        "stepKinds" to w.stepKinds.filter { it.isNotBlank() }.take(20),
        "runCount" to w.runCount.coerceAtLeast(0L),
        "lastRunStatus" to bounded(w.lastRunStatus, 500),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )

    // --- Agents ---
    suspend fun saveAgent(agent: AgentRecord): Result<String> = runMutation("agents") { uid ->
        val isNew = agent.id.isBlank()
        val id = if (isNew) newId("agent") else agent.id
        val docRef = userDoc(uid).collection("agents").document(id)
        if (isNew) {
            docRef.set(agentCreateMap(uid, agent)).await()
            logEvent(uid, "", "AGENT_CREATED", "User", "Registered agent: ${agent.name}", EventSeverity.INFO, 0L)
        } else {
            docRef.update(mapOf(
                "name" to bounded(agent.name.ifBlank { "Custom Agent" }, 100),
                "role" to bounded(agent.role.ifBlank { "Specialist" }, 100),
                "description" to bounded(agent.description, 1000),
                "category" to bounded(agent.category.ifBlank { "General" }, 60),
                "capabilities" to agent.capabilities.filter { it.isNotBlank() }.take(20),
                "tags" to agent.tags.filter { it.isNotBlank() }.take(15),
                "systemInstructions" to bounded(agent.systemInstructions.ifBlank { "Assist accurately." }, 6000),
                "providerId" to bounded(agent.providerId.ifBlank { "firebase_ai_logic" }, 128),
                "modelName" to bounded(agent.modelName.ifBlank { "gemini-4-hydrogen" }, 120),
                "enabled" to agent.enabled,
                "tools" to agent.tools.filter { it.isNotBlank() }.take(20),
                "permissions" to agent.permissions.filter { it.isNotBlank() }.take(20),
                "updatedAt" to FieldValue.serverTimestamp(),
            )).await()
        }
        id
    }

    suspend fun toggleAgentEnabled(agentId: String, enabled: Boolean): Result<Unit> = runMutation("agents/$agentId", OperationType.UPDATE) { uid ->
        userDoc(uid).collection("agents").document(agentId).update(
            mapOf("enabled" to enabled, "updatedAt" to FieldValue.serverTimestamp())
        ).await()
    }

    suspend fun recordAgentRun(agentId: String, succeeded: Boolean, latencyMs: Long): Result<Unit> = runMutation("agents/$agentId", OperationType.UPDATE) { uid ->
        val ref = userDoc(uid).collection("agents").document(agentId)
        val snap = ref.get().await()
        if (snap.exists()) {
            val done = (snap.getLong("tasksCompleted") ?: 0L) + if (succeeded) 1L else 0L
            val fail = (snap.getLong("tasksFailed") ?: 0L) + if (!succeeded) 1L else 0L
            val prevAvg = snap.getLong("avgLatencyMs") ?: 0L
            val nextAvg = if (prevAvg == 0L) latencyMs else ((prevAvg + latencyMs) / 2L)
            ref.update(mapOf(
                "tasksCompleted" to done,
                "tasksFailed" to fail,
                "avgLatencyMs" to nextAvg.coerceAtLeast(0L),
                "updatedAt" to FieldValue.serverTimestamp(),
            )).await()
        }
    }

    suspend fun deleteAgent(agentId: String): Result<Unit> = runMutation("agents/$agentId", OperationType.DELETE) { uid ->
        userDoc(uid).collection("agents").document(agentId).delete().await()
    }

    // --- Teams ---
    suspend fun saveTeam(team: TeamRecord): Result<String> = runMutation("teams") { uid ->
        val isNew = team.id.isBlank()
        val id = if (isNew) newId("team") else team.id
        val ref = userDoc(uid).collection("teams").document(id)
        if (isNew) {
            ref.set(teamCreateMap(uid, team)).await()
            logEvent(uid, "", "TEAM_CREATED", "User", "Created team: ${team.name}", EventSeverity.INFO, 0L)
        } else {
            ref.update(mapOf(
                "name" to bounded(team.name, 100),
                "description" to bounded(team.description, 1000),
                "focusArea" to bounded(team.focusArea, 100),
                "agentIds" to team.agentIds.filter { it.isNotBlank() }.take(25),
                "updatedAt" to FieldValue.serverTimestamp(),
            )).await()
        }
        id
    }

    suspend fun deleteTeam(teamId: String): Result<Unit> = runMutation("teams/$teamId", OperationType.DELETE) { uid ->
        userDoc(uid).collection("teams").document(teamId).delete().await()
    }

    // --- Projects & Files ---
    suspend fun createProject(name: String, objective: String): Result<String> = runMutation("projects", OperationType.CREATE) { uid ->
        val id = newId("proj")
        userDoc(uid).collection("projects").document(id).set(mapOf(
            "userId" to uid,
            "name" to bounded(name.ifBlank { "Untitled Project" }, 120),
            "objective" to bounded(objective, 4000),
            "status" to ProjectStatus.ACTIVE.name,
            "fileCount" to 0L,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )).await()
        logEvent(uid, id, "PROJECT_CREATED", "User", "Created project: $name", EventSeverity.SUCCESS, 0L)
        id
    }

    suspend fun deleteProject(projectId: String): Result<Unit> = runMutation("projects/$projectId", OperationType.DELETE) { uid ->
        userDoc(uid).collection("projects").document(projectId).delete().await()
    }

    suspend fun addProjectFile(projectId: String, name: String, mimeType: String, sizeBytes: Long, extractedText: String): Result<String> = runMutation("files", OperationType.CREATE) { uid ->
        val id = newId("file")
        userDoc(uid).collection("files").document(id).set(mapOf(
            "userId" to uid,
            "projectId" to bounded(projectId, 128),
            "name" to bounded(name.ifBlank { "document.txt" }, 180),
            "mimeType" to bounded(mimeType.ifBlank { "text/plain" }, 120),
            "sizeBytes" to sizeBytes.coerceIn(0L, 50_000_000L),
            "extractedText" to bounded(extractedText, 15000),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )).await()
        if (projectId.isNotBlank()) {
            val projRef = userDoc(uid).collection("projects").document(projectId)
            val snap = projRef.get().await()
            if (snap.exists()) {
                val count = (snap.getLong("fileCount") ?: 0L) + 1L
                projRef.update(mapOf("fileCount" to count, "updatedAt" to FieldValue.serverTimestamp())).await()
            }
        }
        logEvent(uid, projectId, "FILE_UPLOADED", "User", "Uploaded file: $name (${sizeBytes}B)", EventSeverity.INFO, 0L)
        id
    }

    suspend fun deleteFile(fileId: String): Result<Unit> = runMutation("files/$fileId", OperationType.DELETE) { uid ->
        userDoc(uid).collection("files").document(fileId).delete().await()
    }

    // --- Tasks ---
    suspend fun createTask(task: TaskRecord): Result<String> = runMutation("tasks", OperationType.CREATE) { uid ->
        val id = newId("task")
        userDoc(uid).collection("tasks").document(id).set(mapOf(
            "userId" to uid,
            "projectId" to bounded(task.projectId, 128),
            "title" to bounded(task.title.ifBlank { "Task" }, 200),
            "description" to bounded(task.description, 4000),
            "agentId" to bounded(task.agentId, 128),
            "agentName" to bounded(task.agentName, 120),
            "priority" to task.priority,
            "status" to task.status,
            "dependencies" to task.dependencies.filter { it.isNotBlank() }.take(15),
            "output" to bounded(task.output, 16000),
            "errorMessage" to bounded(task.errorMessage, 2000),
            "retryCount" to task.retryCount.coerceIn(0L, 100L),
            "tokensUsed" to task.tokensUsed.coerceAtLeast(0L),
            "requiresApproval" to task.requiresApproval,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )).await()
        id
    }

    suspend fun updateTask(
        taskId: String,
        status: TaskStatus,
        output: String? = null,
        errorMessage: String? = null,
        retryCount: Long? = null,
        tokensUsed: Long? = null
    ): Result<Unit> = runMutation("tasks/$taskId", OperationType.UPDATE) { uid ->
        val patch = mutableMapOf<String, Any>(
            "status" to status.name,
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        if (output != null) patch["output"] = bounded(output, 16000)
        if (errorMessage != null) patch["errorMessage"] = bounded(errorMessage, 2000)
        if (retryCount != null) patch["retryCount"] = retryCount.coerceIn(0L, 100L)
        if (tokensUsed != null) patch["tokensUsed"] = tokensUsed.coerceAtLeast(0L)
        userDoc(uid).collection("tasks").document(taskId).update(patch).await()
    }

    suspend fun deleteTask(taskId: String): Result<Unit> = runMutation("tasks/$taskId", OperationType.DELETE) { uid ->
        userDoc(uid).collection("tasks").document(taskId).delete().await()
    }

    // --- Messages ---
    suspend fun addMessage(
        projectId: String,
        taskId: String,
        sender: String,
        receiver: String,
        type: MessageType,
        inputContext: String,
        responseContent: String,
        status: MessageStatus = MessageStatus.DELIVERED
    ): Result<String> = runMutation("messages", OperationType.CREATE) { uid ->
        val id = newId("msg")
        userDoc(uid).collection("messages").document(id).set(mapOf(
            "userId" to uid,
            "projectId" to bounded(projectId, 128),
            "taskId" to bounded(taskId, 128),
            "sender" to bounded(sender.ifBlank { "Manager AI" }, 120),
            "receiver" to bounded(receiver.ifBlank { "System" }, 120),
            "messageType" to type.name,
            "inputContext" to bounded(inputContext, 8000),
            "responseContent" to bounded(responseContent, 12000),
            "status" to status.name,
            "createdAt" to FieldValue.serverTimestamp(),
        )).await()
        id
    }

    // --- Shared Memory ---
    suspend fun saveMemory(memory: MemoryRecord): Result<String> = runMutation("memories") { uid ->
        val isNew = memory.id.isBlank()
        val id = if (isNew) newId("mem") else memory.id
        val ref = userDoc(uid).collection("memories").document(id)
        if (isNew) {
            ref.set(mapOf(
                "userId" to uid,
                "projectId" to bounded(memory.projectId, 128),
                "category" to memory.category,
                "title" to bounded(memory.title.ifBlank { "Memory Entry" }, 180),
                "content" to bounded(memory.content.ifBlank { "—" }, 8000),
                "sourceRef" to bounded(memory.sourceRef, 500),
                "createdBy" to bounded(memory.createdBy.ifBlank { "User" }, 120),
                "verified" to memory.verified,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )).await()
        } else {
            ref.update(mapOf(
                "category" to memory.category,
                "title" to bounded(memory.title.ifBlank { "Memory Entry" }, 180),
                "content" to bounded(memory.content.ifBlank { "—" }, 8000),
                "sourceRef" to bounded(memory.sourceRef, 500),
                "verified" to memory.verified,
                "updatedAt" to FieldValue.serverTimestamp(),
            )).await()
        }
        id
    }

    suspend fun deleteMemory(memoryId: String): Result<Unit> = runMutation("memories/$memoryId", OperationType.DELETE) { uid ->
        userDoc(uid).collection("memories").document(memoryId).delete().await()
    }

    // --- Workflows ---
    suspend fun saveWorkflow(workflow: WorkflowRecord): Result<String> = runMutation("workflows") { uid ->
        val isNew = workflow.id.isBlank()
        val id = if (isNew) newId("wf") else workflow.id
        val ref = userDoc(uid).collection("workflows").document(id)
        if (isNew) {
            ref.set(workflowCreateMap(uid, workflow)).await()
        } else {
            ref.update(mapOf(
                "name" to bounded(workflow.name, 120),
                "description" to bounded(workflow.description, 1000),
                "triggerType" to workflow.triggerType,
                "scheduleLabel" to bounded(workflow.scheduleLabel, 120),
                "status" to workflow.status,
                "stepTitles" to workflow.stepTitles.filter { it.isNotBlank() }.take(20),
                "stepKinds" to workflow.stepKinds.filter { it.isNotBlank() }.take(20),
                "runCount" to workflow.runCount.coerceAtLeast(0L),
                "lastRunStatus" to bounded(workflow.lastRunStatus, 500),
                "updatedAt" to FieldValue.serverTimestamp(),
            )).await()
        }
        id
    }

    suspend fun deleteWorkflow(workflowId: String): Result<Unit> = runMutation("workflows/$workflowId", OperationType.DELETE) { uid ->
        userDoc(uid).collection("workflows").document(workflowId).delete().await()
    }

    // --- Human Approval Centre ---
    suspend fun createApprovalRequest(
        projectId: String,
        taskId: String,
        agentName: String,
        actionTitle: String,
        actionDescription: String,
        riskLevel: RiskLevel,
        riskDetails: String
    ): Result<String> = runMutation("approvals", OperationType.CREATE) { uid ->
        val id = newId("apr")
        userDoc(uid).collection("approvals").document(id).set(mapOf(
            "userId" to uid,
            "projectId" to bounded(projectId, 128),
            "taskId" to bounded(taskId, 128),
            "agentName" to bounded(agentName.ifBlank { "Manager AI" }, 120),
            "actionTitle" to bounded(actionTitle.ifBlank { "Approval Required" }, 180),
            "actionDescription" to bounded(actionDescription.ifBlank { "Action paused awaiting human review." }, 4000),
            "riskLevel" to riskLevel.name,
            "riskDetails" to bounded(riskDetails, 2000),
            "status" to ApprovalStatus.PENDING.name,
            "decidedBy" to "",
            "decisionNote" to "",
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )).await()
        logEvent(uid, projectId, "APPROVAL_REQUESTED", agentName, "Approval required: $actionTitle", EventSeverity.WARNING, 0L)
        id
    }

    suspend fun decideApproval(
        approvalId: String,
        decision: ApprovalStatus,
        note: String
    ): Result<Unit> = runMutation("approvals/$approvalId", OperationType.UPDATE) { uid ->
        require(decision == ApprovalStatus.APPROVED || decision == ApprovalStatus.REJECTED) {
            "Decision must be APPROVED or REJECTED"
        }
        val decidedBy = auth.currentUser?.email ?: uid
        userDoc(uid).collection("approvals").document(approvalId).update(mapOf(
            "status" to decision.name,
            "decidedBy" to bounded(decidedBy, 160),
            "decisionNote" to bounded(note, 1000),
            "updatedAt" to FieldValue.serverTimestamp(),
        )).await()
        logEvent(uid, "", "APPROVAL_${decision.name}", decidedBy, "Decision recorded: ${decision.name} ($note)", if (decision == ApprovalStatus.APPROVED) EventSeverity.SUCCESS else EventSeverity.WARNING, 0L)
    }

    // --- Connectors ---
    suspend fun updateConnector(
        connectorId: String,
        endpointUrl: String,
        status: ConnectorStatus,
        allowedAgentIds: List<String>,
        message: String
    ): Result<Unit> = runMutation("connectors/$connectorId", OperationType.UPDATE) { uid ->
        userDoc(uid).collection("connectors").document(connectorId).update(mapOf(
            "endpointUrl" to bounded(endpointUrl, 500),
            "status" to status.name,
            "allowedAgentIds" to allowedAgentIds.filter { it.isNotBlank() }.take(25),
            "lastCheckedMessage" to bounded(message, 500),
            "updatedAt" to FieldValue.serverTimestamp(),
        )).await()
    }

    // --- Providers ---
    suspend fun updateProvider(
        providerId: String,
        endpointUrl: String,
        modelName: String,
        fallbackModelName: String,
        enabled: Boolean,
        status: ProviderStatus,
        lastError: String
    ): Result<Unit> = runMutation("providers/$providerId", OperationType.UPDATE) { uid ->
        userDoc(uid).collection("providers").document(providerId).update(mapOf(
            "endpointUrl" to bounded(endpointUrl, 500),
            "modelName" to bounded(modelName.ifBlank { "gemini-4-hydrogen" }, 120),
            "fallbackModelName" to bounded(fallbackModelName, 120),
            "enabled" to enabled,
            "status" to status.name,
            "lastError" to bounded(lastError, 1000),
            "updatedAt" to FieldValue.serverTimestamp(),
        )).await()
    }

    suspend fun recordProviderUsage(providerId: String, tokens: Long, estimatedCost: Double, error: String?): Result<Unit> =
        runMutation("providers/$providerId", OperationType.UPDATE) { uid ->
            val ref = userDoc(uid).collection("providers").document(providerId)
            val snap = ref.get().await()
            if (snap.exists()) {
                val reqs = (snap.getLong("requestsCount") ?: 0L) + 1L
                val prevTok = snap.getLong("totalTokens") ?: 0L
                val prevCost = (snap.get("estimatedCostUsd") as? Number)?.toDouble() ?: 0.0
                ref.update(mapOf(
                    "requestsCount" to reqs,
                    "totalTokens" to (prevTok + tokens.coerceAtLeast(0L)),
                    "estimatedCostUsd" to (prevCost + estimatedCost.coerceAtLeast(0.0)),
                    "status" to if (error.isNullOrBlank()) ProviderStatus.CONNECTED.name else ProviderStatus.ERROR.name,
                    "lastError" to bounded(error.orEmpty(), 1000),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )).await()
            }
        }

    // --- Reports ---
    suspend fun saveReport(report: ReportRecord): Result<String> = runMutation("reports", OperationType.CREATE) { uid ->
        val id = newId("rep")
        userDoc(uid).collection("reports").document(id).set(mapOf(
            "userId" to uid,
            "projectId" to bounded(report.projectId, 128),
            "title" to bounded(report.title.ifBlank { "Workforce Report" }, 200),
            "objective" to bounded(report.objective, 4000),
            "executionPlan" to bounded(report.executionPlan, 8000),
            "agentsInvolved" to report.agentsInvolved.filter { it.isNotBlank() }.take(25),
            "results" to bounded(report.results, 16000),
            "verifiedFacts" to bounded(report.verifiedFacts, 6000),
            "assumptions" to bounded(report.assumptions, 6000),
            "sources" to bounded(report.sources, 4000),
            "errorsAndLimitations" to bounded(report.errorsAndLimitations, 4000),
            "pendingApprovals" to bounded(report.pendingApprovals, 4000),
            "recommendations" to bounded(report.recommendations, 6000),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )).await()
        logEvent(uid, report.projectId, "REPORT_GENERATED", "Manager AI", "Generated report: ${report.title}", EventSeverity.SUCCESS, 0L)
        id
    }

    suspend fun deleteReport(reportId: String): Result<Unit> = runMutation("reports/$reportId", OperationType.DELETE) { uid ->
        userDoc(uid).collection("reports").document(reportId).delete().await()
    }

    // --- Execution Events ---
    suspend fun addEvent(
        projectId: String,
        eventType: String,
        actor: String,
        summary: String,
        severity: EventSeverity,
        tokensUsed: Long = 0L
    ): Result<String> = runMutation("events", OperationType.CREATE) { uid ->
        logEvent(uid, projectId, eventType, actor, summary, severity, tokensUsed)
    }

    private suspend fun logEvent(
        uid: String,
        projectId: String,
        eventType: String,
        actor: String,
        summary: String,
        severity: EventSeverity,
        tokensUsed: Long
    ): String {
        val id = newId("evt")
        userDoc(uid).collection("events").document(id).set(mapOf(
            "userId" to uid,
            "projectId" to bounded(projectId, 128),
            "eventType" to bounded(eventType.ifBlank { "EVENT" }, 80),
            "actor" to bounded(actor.ifBlank { "System" }, 120),
            "summary" to bounded(summary.ifBlank { "Activity logged" }, 1000),
            "severity" to severity.name,
            "tokensUsed" to tokensUsed.coerceAtLeast(0L),
            "createdAt" to FieldValue.serverTimestamp(),
        )).await()
        return id
    }
}
