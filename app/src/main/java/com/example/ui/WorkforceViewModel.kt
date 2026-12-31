package com.example.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiProviderEngine
import com.example.ai.GeneratedAgentDraft
import com.example.ai.ManagerPlanResult
import com.example.data.*
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ManagerUiState(
    val objectiveInput: String = "",
    val selectedProjectId: String = "",
    val isPlanning: Boolean = false,
    val isExecutingQueue: Boolean = false,
    val activeStreamingAgent: String = "",
    val streamingOutput: String = "",
    val lastPlan: ManagerPlanResult? = null,
    val statusBanner: String = "",
    val errorMessage: String = ""
)

data class FactoryUiState(
    val isGenerating: Boolean = false,
    val isTesting: Boolean = false,
    val generatedDraft: GeneratedAgentDraft? = null,
    val testOutput: String = "",
    val errorMessage: String = ""
)

class WorkforceViewModel(
    private val repository: WorkforceRepository,
    private val aiEngine: AiProviderEngine
) : ViewModel() {

    private fun <T> Flow<List<T>>.toLoadableState(): StateFlow<LoadableState<List<T>>> =
        this.map<List<T>, LoadableState<List<T>>> { LoadableState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                emit(LoadableState.Error(root.message ?: "Unable to sync data from Firestore."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = LoadableState.Loading
            )

    val agentsState = repository.observeAgents().toLoadableState()
    val teamsState = repository.observeTeams().toLoadableState()
    val projectsState = repository.observeProjects().toLoadableState()
    val filesState = repository.observeFiles().toLoadableState()
    val tasksState = repository.observeTasks().toLoadableState()
    val messagesState = repository.observeMessages().toLoadableState()
    val memoriesState = repository.observeMemories().toLoadableState()
    val workflowsState = repository.observeWorkflows().toLoadableState()
    val approvalsState = repository.observeApprovals().toLoadableState()
    val connectorsState = repository.observeConnectors().toLoadableState()
    val providersState = repository.observeProviders().toLoadableState()
    val reportsState = repository.observeReports().toLoadableState()
    val eventsState = repository.observeEvents().toLoadableState()

    private val _managerState = MutableStateFlow(ManagerUiState())
    val managerState: StateFlow<ManagerUiState> = _managerState.asStateFlow()

    private val _factoryState = MutableStateFlow(FactoryUiState())
    val factoryState: StateFlow<FactoryUiState> = _factoryState.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private var activeRunJob: Job? = null

    init {
        viewModelScope.launch {
            repository.ensureDefaultSeeds().onFailure { e ->
                _toastMessage.value = "Initial setup sync failed: ${e.localizedMessage ?: "error"}"
            }
        }
    }

    fun clearToast() { _toastMessage.value = null }
    fun notify(msg: String) { _toastMessage.value = msg }

    fun updateObjective(text: String) {
        _managerState.value = _managerState.value.copy(objectiveInput = text, errorMessage = "")
    }

    fun selectProject(projectId: String) {
        _managerState.value = _managerState.value.copy(selectedProjectId = projectId)
    }

    private fun <T> currentList(state: StateFlow<LoadableState<List<T>>>): List<T> =
        (state.value as? LoadableState.Success)?.data.orEmpty()

    private fun buildProjectContext(projectId: String): String {
        val memories = currentList(memoriesState).filter { projectId.isBlank() || it.projectId == projectId || it.projectId.isBlank() }.take(10)
        val files = currentList(filesState).filter { projectId.isBlank() || it.projectId == projectId }.take(3)
        return buildString {
            if (memories.isNotEmpty()) {
                appendLine("Shared Memory:")
                memories.forEach { m ->
                    val label = if (m.verified) "VERIFIED" else m.category
                    appendLine("- [$label] ${m.title}: ${m.content.take(300)}")
                }
            }
            if (files.isNotEmpty()) {
                appendLine("Project Files:")
                files.forEach { f ->
                    appendLine("- ${f.name}: ${f.extractedText.take(600)}")
                }
            }
        }
    }

    // --- Manager AI: Plan Objective ---
    fun planObjective(objective: String) {
        val clean = objective.trim()
        if (clean.isBlank()) {
            _managerState.value = _managerState.value.copy(errorMessage = "Enter an objective for the Manager AI.")
            return
        }
        val agents = currentList(agentsState).filter { it.enabled }
        if (agents.isEmpty()) {
            _managerState.value = _managerState.value.copy(errorMessage = "Enable at least one agent in the Agent Registry first.")
            return
        }
        val projectId = _managerState.value.selectedProjectId
        _managerState.value = _managerState.value.copy(
            isPlanning = true,
            errorMessage = "",
            statusBanner = "Manager AI is decomposing your objective..."
        )

        viewModelScope.launch {
            try {
                val contextText = buildProjectContext(projectId)
                val plan = aiEngine.planObjective(clean, contextText, agents)

                // Store objective & assumptions in shared memory
                repository.saveMemory(MemoryRecord(
                    projectId = projectId,
                    category = MemoryCategory.OBJECTIVE.name,
                    title = clean.take(90),
                    content = clean,
                    sourceRef = "User input",
                    createdBy = "User",
                    verified = true
                ))
                plan.assumptions.forEach { assumption ->
                    repository.saveMemory(MemoryRecord(
                        projectId = projectId,
                        category = MemoryCategory.ASSUMPTION.name,
                        title = "Unverified assumption",
                        content = assumption,
                        sourceRef = "Manager AI (${plan.modelUsed})",
                        createdBy = "Manager AI",
                        verified = false
                    ))
                }

                // Persist planned tasks and approval gates
                var createdCount = 0
                plan.tasks.forEach { draft ->
                    val matchedAgent = agents.firstOrNull { it.name.equals(draft.agentName, ignoreCase = true) }
                        ?: agents.firstOrNull { draft.agentName.lowercase() in it.name.lowercase() }
                        ?: agents.first()
                    val status = if (draft.requiresApproval) TaskStatus.WAITING_APPROVAL else TaskStatus.QUEUED
                    val taskResult = repository.createTask(TaskRecord(
                        projectId = projectId,
                        title = draft.title,
                        description = draft.description,
                        agentId = matchedAgent.id,
                        agentName = matchedAgent.name,
                        priority = draft.priority.name,
                        status = status.name,
                        dependencies = draft.dependencies,
                        requiresApproval = draft.requiresApproval
                    ))
                    val taskId = taskResult.getOrNull().orEmpty()
                    if (taskId.isNotBlank()) {
                        createdCount++
                        repository.addMessage(
                            projectId = projectId,
                            taskId = taskId,
                            sender = "Manager AI",
                            receiver = matchedAgent.name,
                            type = MessageType.TASK_REQUEST,
                            inputContext = draft.description,
                            responseContent = "Assigned (${draft.priority.name}). Status: ${status.name}"
                        )
                        if (draft.requiresApproval) {
                            repository.createApprovalRequest(
                                projectId = projectId,
                                taskId = taskId,
                                agentName = matchedAgent.name,
                                actionTitle = draft.title,
                                actionDescription = draft.description,
                                riskLevel = draft.riskLevel,
                                riskDetails = draft.riskDetails.ifBlank { "Consequential external or sensitive action flagged by Manager AI." }
                            )
                        }
                    }
                }

                repository.recordProviderUsage("firebase_ai_logic", plan.estimatedTokens, 0.0, null)
                repository.addEvent(
                    projectId = projectId,
                    eventType = "MANAGER_PLAN_CREATED",
                    actor = "Manager AI",
                    summary = "Planned $createdCount tasks via ${plan.modelUsed}",
                    severity = EventSeverity.SUCCESS,
                    tokensUsed = plan.estimatedTokens
                )

                _managerState.value = _managerState.value.copy(
                    isPlanning = false,
                    lastPlan = plan,
                    statusBanner = "Plan ready: $createdCount tasks queued (${plan.assumptions.size} assumptions logged)."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Manager AI planning failed."
                repository.recordProviderUsage("firebase_ai_logic", 0L, 0.0, msg)
                repository.addEvent(projectId, "MANAGER_PLAN_ERROR", "Manager AI", msg, EventSeverity.ERROR)
                _managerState.value = _managerState.value.copy(isPlanning = false, errorMessage = msg, statusBanner = "")
            }
        }
    }

    // --- Execute single task or all queued tasks respecting dependencies & approval gates ---
    fun runTask(task: TaskRecord) {
        if (task.status == TaskStatus.WAITING_APPROVAL.name) {
            _toastMessage.value = "Task paused: approve or reject it in Approval Centre first."
            return
        }
        val agents = currentList(agentsState)
        val agent = agents.firstOrNull { it.id == task.agentId }
            ?: agents.firstOrNull { it.name.equals(task.agentName, ignoreCase = true) }
        if (agent == null || !agent.enabled) {
            viewModelScope.launch {
                repository.updateTask(task.id, TaskStatus.FAILED, errorMessage = "Assigned agent is missing or disabled.")
            }
            _toastMessage.value = "Cannot run: assigned agent is disabled."
            return
        }

        // Check unresolved dependencies
        val allTasks = currentList(tasksState)
        val blocking = task.dependencies.filter { depTitle ->
            allTasks.any { it.title.equals(depTitle, ignoreCase = true) && it.status != TaskStatus.COMPLETED.name }
        }
        if (blocking.isNotEmpty()) {
            _toastMessage.value = "Waiting on prerequisites: ${blocking.joinToString(", ")}"
            return
        }

        activeRunJob?.cancel()
        activeRunJob = viewModelScope.launch {
            executeSingleTaskInternal(task, agent)
        }
    }

    fun runQueuedTasks() {
        val queued = currentList(tasksState).filter {
            it.status == TaskStatus.QUEUED.name || it.status == TaskStatus.PENDING.name
        }
        if (queued.isEmpty()) {
            _toastMessage.value = "No queued tasks ready to run."
            return
        }
        activeRunJob?.cancel()
        activeRunJob = viewModelScope.launch {
            _managerState.value = _managerState.value.copy(isExecutingQueue = true, errorMessage = "")
            try {
                val agents = currentList(agentsState)
                for (task in queued) {
                    val agent = agents.firstOrNull { it.id == task.agentId && it.enabled }
                        ?: agents.firstOrNull { it.enabled }
                        ?: continue
                    executeSingleTaskInternal(task, agent)
                }
            } finally {
                _managerState.value = _managerState.value.copy(
                    isExecutingQueue = false,
                    activeStreamingAgent = "",
                    statusBanner = "Queue run finished."
                )
            }
        }
    }

    fun cancelActiveExecution() {
        activeRunJob?.cancel()
        activeRunJob = null
        _managerState.value = _managerState.value.copy(
            isExecutingQueue = false,
            activeStreamingAgent = "",
            statusBanner = "Execution cancelled by user."
        )
    }

    private suspend fun executeSingleTaskInternal(task: TaskRecord, agent: AgentRecord) {
        repository.updateTask(task.id, TaskStatus.RUNNING, errorMessage = "")
        _managerState.value = _managerState.value.copy(
            activeStreamingAgent = agent.name,
            streamingOutput = "",
            statusBanner = "${agent.name} is executing: ${task.title}"
        )
        try {
            val sharedContext = buildProjectContext(task.projectId)
            val result = aiEngine.runAgentTaskStream(
                agent = agent,
                prompt = "Task: ${task.title}\nDetails: ${task.description}",
                sharedContext = sharedContext,
                onStreamUpdate = { partial ->
                    _managerState.value = _managerState.value.copy(streamingOutput = partial)
                }
            )
            repository.updateTask(
                taskId = task.id,
                status = TaskStatus.COMPLETED,
                output = result.text,
                errorMessage = "",
                tokensUsed = result.estimatedTokens
            )
            repository.recordAgentRun(agent.id, succeeded = true, latencyMs = result.latencyMs)
            repository.recordProviderUsage("firebase_ai_logic", result.estimatedTokens, 0.0, null)
            repository.addMessage(
                projectId = task.projectId,
                taskId = task.id,
                sender = agent.name,
                receiver = "Manager AI",
                type = MessageType.RESPONSE,
                inputContext = task.title,
                responseContent = result.text
            )
            repository.saveMemory(MemoryRecord(
                projectId = task.projectId,
                category = MemoryCategory.FINDING.name,
                title = task.title,
                content = result.text.take(2500),
                sourceRef = "${agent.name} (${result.modelUsed})",
                createdBy = agent.name,
                verified = false
            ))
            repository.addEvent(
                projectId = task.projectId,
                eventType = "TASK_COMPLETED",
                actor = agent.name,
                summary = "Completed: ${task.title} (${result.latencyMs}ms)",
                severity = EventSeverity.SUCCESS,
                tokensUsed = result.estimatedTokens
            )
        } catch (e: CancellationException) {
            repository.updateTask(task.id, TaskStatus.CANCELLED, errorMessage = "Cancelled by user.")
            throw e
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: "Execution failed."
            repository.updateTask(
                taskId = task.id,
                status = TaskStatus.FAILED,
                errorMessage = msg,
                retryCount = task.retryCount + 1L
            )
            repository.recordAgentRun(agent.id, succeeded = false, latencyMs = 0L)
            repository.recordProviderUsage("firebase_ai_logic", 0L, 0.0, msg)
            repository.addMessage(
                projectId = task.projectId,
                taskId = task.id,
                sender = agent.name,
                receiver = "Manager AI",
                type = MessageType.ERROR,
                inputContext = task.title,
                responseContent = msg,
                status = MessageStatus.ERROR
            )
            repository.addEvent(task.projectId, "TASK_FAILED", agent.name, "$msg (${task.title})", EventSeverity.ERROR)
            _managerState.value = _managerState.value.copy(errorMessage = msg)
        }
    }

    // --- Task manual actions ---
    fun createManualTask(title: String, description: String, agent: AgentRecord?, priority: TaskPriority, requiresApproval: Boolean) {
        viewModelScope.launch {
            val result = repository.createTask(TaskRecord(
                projectId = _managerState.value.selectedProjectId,
                title = title,
                description = description,
                agentId = agent?.id.orEmpty(),
                agentName = agent?.name ?: "Unassigned",
                priority = priority.name,
                status = if (requiresApproval) TaskStatus.WAITING_APPROVAL.name else TaskStatus.QUEUED.name,
                requiresApproval = requiresApproval
            ))
            result.onSuccess { taskId ->
                if (requiresApproval) {
                    repository.createApprovalRequest(
                        projectId = _managerState.value.selectedProjectId,
                        taskId = taskId,
                        agentName = agent?.name ?: "User Task",
                        actionTitle = title,
                        actionDescription = description,
                        riskLevel = RiskLevel.HIGH,
                        riskDetails = "Flagged for human approval before execution."
                    )
                }
                _toastMessage.value = "Task created."
            }.onFailure { _toastMessage.value = it.localizedMessage ?: "Failed to create task." }
        }
    }

    fun cancelTask(taskId: String) {
        viewModelScope.launch { repository.updateTask(taskId, TaskStatus.CANCELLED) }
    }

    fun deleteTask(taskId: String) {
        viewModelScope.launch { repository.deleteTask(taskId) }
    }

    // --- Approvals ---
    fun decideApproval(approval: ApprovalRecord, decision: ApprovalStatus, note: String) {
        viewModelScope.launch {
            repository.decideApproval(approval.id, decision, note)
                .onSuccess {
                    if (approval.taskId.isNotBlank()) {
                        val nextStatus = if (decision == ApprovalStatus.APPROVED) TaskStatus.QUEUED else TaskStatus.CANCELLED
                        repository.updateTask(approval.taskId, nextStatus, errorMessage = if (decision == ApprovalStatus.REJECTED) "Rejected by human reviewer." else "")
                    }
                    _toastMessage.value = "Approval marked ${decision.name}."
                }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Decision failed." }
        }
    }

    // --- Agents & Agent Factory ---
    fun saveAgent(agent: AgentRecord) {
        viewModelScope.launch {
            repository.saveAgent(agent)
                .onSuccess { _toastMessage.value = "Saved ${agent.name}." }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Save failed." }
        }
    }

    fun toggleAgent(agentId: String, enabled: Boolean) {
        viewModelScope.launch { repository.toggleAgentEnabled(agentId, enabled) }
    }

    fun cloneAgent(agent: AgentRecord) {
        saveAgent(agent.copy(id = "", name = "${agent.name} Copy", tasksCompleted = 0L, tasksFailed = 0L, avgLatencyMs = 0L))
    }

    fun deleteAgent(agentId: String) {
        viewModelScope.launch { repository.deleteAgent(agentId) }
    }

    fun generateAgentWithFactory(description: String) {
        if (description.isBlank()) return
        _factoryState.value = FactoryUiState(isGenerating = true)
        viewModelScope.launch {
            try {
                val draft = aiEngine.generateAgentDefinition(description)
                _factoryState.value = FactoryUiState(generatedDraft = draft)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _factoryState.value = FactoryUiState(errorMessage = e.localizedMessage ?: "Agent Factory failed.")
            }
        }
    }

    fun testAgentIndependently(agent: AgentRecord, testPrompt: String) {
        if (testPrompt.isBlank()) return
        _factoryState.value = _factoryState.value.copy(isTesting = true, testOutput = "", errorMessage = "")
        viewModelScope.launch {
            try {
                val res = aiEngine.runAgentTaskStream(agent, testPrompt, "") { partial ->
                    _factoryState.value = _factoryState.value.copy(testOutput = partial)
                }
                repository.recordProviderUsage("firebase_ai_logic", res.estimatedTokens, 0.0, null)
                _factoryState.value = _factoryState.value.copy(isTesting = false, testOutput = res.text)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _factoryState.value = _factoryState.value.copy(isTesting = false, errorMessage = e.localizedMessage ?: "Test failed.")
            }
        }
    }

    fun clearFactory() { _factoryState.value = FactoryUiState() }

    // --- Teams ---
    fun saveTeam(team: TeamRecord) {
        viewModelScope.launch {
            repository.saveTeam(team)
                .onSuccess { _toastMessage.value = "Team saved." }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Failed to save team." }
        }
    }

    fun deleteTeam(teamId: String) {
        viewModelScope.launch { repository.deleteTeam(teamId) }
    }

    // --- Projects & Files (Android SAF zero-permission picker) ---
    fun createProject(name: String, objective: String) {
        viewModelScope.launch {
            repository.createProject(name, objective)
                .onSuccess { id ->
                    _managerState.value = _managerState.value.copy(selectedProjectId = id)
                    _toastMessage.value = "Project created."
                }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch { repository.deleteProject(projectId) }
    }

    fun importFileFromUri(context: Context, uri: Uri, projectId: String) {
        viewModelScope.launch {
            try {
                val (name, mime, size, text) = withContext(Dispatchers.IO) {
                    val resolver = context.contentResolver
                    var displayName = "document.txt"
                    var fileSize = 0L
                    resolver.query(uri, null, null, null, null)?.use { cursor ->
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (cursor.moveToFirst()) {
                            if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: displayName
                            if (sizeIdx >= 0) fileSize = cursor.getLong(sizeIdx)
                        }
                    }
                    val mimeType = resolver.getType(uri) ?: "text/plain"
                    val allowed = mimeType.startsWith("text/") || mimeType == "application/json" ||
                        displayName.endsWith(".md", true) || displayName.endsWith(".csv", true) || displayName.endsWith(".txt", true)
                    require(allowed) { "Unsupported file type ($mimeType). Only TXT, MD, CSV, and JSON documents are allowed for safety." }
                    require(fileSize <= 5_000_000L) { "File exceeds 5 MB safety limit." }
                    val extracted = resolver.openInputStream(uri)?.bufferedReader()?.use { it.readText().take(14000) }.orEmpty()
                    FileImportPayload(displayName, mimeType, fileSize, extracted)
                }
                repository.addProjectFile(projectId, name, mime, size, text)
                    .onSuccess { _toastMessage.value = "Imported $name" }
                    .onFailure { _toastMessage.value = it.localizedMessage ?: "File save failed." }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _toastMessage.value = e.localizedMessage ?: "File import blocked."
            }
        }
    }

    private data class FileImportPayload(val name: String, val mime: String, val size: Long, val text: String)

    fun deleteFile(fileId: String) {
        viewModelScope.launch { repository.deleteFile(fileId) }
    }

    // --- Memory ---
    fun saveMemory(memory: MemoryRecord) {
        viewModelScope.launch {
            repository.saveMemory(memory).onSuccess { _toastMessage.value = "Memory saved." }
        }
    }

    fun deleteMemory(memoryId: String) {
        viewModelScope.launch { repository.deleteMemory(memoryId) }
    }

    // --- Workflows ---
    fun saveWorkflow(workflow: WorkflowRecord) {
        viewModelScope.launch {
            repository.saveWorkflow(workflow).onSuccess { _toastMessage.value = "Workflow saved." }
        }
    }

    fun runWorkflowManually(workflow: WorkflowRecord) {
        viewModelScope.launch {
            val hasApprovalStep = workflow.stepKinds.any { it.equals("APPROVAL", true) }
            val nextRun = workflow.runCount + 1L
            repository.saveWorkflow(workflow.copy(
                runCount = nextRun,
                lastRunStatus = if (hasApprovalStep) "Paused at human approval gate (Run #$nextRun)" else "Triggered manually (Run #$nextRun)"
            ))
            if (hasApprovalStep) {
                repository.createApprovalRequest(
                    projectId = _managerState.value.selectedProjectId,
                    taskId = "",
                    agentName = "Automation Agent",
                    actionTitle = "Workflow: ${workflow.name}",
                    actionDescription = "Manual run #$nextRun reached an approval gate.",
                    riskLevel = RiskLevel.MEDIUM,
                    riskDetails = "Review workflow steps before continuing."
                )
            }
            repository.addEvent("", "WORKFLOW_RUN", "Automation Agent", "Executed workflow: ${workflow.name} (#$nextRun)", EventSeverity.INFO)
            _toastMessage.value = "Workflow run #$nextRun recorded."
        }
    }

    fun deleteWorkflow(workflowId: String) {
        viewModelScope.launch { repository.deleteWorkflow(workflowId) }
    }

    // --- Connectors ---
    fun updateConnector(connector: ConnectorRecord, endpoint: String, enabled: Boolean, allowedAgents: List<String>) {
        viewModelScope.launch {
            val status = when {
                connector.endpointUrl.startsWith("local://") -> ConnectorStatus.CONNECTED
                endpoint.isBlank() -> ConnectorStatus.NOT_CONFIGURED
                !enabled -> ConnectorStatus.DISCONNECTED
                else -> ConnectorStatus.DISCONNECTED
            }
            val msg = when (status) {
                ConnectorStatus.CONNECTED -> "Local system connector ready."
                ConnectorStatus.NOT_CONFIGURED -> "No proxy endpoint configured yet."
                ConnectorStatus.DISCONNECTED -> "Endpoint saved. Test connection with a live HTTPS backend proxy."
                ConnectorStatus.ERROR -> "Connection error."
            }
            repository.updateConnector(connector.id, endpoint, status, allowedAgents, msg)
                .onSuccess { _toastMessage.value = "Connector updated." }
        }
    }

    // --- AI Providers ---
    fun updateProvider(provider: ProviderRecord, endpoint: String, model: String, fallback: String, enabled: Boolean) {
        viewModelScope.launch {
            val status = when {
                provider.providerType == ProviderType.FIREBASE_AI_LOGIC.name -> ProviderStatus.CONNECTED
                endpoint.isBlank() -> ProviderStatus.NOT_CONFIGURED
                else -> ProviderStatus.NOT_CONFIGURED
            }
            repository.updateProvider(provider.id, endpoint, model, fallback, enabled, status, provider.lastError)
                .onSuccess { _toastMessage.value = "Provider settings saved." }
        }
    }

    fun testProvider(provider: ProviderRecord) {
        viewModelScope.launch {
            _toastMessage.value = "Testing ${provider.name}..."
            val result = aiEngine.testProviderConnection(provider)
            result.onSuccess { msg ->
                repository.updateProvider(provider.id, provider.endpointUrl, provider.modelName, provider.fallbackModelName, provider.enabled, ProviderStatus.CONNECTED, "")
                repository.addEvent("", "PROVIDER_TEST_OK", provider.name, msg, EventSeverity.SUCCESS)
                _toastMessage.value = "Connected: $msg"
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Connection failed."
                repository.updateProvider(provider.id, provider.endpointUrl, provider.modelName, provider.fallbackModelName, provider.enabled, ProviderStatus.ERROR, msg)
                repository.addEvent("", "PROVIDER_TEST_FAIL", provider.name, msg, EventSeverity.ERROR)
                _toastMessage.value = "Test failed: $msg"
            }
        }
    }

    // --- Reports ---
    fun generateReportFromCurrentState(title: String, projectId: String) {
        viewModelScope.launch {
            val tasks = currentList(tasksState).filter { projectId.isBlank() || it.projectId == projectId }
            val memories = currentList(memoriesState).filter { projectId.isBlank() || it.projectId == projectId }
            val approvals = currentList(approvalsState).filter { it.status == ApprovalStatus.PENDING.name }
            val project = currentList(projectsState).firstOrNull { it.id == projectId }

            val report = ReportRecord(
                projectId = projectId,
                title = title.ifBlank { "Workforce Execution Report" },
                objective = project?.objective ?: _managerState.value.objectiveInput.ifBlank { "General Workforce Objectives" },
                executionPlan = tasks.joinToString("\n") { "- [${it.status}] ${it.title} (${it.agentName})" }.ifBlank { "No tasks recorded yet." },
                agentsInvolved = tasks.map { it.agentName }.filter { it.isNotBlank() }.distinct(),
                results = tasks.filter { it.status == TaskStatus.COMPLETED.name && it.output.isNotBlank() }
                    .joinToString("\n\n") { "### ${it.title} (${it.agentName})\n${it.output.take(1500)}" }
                    .ifBlank { "No completed task outputs yet." },
                verifiedFacts = memories.filter { it.verified }.joinToString("\n") { "- ${it.title}: ${it.content}" }.ifBlank { "None marked verified yet." },
                assumptions = memories.filter { it.category == MemoryCategory.ASSUMPTION.name || !it.verified }
                    .joinToString("\n") { "- ${it.title}: ${it.content}" }.ifBlank { "No unverified assumptions logged." },
                sources = memories.mapNotNull { it.sourceRef.takeIf(String::isNotBlank) }.distinct().joinToString("\n") { "- $it" }.ifBlank { "Internal workspace & Firebase AI Logic outputs." },
                errorsAndLimitations = tasks.filter { it.status == TaskStatus.FAILED.name }.joinToString("\n") { "- ${it.title}: ${it.errorMessage}" }
                    .ifBlank { "No failed tasks. External provider proxies (Sarvam AI, OpenAI, Anthropic, DeepSeek) require a user-hosted HTTPS backend." },
                pendingApprovals = approvals.joinToString("\n") { "- ${it.actionTitle} (${it.riskLevel})" }.ifBlank { "None pending." },
                recommendations = "Review all assumptions before acting externally. Resolve any pending human approvals in Approval Centre."
            )
            repository.saveReport(report)
                .onSuccess { _toastMessage.value = "Report compiled and saved." }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Report failed." }
        }
    }

    fun deleteReport(reportId: String) {
        viewModelScope.launch { repository.deleteReport(reportId) }
    }

    fun exportReportMarkdown(r: ReportRecord): String = buildString {
        appendLine("# ${r.title}")
        appendLine("\n## Objective\n${r.objective}")
        appendLine("\n## Execution Plan\n${r.executionPlan}")
        appendLine("\n## Agents Involved\n${r.agentsInvolved.joinToString(", ")}")
        appendLine("\n## Results\n${r.results}")
        appendLine("\n## Verified Facts\n${r.verifiedFacts}")
        appendLine("\n## Assumptions\n${r.assumptions}")
        appendLine("\n## Sources\n${r.sources}")
        appendLine("\n## Errors & Limitations\n${r.errorsAndLimitations}")
        appendLine("\n## Pending Approvals\n${r.pendingApprovals}")
        appendLine("\n## Recommendations\n${r.recommendations}")
    }

    fun exportTasksCsv(): String {
        fun esc(s: String) = "\"${s.replace("\"", "\"\"").replace("\n", " ")}\""
        val header = "Title,Agent,Priority,Status,RequiresApproval,TokensUsed,Error\n"
        val rows = currentList(tasksState).joinToString("\n") {
            listOf(esc(it.title), esc(it.agentName), it.priority, it.status, it.requiresApproval.toString(), it.tokensUsed.toString(), esc(it.errorMessage)).joinToString(",")
        }
        return header + rows
    }
}
