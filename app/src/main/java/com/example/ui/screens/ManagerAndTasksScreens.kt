package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.core.AssistantIntent
import com.example.core.VoiceCommandEngine
import com.example.core.routeAssistantCommand
import com.example.data.*
import com.example.ui.ManagerUiState
import com.example.ui.components.*
import com.example.ui.theme.*

@Composable
fun ManagerScreen(
    state: ManagerUiState,
    projects: List<ProjectRecord>,
    agents: List<AgentRecord>,
    tasks: List<TaskRecord>,
    onObjectiveChange: (String) -> Unit,
    onSelectProject: (String) -> Unit,
    onPlan: (String) -> Unit,
    onRunQueue: () -> Unit,
    onCancelRun: () -> Unit,
    onRunTask: (TaskRecord) -> Unit,
    onOpenApprovals: () -> Unit,
    onAssistantIntent: (AssistantIntent) -> Unit = {}
) {
    val context = LocalContext.current
    val enabledCount = agents.count { it.enabled }
    val queuedCount = tasks.count { it.status == TaskStatus.QUEUED.name || it.status == TaskStatus.PENDING.name }
    val awaitingCount = tasks.count { it.status == TaskStatus.WAITING_APPROVAL.name }

    val voiceEngine = remember(context) { VoiceCommandEngine(context) }
    DisposableEffect(voiceEngine) {
        onDispose { voiceEngine.release() }
    }
    var isListening by remember { mutableStateOf(false) }
    var voiceFeedback by remember { mutableStateOf<String?>(null) }
    var speakReplies by remember { mutableStateOf(true) }

    fun dispatchCommand(raw: String) {
        val intent = routeAssistantCommand(raw)
        if (intent is AssistantIntent.SendToManagerAi) {
            onObjectiveChange(raw)
            voiceFeedback = "Ready for Gemini Manager AI: tap 'Create Execution Plan'."
            if (speakReplies) voiceEngine.speak("Objective ready for Manager AI.")
        } else {
            val spoken = when (intent) {
                is AssistantIntent.OpenConnectHub -> "Opening Universal App Connect Hub."
                AssistantIntent.OpenTokenManager -> "Opening secure Token Manager."
                AssistantIntent.OpenSettings -> "Opening Settings and App Check diagnostics."
                AssistantIntent.OpenWorkflows -> "Opening Workflow Automation."
                AssistantIntent.OpenApprovals -> "Opening Approval Centre."
                AssistantIntent.OpenProjectsFiles -> "Opening Projects and Files."
                AssistantIntent.OpenEmailDraft -> "Opening email draft composer."
                AssistantIntent.OpenCalendarDraft -> "Opening calendar event draft."
                is AssistantIntent.ExplainBuildApk -> intent.message
                is AssistantIntent.ExplainFeature -> intent.message
                is AssistantIntent.SendToManagerAi -> ""
            }
            voiceFeedback = spoken
            if (speakReplies && spoken.isNotBlank()) voiceEngine.speak(spoken)
            onAssistantIntent(intent)
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            voiceEngine.startListening(
                onResult = { heard -> dispatchCommand(heard) },
                onError = { err -> voiceFeedback = err },
                onListeningChange = { active -> isListening = active }
            )
        } else {
            voiceFeedback = "Microphone permission denied. You can still type commands."
        }
    }

    fun triggerVoiceMic() {
        if (isListening) {
            voiceEngine.stopListening()
            isListening = false
            return
        }
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            voiceEngine.startListening(
                onResult = { heard -> dispatchCommand(heard) },
                onError = { err -> voiceFeedback = err },
                onListeningChange = { active -> isListening = active }
            )
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Central Manager AI",
                subtitle = "$enabledCount specialized agents enabled • Powered by Firebase AI Logic"
            )
        }

        if (projects.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = state.selectedProjectId.isBlank(),
                        onClick = { onSelectProject("") },
                        label = { Text("All / General") }
                    )
                    projects.forEach { proj ->
                        FilterChip(
                            selected = state.selectedProjectId == proj.id,
                            onClick = { onSelectProject(proj.id) },
                            label = { Text(proj.name) }
                        )
                    }
                }
            }
        }

        item {
            WorkforceCard(borderColor = BrandBlue.copy(alpha = 0.5f)) {
                Text("Project Objective", style = MaterialTheme.typography.titleSmall, color = BrandBlueBright)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = state.objectiveInput,
                    onValueChange = onObjectiveChange,
                    placeholder = { Text("Example: Launch a B2B SaaS product in India. Research competitors, create a GTM plan, draft MVP architecture, and estimate initial budget.") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth().testTag("manager_objective_input")
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { onPlan(state.objectiveInput) },
                        enabled = !state.isPlanning && !state.isExecutingQueue,
                        modifier = Modifier.weight(1f).testTag("manager_plan_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = BrandBlue)
                    ) {
                        if (state.isPlanning) {
                            CircularProgressIndicator(Modifier.size(18.dp), color = androidx.compose.ui.graphics.Color.White, strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Planning...")
                        } else {
                            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Create Execution Plan")
                        }
                    }
                    FilledTonalIconButton(
                        onClick = { triggerVoiceMic() },
                        modifier = Modifier.size(48.dp).testTag("manager_voice_mic_button")
                    ) {
                        Icon(
                            if (isListening) Icons.Outlined.Mic else Icons.Outlined.MicNone,
                            contentDescription = if (isListening) "Stop voice input" else "Speak command (Hindi, Hinglish, English)",
                            tint = if (isListening) StatusError else BrandBlueBright
                        )
                    }
                    IconButton(
                        onClick = { speakReplies = !speakReplies },
                        modifier = Modifier.size(48.dp).testTag("manager_tts_toggle")
                    ) {
                        Icon(
                            if (speakReplies) Icons.Outlined.VolumeUp else Icons.Outlined.VolumeOff,
                            contentDescription = "Toggle voice response",
                            tint = if (speakReplies) StatusSuccess else TextMuted
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "Connect Gmail",
                        "Token Manager",
                        "Check connected apps",
                        "Draft email",
                        "Create calendar event",
                        "Find document",
                        "Run automation",
                        "Build APK"
                    ).forEach { cmd ->
                        AssistChip(
                            onClick = { dispatchCommand(cmd) },
                            label = { Text(cmd, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                if (isListening || !voiceFeedback.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (isListening) "Listening... speak in Hindi, Hinglish, or English." else voiceFeedback.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isListening) BrandBlueBright else TextSecondary
                    )
                }
                if (queuedCount > 0 || state.isExecutingQueue) {
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (state.isExecutingQueue) {
                            OutlinedButton(
                                onClick = onCancelRun,
                                modifier = Modifier.weight(1f).testTag("manager_cancel_button")
                            ) {
                                Icon(Icons.Outlined.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Cancel Run")
                            }
                        } else {
                            FilledTonalButton(
                                onClick = onRunQueue,
                                modifier = Modifier.weight(1f).testTag("manager_run_queue_button")
                            ) {
                                Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Run Queued ($queuedCount)")
                            }
                        }
                    }
                }
            }
        }

        if (state.errorMessage.isNotBlank()) {
            item { ErrorBanner(state.errorMessage) }
        }

        if (state.statusBanner.isNotBlank()) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = BrandBlueDim.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, BrandBlue.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Outlined.Info, contentDescription = null, tint = BrandBlueBright, modifier = Modifier.size(18.dp))
                        Text(state.statusBanner, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                    }
                }
            }
        }

        if (state.activeStreamingAgent.isNotBlank() && state.streamingOutput.isNotBlank()) {
            item {
                WorkforceCard(containerColor = SurfaceElevated, borderColor = BrandViolet.copy(alpha = 0.7f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusPill("STREAMING", BrandVioletBright)
                        Text(state.activeStreamingAgent, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(state.streamingOutput, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            }
        }

        if (awaitingCount > 0) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = StatusWarningContainer.copy(alpha = 0.4f),
                    border = BorderStroke(1.dp, StatusWarning.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("$awaitingCount task(s) paused awaiting human approval.", style = MaterialTheme.typography.bodySmall, color = TextPrimary, modifier = Modifier.weight(1f))
                        TextButton(onClick = onOpenApprovals) { Text("Review") }
                    }
                }
            }
        }

        state.lastPlan?.let { plan ->
            item {
                WorkforceCard(borderColor = BrandViolet.copy(alpha = 0.45f)) {
                    Text("Latest Execution Plan (${plan.modelUsed})", style = MaterialTheme.typography.titleSmall, color = BrandVioletBright)
                    Spacer(Modifier.height(6.dp))
                    Text(plan.summary, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                    if (plan.assumptions.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text("Logged Assumptions (Unverified):", style = MaterialTheme.typography.labelMedium, color = StatusWarning)
                        plan.assumptions.forEach { a ->
                            Text("• $a", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }
                }
            }
        }

        item { SectionHeader("Orchestrated Queue", "${tasks.size} total tasks in Firestore") }

        if (tasks.isEmpty()) {
            item {
                EmptyStatePanel(
                    title = "Ready for your objective",
                    message = "Manager AI will break your goal into tasks, assign specialists, and flag risky actions for approval.",
                    icon = Icons.Outlined.AutoAwesome
                )
            }
        } else {
            items(tasks.take(12), key = { it.id }) { task ->
                TaskRowCard(
                    task = task,
                    onRun = { onRunTask(task) },
                    onCancel = {},
                    onDelete = {},
                    compact = true
                )
            }
        }
    }
}

@Composable
fun TaskManagerScreen(
    tasks: List<TaskRecord>,
    agents: List<AgentRecord>,
    onRunTask: (TaskRecord) -> Unit,
    onRunQueue: () -> Unit,
    onCreateTask: (String, String, AgentRecord?, TaskPriority, Boolean) -> Unit,
    onCancelTask: (String) -> Unit,
    onDeleteTask: (String) -> Unit
) {
    var filter by remember { mutableStateOf("ALL") }
    var showCreate by remember { mutableStateOf(false) }

    val filtered = remember(tasks, filter) {
        if (filter == "ALL") tasks else tasks.filter { it.status == filter }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Task Manager",
                subtitle = "${tasks.size} persisted tasks",
                trailing = {
                    Row {
                        IconButton(onClick = onRunQueue, modifier = Modifier.testTag("tasks_run_all_button")) {
                            Icon(Icons.Outlined.PlayCircle, contentDescription = "Run queued tasks", tint = BrandBlueBright)
                        }
                        IconButton(onClick = { showCreate = true }, modifier = Modifier.testTag("tasks_add_button")) {
                            Icon(Icons.Outlined.AddTask, contentDescription = "Create manual task", tint = TextPrimary)
                        }
                    }
                }
            )
        }

        item {
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("ALL", "QUEUED", "RUNNING", "WAITING_APPROVAL", "COMPLETED", "FAILED", "CANCELLED").forEach { st ->
                    FilterChip(
                        selected = filter == st,
                        onClick = { filter = st },
                        label = { Text(st.replace("_", " ")) }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStatePanel(
                    title = "No tasks match",
                    message = "Create a manual task or ask Manager AI to plan one.",
                    icon = Icons.Outlined.TaskAlt,
                    actionLabel = "Add Task",
                    onAction = { showCreate = true }
                )
            }
        } else {
            items(filtered, key = { it.id }) { task ->
                TaskRowCard(
                    task = task,
                    onRun = { onRunTask(task) },
                    onCancel = { onCancelTask(task.id) },
                    onDelete = { onDeleteTask(task.id) },
                    compact = false
                )
            }
        }
    }

    if (showCreate) {
        CreateTaskDialog(
            agents = agents,
            onDismiss = { showCreate = false },
            onCreate = { title, desc, agent, prio, needsApproval ->
                onCreateTask(title, desc, agent, prio, needsApproval)
                showCreate = false
            }
        )
    }
}

@Composable
private fun TaskRowCard(
    task: TaskRecord,
    onRun: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    compact: Boolean
) {
    val statusColor = when (safeEnum(task.status, TaskStatus.PENDING)) {
        TaskStatus.COMPLETED -> StatusSuccess
        TaskStatus.RUNNING -> BrandBlueBright
        TaskStatus.WAITING_APPROVAL -> StatusWarning
        TaskStatus.FAILED -> StatusError
        TaskStatus.CANCELLED -> TextMuted
        TaskStatus.QUEUED, TaskStatus.PENDING -> BrandVioletBright
    }

    WorkforceCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            StatusPill(task.status.replace("_", " "), statusColor)
            Text(task.priority, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        }
        Spacer(Modifier.height(8.dp))
        Text(task.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(2.dp))
        Text("Assigned: ${task.agentName.ifBlank { "Unassigned" }} • Retries: ${task.retryCount} • Tokens: ${task.tokensUsed}", style = MaterialTheme.typography.labelSmall, color = BrandBlueBright)
        if (task.description.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(task.description, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        if (task.dependencies.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text("Depends on: ${task.dependencies.joinToString(", ")}", style = MaterialTheme.typography.labelSmall, color = StatusWarning)
        }
        if (task.output.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Surface(shape = RoundedCornerShape(10.dp), color = SurfaceElevated, modifier = Modifier.fillMaxWidth()) {
                Text(task.output.take(if (compact) 280 else 1400), style = MaterialTheme.typography.bodySmall, color = TextPrimary, modifier = Modifier.padding(10.dp))
            }
        }
        if (task.errorMessage.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            ErrorBanner(task.errorMessage)
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (task.status == TaskStatus.QUEUED.name || task.status == TaskStatus.PENDING.name || task.status == TaskStatus.FAILED.name || task.status == TaskStatus.CANCELLED.name) {
                FilledTonalButton(onClick = onRun, modifier = Modifier.testTag("run_task_${task.id}")) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (task.status == TaskStatus.FAILED.name) "Retry" else "Run")
                }
            }
            if (!compact && (task.status == TaskStatus.QUEUED.name || task.status == TaskStatus.RUNNING.name)) {
                TextButton(onClick = onCancel) { Text("Cancel") }
            }
            if (!compact) {
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onDelete) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete task", tint = TextMuted)
                }
            }
        }
    }
}

