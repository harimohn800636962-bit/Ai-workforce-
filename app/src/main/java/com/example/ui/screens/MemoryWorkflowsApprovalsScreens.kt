package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.*

@Composable
fun SharedMemoryScreen(
    memories: List<MemoryRecord>,
    onSaveMemory: (MemoryRecord) -> Unit,
    onDeleteMemory: (String) -> Unit
) {
    val context = LocalContext.current
    var categoryFilter by remember { mutableStateOf("ALL") }
    var showAdd by remember { mutableStateOf(false) }

    val filtered = remember(memories, categoryFilter) {
        if (categoryFilter == "ALL") memories else memories.filter { it.category == categoryFilter }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Shared Memory & Knowledge",
                subtitle = "${memories.count { it.verified }} verified • ${memories.count { !it.verified }} unverified / assumptions",
                trailing = {
                    Row {
                        IconButton(onClick = {
                            val text = memories.joinToString("\n\n") {
                                "[${if (it.verified) "VERIFIED" else "UNVERIFIED"} | ${it.category}] ${it.title}\n${it.content}\nSource: ${it.sourceRef}"
                            }
                            sharePlainText(context, "AI Workforce Shared Memory", text)
                        }) {
                            Icon(Icons.Outlined.FileUpload, contentDescription = "Export memory", tint = BrandBlueBright)
                        }
                        IconButton(onClick = { showAdd = true }, modifier = Modifier.testTag("memory_add_button")) {
                            Icon(Icons.Outlined.AddCircleOutline, contentDescription = "Add memory", tint = TextPrimary)
                        }
                    }
                }
            )
        }

        item {
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (listOf("ALL") + MemoryCategory.entries.map { it.name }).forEach { c ->
                    FilterChip(selected = categoryFilter == c, onClick = { categoryFilter = c }, label = { Text(c.replace("_", " ")) })
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStatePanel(
                    title = "No memory entries yet",
                    message = "Verified facts and unverified assumptions stay strictly separated so AI never silently treats guesses as truth.",
                    icon = Icons.Outlined.Psychology,
                    actionLabel = "Add Entry",
                    onAction = { showAdd = true }
                )
            }
        } else {
            items(filtered, key = { it.id }) { mem ->
                WorkforceCard(borderColor = if (mem.verified) StatusSuccess.copy(alpha = 0.45f) else BorderSubtle) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        StatusPill(
                            text = if (mem.verified) "VERIFIED" else mem.category.replace("_", " "),
                            color = if (mem.verified) StatusSuccess else StatusWarning
                        )
                        Text("By ${mem.createdBy}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(mem.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Spacer(Modifier.height(4.dp))
                    Text(mem.content, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    if (mem.sourceRef.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text("Source: ${mem.sourceRef}", style = MaterialTheme.typography.labelSmall, color = BrandBlueBright)
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { onSaveMemory(mem.copy(verified = !mem.verified)) }) {
                            Text(if (mem.verified) "Mark Unverified" else "Mark Verified")
                        }
                        TextButton(onClick = { onDeleteMemory(mem.id) }) {
                            Text("Delete", color = StatusError)
                        }
                    }
                }
            }
        }
    }

    if (showAdd) {
        var title by remember { mutableStateOf("") }
        var content by remember { mutableStateOf("") }
        var source by remember { mutableStateOf("") }
        var category by remember { mutableStateOf(MemoryCategory.VERIFIED_FACT) }
        var verified by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Add Memory Entry") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true)
                    OutlinedTextField(value = content, onValueChange = { content = it }, label = { Text("Content") }, minLines = 3)
                    OutlinedTextField(value = source, onValueChange = { source = it }, label = { Text("Source Reference") }, singleLine = true)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MemoryCategory.entries.forEach { cat ->
                            FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat.name.replace("_", " ")) })
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = verified, onCheckedChange = { verified = it })
                        Text("Human-verified fact", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (title.isNotBlank() && content.isNotBlank()) {
                        onSaveMemory(MemoryRecord(category = category.name, title = title, content = content, sourceRef = source, createdBy = "User", verified = verified))
                        showAdd = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun WorkflowsScreen(
    workflows: List<WorkflowRecord>,
    onSaveWorkflow: (WorkflowRecord) -> Unit,
    onRunWorkflow: (WorkflowRecord) -> Unit,
    onDeleteWorkflow: (String) -> Unit
) {
    var showCreate by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Workflow Automation",
                subtitle = "Triggers, conditions, agent steps, approval gates & outputs",
                trailing = {
                    IconButton(onClick = { showCreate = true }, modifier = Modifier.testTag("workflow_add_button")) {
                        Icon(Icons.Outlined.AddCircleOutline, contentDescription = "Create workflow", tint = TextPrimary)
                    }
                }
            )
        }

        items(workflows, key = { it.id }) { wf ->
            val statusColor = when (safeEnum(wf.status, WorkflowStatus.DRAFT)) {
                WorkflowStatus.ACTIVE -> StatusSuccess
                WorkflowStatus.PAUSED -> StatusWarning
                WorkflowStatus.DRAFT -> TextMuted
            }
            WorkforceCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(wf.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text("${wf.triggerType} • ${wf.scheduleLabel} • Runs: ${wf.runCount}", style = MaterialTheme.typography.labelSmall, color = BrandBlueBright)
                    }
                    StatusPill(wf.status, statusColor)
                }
                Spacer(Modifier.height(6.dp))
                Text(wf.description, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Spacer(Modifier.height(10.dp))

                // Visual node pipeline
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    wf.stepTitles.forEachIndexed { idx, stepTitle ->
                        val kind = wf.stepKinds.getOrElse(idx) { "ACTION" }
                        val nodeColor = when (kind.uppercase()) {
                            "TRIGGER" -> BrandBlueBright
                            "APPROVAL" -> StatusWarning
                            "CONDITION" -> BrandVioletBright
                            "OUTPUT" -> StatusSuccess
                            else -> StatusCyan
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = nodeColor.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, nodeColor.copy(alpha = 0.5f))
                        ) {
                            Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                Text(kind, style = MaterialTheme.typography.labelSmall, color = nodeColor)
                                Text(stepTitle, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                            }
                        }
                        if (idx < wf.stepTitles.lastIndex) {
                            Box(Modifier.width(12.dp).height(2.dp).clip(RoundedCornerShape(2.dp)).background(BorderGlow))
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("Last status: ${wf.lastRunStatus}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { onRunWorkflow(wf) }, modifier = Modifier.testTag("run_wf_${wf.id}")) {
                        Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Run Manually")
                    }
                    TextButton(onClick = {
                        val next = if (wf.status == WorkflowStatus.PAUSED.name) WorkflowStatus.ACTIVE else WorkflowStatus.PAUSED
                        onSaveWorkflow(wf.copy(status = next.name))
                    }) { Text(if (wf.status == WorkflowStatus.PAUSED.name) "Resume" else "Pause") }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { onDeleteWorkflow(wf.id) }) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete workflow", tint = TextMuted)
                    }
                }
            }
        }
    }

    if (showCreate) {
        var name by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var stepsText by remember { mutableStateOf("Receive Trigger\nRun Research Agent\nHuman Approval\nPublish Output") }
        var includeApproval by remember { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text("Create Workflow") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Workflow Name") }, singleLine = true)
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, maxLines = 2)
                    OutlinedTextField(value = stepsText, onValueChange = { stepsText = it }, label = { Text("Steps (one per line)") }, minLines = 3)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = includeApproval, onCheckedChange = { includeApproval = it })
                        Text("Include mandatory approval gate", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        val titles = stepsText.lines().map { it.trim() }.filter { it.isNotBlank() }.take(15)
                        val kinds = titles.mapIndexed { i, t ->
                            when {
                                i == 0 -> "TRIGGER"
                                includeApproval && t.contains("approv", true) -> "APPROVAL"
                                i == titles.lastIndex -> "OUTPUT"
                                else -> "AGENT"
                            }
                        }
                        onSaveWorkflow(WorkflowRecord(
                            name = name, description = desc, triggerType = WorkflowTrigger.MANUAL.name,
                            scheduleLabel = "Manual trigger", status = WorkflowStatus.ACTIVE.name,
                            stepTitles = titles, stepKinds = kinds
                        ))
                        showCreate = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun ApprovalsScreen(
    approvals: List<ApprovalRecord>,
    onDecide: (ApprovalRecord, ApprovalStatus, String) -> Unit
) {
    val pending = approvals.filter { it.status == ApprovalStatus.PENDING.name }
    val history = approvals.filter { it.status != ApprovalStatus.PENDING.name }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader("Human Approval Centre", "${pending.size} pending • Agents cannot self-approve actions")
        }

        if (pending.isEmpty()) {
            item {
                EmptyStatePanel(
                    title = "No pending approvals",
                    message = "High-impact external actions proposed by agents will pause here for your explicit sign-off.",
                    icon = Icons.Outlined.VerifiedUser
                )
            }
        } else {
            items(pending, key = { it.id }) { apr ->
                var note by remember { mutableStateOf("") }
                val riskColor = when (safeEnum(apr.riskLevel, RiskLevel.MEDIUM)) {
                    RiskLevel.CRITICAL, RiskLevel.HIGH -> StatusError
                    RiskLevel.MEDIUM -> StatusWarning
                    RiskLevel.LOW -> BrandBlueBright
                }
                WorkforceCard(borderColor = riskColor.copy(alpha = 0.6f)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        StatusPill("${apr.riskLevel} RISK", riskColor)
                        Text(apr.agentName, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(apr.actionTitle, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Spacer(Modifier.height(4.dp))
                    Text(apr.actionDescription, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    if (apr.riskDetails.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text("Risk impact: ${apr.riskDetails}", style = MaterialTheme.typography.labelSmall, color = riskColor)
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Decision note (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { onDecide(apr, ApprovalStatus.APPROVED, note.ifBlank { "Approved by owner" }) },
                            colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess),
                            modifier = Modifier.weight(1f).testTag("approve_${apr.id}")
                        ) {
                            Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Approve")
                        }
                        OutlinedButton(
                            onClick = { onDecide(apr, ApprovalStatus.REJECTED, note.ifBlank { "Rejected by owner" }) },
                            modifier = Modifier.weight(1f).testTag("reject_${apr.id}")
                        ) {
                            Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(18.dp), tint = StatusError)
                            Spacer(Modifier.width(6.dp))
                            Text("Reject", color = StatusError)
                        }
                    }
                }
            }
        }

        if (history.isNotEmpty()) {
            item { SectionHeader("Decision History", "Immutable terminal records") }
            items(history, key = { it.id }) { apr ->
                val color = if (apr.status == ApprovalStatus.APPROVED.name) StatusSuccess else StatusError
                WorkforceCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(apr.actionTitle, style = MaterialTheme.typography.titleSmall, color = TextPrimary, modifier = Modifier.weight(1f))
                        StatusPill(apr.status, color)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("Decided by: ${apr.decidedBy.ifBlank { "Owner" }}", style = MaterialTheme.typography.labelSmall, color = BrandBlueBright)
                    if (apr.decisionNote.isNotBlank()) {
                        Text("Note: ${apr.decisionNote}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                }
            }
        }
    }
}

@Composable
fun MonitorScreen(
    agents: List<AgentRecord>,
    tasks: List<TaskRecord>,
    providers: List<ProviderRecord>,
    events: List<ExecutionEventRecord>
) {
    val running = tasks.count { it.status == TaskStatus.RUNNING.name }
    val completed = tasks.count { it.status == TaskStatus.COMPLETED.name }
    val failed = tasks.count { it.status == TaskStatus.FAILED.name }
    val tokens = providers.sumOf { it.totalTokens }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { SectionHeader("Execution Monitor", "Live telemetry from backend state") }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile("Running", "$running", Icons.Outlined.Sync, BrandBlueBright, Modifier.weight(1f))
                MetricTile("Completed", "$completed", Icons.Outlined.CheckCircle, StatusSuccess, Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile("Failed", "$failed", Icons.Outlined.ErrorOutline, StatusError, Modifier.weight(1f))
                MetricTile("Tokens Est.", "$tokens", Icons.Outlined.DataUsage, BrandVioletBright, Modifier.weight(1f))
            }
        }
        item {
            WorkforceCard {
                Text("Agent Readiness", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                Spacer(Modifier.height(8.dp))
                agents.forEach { a ->
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(a.name, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                        Text("${a.tasksCompleted} ok / ${a.tasksFailed} fail • ${a.avgLatencyMs}ms", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                }
            }
        }
        item { SectionHeader("Recent Event Timeline", "${events.size} events logged") }
        items(events, key = { it.id }) { ev ->
            val color = when (safeEnum(ev.severity, EventSeverity.INFO)) {
                EventSeverity.SUCCESS -> StatusSuccess
                EventSeverity.WARNING -> StatusWarning
                EventSeverity.ERROR -> StatusError
                EventSeverity.INFO -> BrandBlueBright
            }
            WorkforceCard {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    StatusPill(ev.eventType, color)
                    Text(ev.actor, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }
                Spacer(Modifier.height(4.dp))
                Text(ev.summary, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
            }
        }
    }
}
