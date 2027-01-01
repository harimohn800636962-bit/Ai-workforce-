package com.example.ui.screens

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
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.ui.FactoryUiState
import com.example.ui.components.*
import com.example.ui.theme.*
import org.json.JSONArray
import org.json.JSONObject

@Composable
fun AgentLibraryScreen(
    agents: List<AgentRecord>,
    factoryState: FactoryUiState,
    onGenerateAgent: (String) -> Unit,
    onActivateDraft: (AgentRecord) -> Unit,
    onClearFactory: () -> Unit,
    onCloneAgent: (AgentRecord) -> Unit,
    onTestAgent: (AgentRecord, String) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var factoryPrompt by remember { mutableStateOf("") }
    var testingAgent by remember { mutableStateOf<AgentRecord?>(null) }

    val categories = remember(agents) { listOf("All") + agents.map { it.category }.distinct().sorted() }
    val filtered = remember(agents, search, selectedCategory) {
        agents.filter { a ->
            val catOk = selectedCategory == "All" || a.category == selectedCategory
            val q = search.trim().lowercase()
            val qOk = q.isBlank() || a.name.lowercase().contains(q) || a.role.lowercase().contains(q) ||
                a.capabilities.any { it.lowercase().contains(q) } || a.tags.any { it.lowercase().contains(q) }
            catOk && qOk
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader("Agent Library & Factory", "Browse, search, test, clone, or generate new AI agents")
        }

        // Agent Factory card
        item {
            WorkforceCard(borderColor = BrandViolet.copy(alpha = 0.6f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.AutoFixHigh, contentDescription = null, tint = BrandVioletBright)
                    Text("Agent Factory", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                }
                Spacer(Modifier.height(6.dp))
                Text("Describe a specialized role. AI will generate a validated least-privilege agent definition for you to review before activating.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = factoryPrompt,
                    onValueChange = { factoryPrompt = it },
                    placeholder = { Text("e.g., Legal Compliance Reviewer who checks privacy risks without giving formal legal advice.") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("factory_prompt_input")
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { onGenerateAgent(factoryPrompt) },
                    enabled = !factoryState.isGenerating && factoryPrompt.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = BrandViolet),
                    modifier = Modifier.testTag("factory_generate_button")
                ) {
                    if (factoryState.isGenerating) {
                        CircularProgressIndicator(Modifier.size(18.dp), color = androidx.compose.ui.graphics.Color.White, strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Generating...")
                    } else {
                        Text("Generate Agent Definition")
                    }
                }

                if (factoryState.errorMessage.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    ErrorBanner(factoryState.errorMessage)
                }

                factoryState.generatedDraft?.let { draft ->
                    Spacer(Modifier.height(10.dp))
                    Surface(shape = RoundedCornerShape(12.dp), color = SurfaceElevated, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(draft.name, style = MaterialTheme.typography.titleSmall, color = BrandBlueBright)
                            Text("${draft.role} • ${draft.category}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            Text(draft.description, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                            Text("Permissions: ${draft.permissions.joinToString(", ")}", style = MaterialTheme.typography.labelSmall, color = StatusWarning)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = {
                                    onActivateDraft(AgentRecord(
                                        name = draft.name, role = draft.role, category = draft.category,
                                        description = draft.description, capabilities = draft.capabilities,
                                        tags = draft.tags, systemInstructions = draft.systemInstructions,
                                        tools = draft.tools, permissions = draft.permissions, enabled = true
                                    ))
                                    onClearFactory()
                                    factoryPrompt = ""
                                }) { Text("Validate & Register") }
                                TextButton(onClick = onClearFactory) { Text("Discard") }
                            }
                        }
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                placeholder = { Text("Search by name, capability, or tag") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("library_search_input")
            )
        }

        item {
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                categories.forEach { cat ->
                    FilterChip(selected = selectedCategory == cat, onClick = { selectedCategory = cat }, label = { Text(cat) })
                }
            }
        }

        items(filtered, key = { it.id }) { agent ->
            WorkforceCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(agent.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text("${agent.role} • ${agent.category}", style = MaterialTheme.typography.labelSmall, color = BrandBlueBright)
                    }
                    StatusPill(if (agent.enabled) "ENABLED" else "DISABLED", if (agent.enabled) StatusSuccess else TextMuted)
                }
                Spacer(Modifier.height(6.dp))
                Text(agent.description, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Spacer(Modifier.height(6.dp))
                Text("Capabilities: ${agent.capabilities.joinToString(" • ")}", style = MaterialTheme.typography.labelSmall, color = TextPrimary)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { testingAgent = agent }) {
                        Icon(Icons.Outlined.Science, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Test")
                    }
                    OutlinedButton(onClick = { onCloneAgent(agent) }) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Clone")
                    }
                }
            }
        }
    }

    testingAgent?.let { agent ->
        var testInput by remember { mutableStateOf("Provide a 3-bullet demonstration of how you approach a project.") }
        AlertDialog(
            onDismissRequest = { testingAgent = null },
            title = { Text("Test ${agent.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = testInput, onValueChange = { testInput = it }, label = { Text("Test Prompt") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    if (factoryState.isTesting) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (factoryState.testOutput.isNotBlank()) {
                        Surface(shape = RoundedCornerShape(10.dp), color = SurfaceElevated, modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp)) {
                            Text(factoryState.testOutput.take(1200), style = MaterialTheme.typography.bodySmall, color = TextPrimary, modifier = Modifier.padding(10.dp))
                        }
                    }
                    if (factoryState.errorMessage.isNotBlank()) ErrorBanner(factoryState.errorMessage)
                }
            },
            confirmButton = {
                Button(onClick = { onTestAgent(agent, testInput) }, enabled = !factoryState.isTesting) {
                    Text("Run Live Test")
                }
            },
            dismissButton = { TextButton(onClick = { testingAgent = null }) { Text("Close") } }
        )
    }
}