@Composable
private fun CreateTaskDialog(
    agents: List<AgentRecord>,
    onDismiss: () -> Unit,
    onCreate: (String, String, AgentRecord?, TaskPriority, Boolean) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var selectedAgent by remember { mutableStateOf(agents.firstOrNull { it.enabled }) }
    var priority by remember { mutableStateOf(TaskPriority.MEDIUM) }
    var needsApproval by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Manual Task") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Instructions") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TaskPriority.entries.forEach { p ->
                        FilterChip(selected = priority == p, onClick = { priority = p }, label = { Text(p.name) })
                    }
                }
                if (agents.isNotEmpty()) {
                    Text("Assign agent:", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        agents.filter { it.enabled }.forEach { ag ->
                            FilterChip(selected = selectedAgent?.id == ag.id, onClick = { selectedAgent = ag }, label = { Text(ag.name) })
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = needsApproval, onCheckedChange = { needsApproval = it })
                    Text("Require human approval before run", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = { if (title.isNotBlank()) onCreate(title, desc, selectedAgent, priority, needsApproval) }) {
                Text("Create")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun CommunicationScreen(messages: List<AgentMessageRecord>) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader("Communication Centre", "Structured inter-agent message log")
        }
        if (messages.isEmpty()) {
            item {
                EmptyStatePanel(
                    title = "No messages exchanged yet",
                    message = "All Manager AI assignments, agent responses, and errors appear here with full context.",
                    icon = Icons.Outlined.Forum
                )
            }
        } else {
            items(messages, key = { it.id }) { msg ->
                val color = when (safeEnum(msg.messageType, MessageType.UPDATE)) {
                    MessageType.ERROR -> StatusError
                    MessageType.APPROVAL_REQUEST -> StatusWarning
                    MessageType.TASK_REQUEST -> BrandBlueBright
                    MessageType.RESPONSE -> StatusSuccess
                    else -> BrandVioletBright
                }
                WorkforceCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        StatusPill(msg.messageType.replace("_", " "), color)
                        Text(msg.status, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("${msg.sender}  →  ${msg.receiver}", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    if (msg.inputContext.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text("Context: ${msg.inputContext.take(300)}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                    if (msg.responseContent.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Surface(shape = RoundedCornerShape(10.dp), color = SurfaceElevated, modifier = Modifier.fillMaxWidth()) {
                            Text(msg.responseContent.take(600), style = MaterialTheme.typography.bodySmall, color = TextPrimary, modifier = Modifier.padding(10.dp))
                        }
                    }
                }
            }
        }
    }
}
