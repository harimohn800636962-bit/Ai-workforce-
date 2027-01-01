package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import com.example.core.AutoApiDiscoveryEngine
import com.example.core.DiscoveryResult
import com.example.core.SecureTokenVault
import com.example.core.UniversalAppSpec
import com.example.core.UniversalConnectorCatalog
import com.example.data.ConnectorRecord
import com.example.data.ConnectorStatus
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun ConnectHubScreen(
    connectors: List<ConnectorRecord>,
    initialSearch: String = "",
    onOpenTokenManager: () -> Unit,
    onOpenProjectsFiles: () -> Unit,
    onUpdateConnectorStatus: (ConnectorRecord, String, Boolean, List<String>) -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val vault = remember(context) { SecureTokenVault(context) }

    var searchQuery by remember(initialSearch) { mutableStateOf(initialSearch) }
    var verifyingId by remember { mutableStateOf<String?>(null) }
    val results = remember { mutableStateMapOf<String, DiscoveryResult>() }
    var expandedToolsId by remember { mutableStateOf<String?>(null) }
    var emailDraftDialog by remember { mutableStateOf(false) }
    var calendarDraftDialog by remember { mutableStateOf(false) }

    val apps = remember(searchQuery) { UniversalConnectorCatalog.search(searchQuery) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Universal App Connect",
                subtitle = "Search official integrations, verify live APIs, and discover tools"
            )
        }
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search Gmail, GitHub, Drive, Calendar, Slack, Notion, MCP...") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Outlined.Clear, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("connect_hub_search")
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = onOpenTokenManager, modifier = Modifier.testTag("hub_open_token_manager")) {
                    Icon(Icons.Outlined.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Token Manager")
                }
                OutlinedButton(onClick = { emailDraftDialog = true }, modifier = Modifier.testTag("hub_email_draft")) {
                    Icon(Icons.Outlined.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Email Draft")
                }
                OutlinedButton(onClick = { calendarDraftDialog = true }, modifier = Modifier.testTag("hub_calendar_draft")) {
                    Icon(Icons.Outlined.Event, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Event Draft")
                }
            }
        }
        items(apps, key = { it.id }) { spec ->
            val backingConnector = connectors.firstOrNull { it.id == spec.connectorId }
            val result = results[spec.id]
            val isLocallyConnected = backingConnector?.status == ConnectorStatus.CONNECTED.name
            val hasToken = spec.tokenVaultSlotId?.let { vault.hasToken(it) } ?: false
            val pillLabel = result?.statusLabel ?: when {
                isLocallyConnected -> "CONNECTED"
                hasToken -> "TOKEN SAVED"
                spec.supportsNativeDraftAction != null -> "DRAFT READY"
                else -> "NOT CONNECTED"
            }
            val pillColor = when {
                result?.connected == true || isLocallyConnected -> StatusSuccess
                pillLabel.contains("ERROR", true) -> StatusError
                hasToken || spec.supportsNativeDraftAction != null -> StatusWarning
                else -> TextMuted
            }

            WorkforceCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(spec.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text("${spec.category} • ${spec.authMethod}", style = MaterialTheme.typography.labelSmall, color = BrandBlueBright)
                    }
                    StatusPill(pillLabel, pillColor)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Scopes: ${spec.requiredScopes.joinToString(", ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
                if (result != null) {
                    Spacer(Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SurfaceElevated,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(result.message, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                            if (!result.manualStepRequired.isNullOrBlank() && !result.connected) {
                                Text("Required manual step:\n${result.manualStepRequired}", style = MaterialTheme.typography.labelSmall, color = StatusWarning)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = verifyingId != spec.id,
                        onClick = {
                            if (spec.id == "google_drive" && backingConnector?.endpointUrl?.startsWith("local://") == true) {
                                onOpenProjectsFiles()
                            } else {
                                verifyingId = spec.id
                                scope.launch {
                                    val res = AutoApiDiscoveryEngine.verifyConnection(
                                        spec = spec,
                                        vault = vault,
                                        proxyEndpointUrl = backingConnector?.endpointUrl.orEmpty()
                                            .takeUnless { it.startsWith("local://") }.orEmpty()
                                    )
                                    results[spec.id] = res
                                    if (backingConnector != null && res.connected && !backingConnector.endpointUrl.startsWith("local://")) {
                                        onUpdateConnectorStatus(
                                            backingConnector,
                                            backingConnector.endpointUrl.ifBlank { spec.defaultApiBaseUrl },
                                            true,
                                            backingConnector.allowedAgentIds
                                        )
                                    }
                                    onNotify("${spec.name}: ${res.statusLabel}")
                                    verifyingId = null
                                }
                            }
                        },
                        modifier = Modifier.testTag("connect_app_${spec.id}")
                    ) {
                        Text(if (verifyingId == spec.id) "Verifying..." else if (result?.connected == true) "Reconnect" else "Connect / Verify")
                    }
                    OutlinedButton(onClick = {
                        val opened = AutoApiDiscoveryEngine.openOfficialUrl(context, spec.oauthPortalUrl)
                        if (!opened) onNotify("Could not open browser for ${spec.name}.")
                    }) {
                        Text("Official Auth")
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        expandedToolsId = if (expandedToolsId == spec.id) null else spec.id
                    }) {
                        Text(if (expandedToolsId == spec.id) "Hide Tools" else "Tools (${spec.discoveredTools.size})")
                    }
                    TextButton(onClick = {
                        AutoApiDiscoveryEngine.openOfficialUrl(context, spec.officialDocsUrl)
                    }) {
                        Text("API Docs")
                    }
                    if (backingConnector != null && isLocallyConnected && !backingConnector.endpointUrl.startsWith("local://")) {
                        TextButton(onClick = {
                            onUpdateConnectorStatus(backingConnector, backingConnector.endpointUrl, false, backingConnector.allowedAgentIds)
                            results.remove(spec.id)
                            onNotify("${spec.name} disconnected.")
                        }) {
                            Text("Disconnect", color = StatusError)
                        }
                    }
                }
                if (expandedToolsId == spec.id) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        spec.discoveredTools.forEach { tool ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = SurfaceElevated,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(tool.name, style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                                        Text(tool.description, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                    }
                                    if (tool.requiresApproval) {
                                        StatusPill("APPROVAL", StatusWarning)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (emailDraftDialog) {
        var to by remember { mutableStateOf("") }
        var subject by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { emailDraftDialog = false },
            title = { Text("Compose Email Draft (Confirm)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = to, onValueChange = { to = it }, label = { Text("To") }, singleLine = true)
                    OutlinedTextField(value = subject, onValueChange = { subject = it }, label = { Text("Subject") }, singleLine = true)
                    OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("Body") }, minLines = 3)
                    Text("Opens Gmail / Mail app as a draft — you press Send manually.", style = MaterialTheme.typography.labelSmall, color = StatusWarning)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val ok = AutoApiDiscoveryEngine.openEmailDraft(context, to, subject, body)
                    onNotify(if (ok) "Email draft opened." else "No email app found on device.")
                    emailDraftDialog = false
                }) { Text("Open Draft") }
            },
            dismissButton = { TextButton(onClick = { emailDraftDialog = false }) { Text("Cancel") } }
        )
    }

    if (calendarDraftDialog) {
        var title by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var loc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { calendarDraftDialog = false },
            title = { Text("Create Calendar Event Draft") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Event Title") }, singleLine = true)
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Notes") }, minLines = 2)
                    OutlinedTextField(value = loc, onValueChange = { loc = it }, label = { Text("Location (optional)") }, singleLine = true)
                    Text("Opens Android Calendar so you review & save — zero background permissions.", style = MaterialTheme.typography.labelSmall, color = StatusWarning)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val ok = AutoApiDiscoveryEngine.openCalendarEventDraft(context, title.ifBlank { "AI Workforce Event" }, desc, loc)
                    onNotify(if (ok) "Calendar draft opened." else "No calendar app found on device.")
                    calendarDraftDialog = false
                }) { Text("Open Calendar") }
            },
            dismissButton = { TextButton(onClick = { calendarDraftDialog = false }) { Text("Cancel") } }
        )
    }
}