@Composable
fun AgentRegistryScreen(
    agents: List<AgentRecord>,
    onSaveAgent: (AgentRecord) -> Unit,
    onToggleAgent: (String, Boolean) -> Unit,
    onDeleteAgent: (String) -> Unit
) {
    val context = LocalContext.current
    var editingAgent by remember { mutableStateOf<AgentRecord?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Agent Registry",
                subtitle = "${agents.count { it.enabled }} active • ${agents.size} registered dynamically",
                trailing = {
                    Row {
                        IconButton(onClick = {
                            val arr = JSONArray()
                            agents.forEach { a ->
                                arr.put(JSONObject().apply {
                                    put("name", a.name); put("role", a.role); put("category", a.category)
                                    put("description", a.description); put("modelName", a.modelName)
                                    put("systemInstructions", a.systemInstructions)
                                })
                            }
                            sharePlainText(context, "AI Workforce Agents JSON", arr.toString(2))
                        }) {
                            Icon(Icons.Outlined.FileUpload, contentDescription = "Export agents JSON", tint = BrandBlueBright)
                        }
                        IconButton(
                            onClick = { editingAgent = AgentRecord(enabled = true, permissions = listOf("READ_MEMORY")) },
                            modifier = Modifier.testTag("registry_add_agent")
                        ) {
                            Icon(Icons.Outlined.AddCircleOutline, contentDescription = "Add agent", tint = TextPrimary)
                        }
                    }
                }
            )
        }

        items(agents, key = { it.id }) { agent ->
            WorkforceCard {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(agent.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text("${agent.role} • ${agent.modelName}", style = MaterialTheme.typography.labelSmall, color = BrandBlueBright)
                    }
                    Switch(
                        checked = agent.enabled,
                        onCheckedChange = { onToggleAgent(agent.id, it) }
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text("Completed: ${agent.tasksCompleted} • Failed: ${agent.tasksFailed} • Avg Latency: ${agent.avgLatencyMs}ms", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                Text("Permissions: ${agent.permissions.joinToString(", ")}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { editingAgent = agent }) { Text("Edit Config") }
                    TextButton(onClick = { onDeleteAgent(agent.id) }) { Text("Delete", color = StatusError) }
                }
            }
        }
    }

    editingAgent?.let { original ->
        var name by remember { mutableStateOf(original.name) }
        var role by remember { mutableStateOf(original.role) }
        var category by remember { mutableStateOf(original.category) }
        var modelName by remember { mutableStateOf(original.modelName) }
        var instructions by remember { mutableStateOf(original.systemInstructions) }
        var desc by remember { mutableStateOf(original.description) }

        AlertDialog(
            onDismissRequest = { editingAgent = null },
            title = { Text(if (original.id.isBlank()) "Register Agent" else "Edit ${original.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(value = role, onValueChange = { role = it }, label = { Text("Role") }, singleLine = true)
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category") }, singleLine = true)
                    OutlinedTextField(value = modelName, onValueChange = { modelName = it }, label = { Text("Model") }, singleLine = true)
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, maxLines = 2)
                    OutlinedTextField(value = instructions, onValueChange = { instructions = it }, label = { Text("System Instructions") }, minLines = 3, maxLines = 5)
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        onSaveAgent(original.copy(name = name, role = role, category = category, modelName = modelName, description = desc, systemInstructions = instructions))
                        editingAgent = null
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editingAgent = null }) { Text("Cancel") } }
        )
    }
}

@Composable
fun AgentTeamsScreen(
    teams: List<TeamRecord>,
    agents: List<AgentRecord>,
    onSaveTeam: (TeamRecord) -> Unit,
    onDeleteTeam: (String) -> Unit
) {
    var editingTeam by remember { mutableStateOf<TeamRecord?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Agent Teams",
                subtitle = "${teams.size} specialized squads",
                trailing = {
                    IconButton(onClick = { editingTeam = TeamRecord() }, modifier = Modifier.testTag("teams_add_button")) {
                        Icon(Icons.Outlined.GroupAdd, contentDescription = "Create team", tint = TextPrimary)
                    }
                }
            )
        }
        items(teams, key = { it.id }) { team ->
            val memberNames = team.agentIds.mapNotNull { id -> agents.firstOrNull { it.id == id }?.name }
            WorkforceCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(team.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text(team.focusArea, style = MaterialTheme.typography.labelSmall, color = BrandVioletBright)
                    }
                    StatusPill("${team.agentIds.size} AGENTS", BrandBlueBright)
                }
                Spacer(Modifier.height(6.dp))
                Text(team.description, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Spacer(Modifier.height(6.dp))
                Text(memberNames.joinToString(" • ").ifBlank { "No members assigned" }, style = MaterialTheme.typography.labelSmall, color = TextPrimary)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { editingTeam = team }) { Text("Edit Members") }
                    TextButton(onClick = { onDeleteTeam(team.id) }) { Text("Delete", color = StatusError) }
                }
            }
        }
    }

    editingTeam?.let { original ->
        var name by remember { mutableStateOf(original.name) }
        var focus by remember { mutableStateOf(original.focusArea) }
        var desc by remember { mutableStateOf(original.description) }
        var selectedIds by remember { mutableStateOf(original.agentIds.toSet()) }
        AlertDialog(
            onDismissRequest = { editingTeam = null },
            title = { Text(if (original.id.isBlank()) "Create Team" else "Edit ${original.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Team Name") }, singleLine = true)
                    OutlinedTextField(value = focus, onValueChange = { focus = it }, label = { Text("Focus Area") }, singleLine = true)
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, maxLines = 2)
                    Text("Members:", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        agents.forEach { a ->
                            FilterChip(
                                selected = a.id in selectedIds,
                                onClick = { selectedIds = if (a.id in selectedIds) selectedIds - a.id else selectedIds + a.id },
                                label = { Text(a.name) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        onSaveTeam(original.copy(name = name, focusArea = focus, description = desc, agentIds = selectedIds.toList()))
                        editingTeam = null
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editingTeam = null }) { Text("Cancel") } }
        )
    }
}
