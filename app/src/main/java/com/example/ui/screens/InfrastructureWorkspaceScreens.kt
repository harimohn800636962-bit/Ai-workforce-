package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.credentials.CredentialManager
import com.example.core.AppCheckTokenCheckResult
import com.example.core.AppCheckTokenState
import com.example.core.copyLocalDebugSecretToClipboard
import com.example.core.getAppCheckDiagnostics
import com.example.core.getAppSigningInfo
import com.example.core.probeAppCheckToken
import com.example.core.signOutUser
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.*
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

@Composable
fun ConnectorsScreen(
    connectors: List<ConnectorRecord>,
    agents: List<AgentRecord>,
    onUpdateConnector: (ConnectorRecord, String, Boolean, List<String>) -> Unit
) {
    var editing by remember { mutableStateOf<ConnectorRecord?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader("Tools & Connectors", "Honest connection states — no simulated API success")
        }
        items(connectors, key = { it.id }) { conn ->
            val color = when (safeEnum(conn.status, ConnectorStatus.NOT_CONFIGURED)) {
                ConnectorStatus.CONNECTED -> StatusSuccess
                ConnectorStatus.ERROR -> StatusError
                ConnectorStatus.DISCONNECTED -> StatusWarning
                ConnectorStatus.NOT_CONFIGURED -> TextMuted
            }
            WorkforceCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(conn.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text("${conn.connectorType} • ${conn.authType}", style = MaterialTheme.typography.labelSmall, color = BrandBlueBright)
                    }
                    StatusPill(conn.status.replace("_", " "), color)
                }
                Spacer(Modifier.height(6.dp))
                Text(conn.description, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Spacer(Modifier.height(4.dp))
                Text(conn.lastCheckedMessage, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                Spacer(Modifier.height(6.dp))
                TextButton(onClick = { editing = conn }) { Text("Configure") }
            }
        }
    }

    editing?.let { conn ->
        var endpoint by remember { mutableStateOf(conn.endpointUrl) }
        var enabled by remember { mutableStateOf(conn.status == ConnectorStatus.CONNECTED.name) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Configure ${conn.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = endpoint,
                        onValueChange = { endpoint = it },
                        label = { Text("HTTPS Proxy Endpoint") },
                        enabled = !conn.endpointUrl.startsWith("local://"),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        "Store OAuth tokens and external API keys only on your secure server-side proxy — never inside this Android APK.",
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusWarning
                    )
                    Text("Allowed Agents: ${conn.allowedAgentIds.mapNotNull { id -> agents.firstOrNull { it.id == id }?.name }.joinToString(", ").ifBlank { "None" }}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateConnector(conn, endpoint, enabled, conn.allowedAgentIds)
                    editing = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } }
        )
    }
}

@Composable
fun ProjectsFilesScreen(
    projects: List<ProjectRecord>,
    files: List<ProjectFileRecord>,
    onCreateProject: (String, String) -> Unit,
    onDeleteProject: (String) -> Unit,
    onImportFile: (Uri, String) -> Unit,
    onDeleteFile: (String) -> Unit
) {
    var showCreate by remember { mutableStateOf(false) }
    var activeProjectId by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImportFile(uri, activeProjectId)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Projects & Files",
                subtitle = "Zero-permission system document picker (TXT, MD, CSV, JSON)",
                trailing = {
                    Row {
                        IconButton(onClick = {
                            picker.launch(arrayOf("text/*", "application/json"))
                        }, modifier = Modifier.testTag("upload_file_button")) {
                            Icon(Icons.Outlined.UploadFile, contentDescription = "Upload document", tint = BrandBlueBright)
                        }
                        IconButton(onClick = { showCreate = true }, modifier = Modifier.testTag("create_project_button")) {
                            Icon(Icons.Outlined.CreateNewFolder, contentDescription = "Create project", tint = TextPrimary)
                        }
                    }
                }
            )
        }

        if (projects.isEmpty()) {
            item {
                EmptyStatePanel(
                    title = "No projects yet",
                    message = "Create a workspace project to organize objectives, files, memory, and reports.",
                    icon = Icons.Outlined.FolderOpen,
                    actionLabel = "Create Project",
                    onAction = { showCreate = true }
                )
            }
        } else {
            items(projects, key = { it.id }) { proj ->
                WorkforceCard(borderColor = if (activeProjectId == proj.id) BrandBlue else BorderSubtle) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(proj.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary, modifier = Modifier.weight(1f))
                        StatusPill(proj.status, StatusSuccess)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(proj.objective, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = {
                            activeProjectId = proj.id
                            picker.launch(arrayOf("text/*", "application/json"))
                        }) { Text("Attach File") }
                        TextButton(onClick = { onDeleteProject(proj.id) }) { Text("Delete", color = StatusError) }
                    }
                }
            }
        }

        item { SectionHeader("Uploaded Documents", "${files.size} extracted files") }
        items(files, key = { it.id }) { f ->
            WorkforceCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(f.name, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Text("${f.mimeType} • ${f.sizeBytes} bytes", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    }
                    IconButton(onClick = { onDeleteFile(f.id) }) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete file", tint = TextMuted)
                    }
                }
                if (f.extractedText.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Surface(shape = RoundedCornerShape(8.dp), color = SurfaceElevated, modifier = Modifier.fillMaxWidth()) {
                        Text(f.extractedText.take(280), style = MaterialTheme.typography.bodySmall, color = TextSecondary, modifier = Modifier.padding(8.dp))
                    }
                }
            }
        }
    }

    if (showCreate) {
        var name by remember { mutableStateOf("") }
        var objective by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text("Create Project") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Project Name") }, singleLine = true)
                    OutlinedTextField(value = objective, onValueChange = { objective = it }, label = { Text("Core Objective") }, minLines = 3)
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        onCreateProject(name, objective)
                        showCreate = false
                    }
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun ReportsScreen(
    reports: List<ReportRecord>,
    onGenerateReport: (String, String) -> Unit,
    onExportMarkdown: (ReportRecord) -> String,
    onExportCsv: () -> String,
    onDeleteReport: (String) -> Unit
) {
    val context = LocalContext.current
    var reportTitle by remember { mutableStateOf("Executive Workforce Report") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader("Reports & Exports", "Compile real execution results, assumptions, and approvals")
        }
        item {
            WorkforceCard(borderColor = BrandBlue.copy(alpha = 0.5f)) {
                OutlinedTextField(
                    value = reportTitle,
                    onValueChange = { reportTitle = it },
                    label = { Text("Report Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onGenerateReport(reportTitle, "") }, modifier = Modifier.weight(1f).testTag("generate_report_button")) {
                        Text("Compile Report")
                    }
                    OutlinedButton(onClick = {
                        sharePlainText(context, "AI Workforce Tasks CSV", onExportCsv())
                    }) {
                        Text("Export CSV")
                    }
                }
            }
        }
        if (reports.isEmpty()) {
            item {
                EmptyStatePanel(
                    title = "No reports compiled yet",
                    message = "Compile a live snapshot of tasks, verified facts, assumptions, and recommendations.",
                    icon = Icons.Outlined.Description
                )
            }
        } else {
            items(reports, key = { it.id }) { rep ->
                WorkforceCard {
                    Text(rep.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Text("Agents: ${rep.agentsInvolved.joinToString(", ").ifBlank { "None yet" }}", style = MaterialTheme.typography.labelSmall, color = BrandBlueBright)
                    Spacer(Modifier.height(6.dp))
                    Text("Objective: ${rep.objective}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Spacer(Modifier.height(6.dp))
                    Text("Assumptions:\n${rep.assumptions.take(300)}", style = MaterialTheme.typography.bodySmall, color = StatusWarning)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = {
                            sharePlainText(context, rep.title, onExportMarkdown(rep))
                        }) {
                            Text("Share Markdown")
                        }
                        TextButton(onClick = { onDeleteReport(rep.id) }) {
                            Text("Delete", color = StatusError)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProvidersScreen(
    providers: List<ProviderRecord>,
    onUpdateProvider: (ProviderRecord, String, String, String, Boolean) -> Unit,
    onTestProvider: (ProviderRecord) -> Unit
) {
    var editing by remember { mutableStateOf<ProviderRecord?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader("AI Providers", "Provider-independent adapter architecture • No keys in APK")
        }
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = BrandBlueDim.copy(alpha = 0.35f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "Security policy: Gemini runs live via Firebase AI Logic + App Check with zero embedded keys. External providers (Sarvam AI, OpenAI, Anthropic, DeepSeek) require a user-hosted HTTPS backend proxy holding API secrets server-side.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimary,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
        items(providers, key = { it.id }) { p ->
            val color = when (safeEnum(p.status, ProviderStatus.NOT_CONFIGURED)) {
                ProviderStatus.CONNECTED -> StatusSuccess
                ProviderStatus.ERROR -> StatusError
                ProviderStatus.NOT_CONFIGURED -> StatusWarning
            }
            WorkforceCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(p.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text("Model: ${p.modelName} • Fallback: ${p.fallbackModelName.ifBlank { "None" }}", style = MaterialTheme.typography.labelSmall, color = BrandBlueBright)
                    }
                    StatusPill(p.status.replace("_", " "), color)
                }
                Spacer(Modifier.height(6.dp))
                Text("Requests: ${p.requestsCount} • Tokens Est.: ${p.totalTokens}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                if (p.lastError.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(p.lastError, style = MaterialTheme.typography.bodySmall, color = StatusWarning)
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { onTestProvider(p) }, modifier = Modifier.testTag("test_provider_${p.id}")) {
                        Text("Test Connection")
                    }
                    TextButton(onClick = { editing = p }) { Text("Configure") }
                }
            }
        }
    }

    editing?.let { p ->
        var endpoint by remember { mutableStateOf(p.endpointUrl) }
        var model by remember { mutableStateOf(p.modelName) }
        var fallback by remember { mutableStateOf(p.fallbackModelName) }
        var enabled by remember { mutableStateOf(p.enabled) }
        val isManaged = p.providerType == ProviderType.FIREBASE_AI_LOGIC.name

        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Configure ${p.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = model, onValueChange = { model = it }, label = { Text("Model Name") }, singleLine = true)
                    OutlinedTextField(value = fallback, onValueChange = { fallback = it }, label = { Text("Fallback Model") }, singleLine = true)
                    if (!isManaged) {
                        OutlinedTextField(value = endpoint, onValueChange = { endpoint = it }, label = { Text("HTTPS Backend Proxy URL") }, singleLine = true)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(checked = enabled, onCheckedChange = { enabled = it })
                        Spacer(Modifier.width(8.dp))
                        Text("Enabled")
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateProvider(p, endpoint, model, fallback, enabled)
                    editing = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } }
        )
    }
}

@Composable
fun SettingsScreen(
    onExportTasksCsv: () -> String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val user = Firebase.auth.currentUser
    val appCheckDiag = remember(context) { getAppCheckDiagnostics(context) }
    val signingInfo = remember(context) { getAppSigningInfo(context) }

    var isCheckingToken by remember { mutableStateOf(false) }
    var tokenCheckResult by remember { mutableStateOf<AppCheckTokenCheckResult?>(null) }
    var copiedHint by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { SectionHeader("Settings & Security", "Account, privacy, App Check diagnostics, and architecture info") }
        item {
            WorkforceCard {
                Text("Signed-in Account", style = MaterialTheme.typography.titleSmall, color = BrandBlueBright)
                Spacer(Modifier.height(6.dp))
                Text(user?.displayName ?: "Workspace Owner", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Text(user?.email ?: user?.uid.orEmpty(), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { signOutUser(credentialManager, scope) },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusErrorContainer),
                    modifier = Modifier.testTag("sign_out_button")
                ) {
                    Icon(Icons.Outlined.Logout, contentDescription = null, tint = StatusError, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Sign Out", color = StatusError)
                }
            }
        }
        item {
            WorkforceCard {
                Text("Firebase App Check & Signing Diagnostics", style = MaterialTheme.typography.titleSmall, color = BrandBlueBright)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = buildString {
                        appendLine("Build Variant: ${appCheckDiag.buildType}")
                        appendLine("Provider: ${appCheckDiag.providerName}")
                        appendLine("Initialized: ${if (appCheckDiag.isInitialized) "Yes" else "No"}")
                        appendLine("Project ID: ${appCheckDiag.projectId}")
                        appendLine("Package: ${appCheckDiag.packageName}")
                        appendLine("App ID: ${appCheckDiag.firebaseAppId}")
                        if (appCheckDiag.isDebugBuild) {
                            appendLine("Intent Debug Token Supplied: ${if (appCheckDiag.intentDebugTokenPresent) "Yes" else "No"}")
                            appendLine("Stored Debug Secret Present: ${if (appCheckDiag.storedDebugSecretPresent) "Yes" else "No"}")
                        }
                        append("SHA-1: ${signingInfo.sha1}\nSHA-256: ${signingInfo.sha256}")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
                if (!appCheckDiag.lastInitError.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text("Init error: ${appCheckDiag.lastInitError}", style = MaterialTheme.typography.bodySmall, color = StatusError)
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = {
                        copyToClipboard(context, "AI Workforce SHA-1", signingInfo.sha1)
                        copiedHint = "SHA-1 copied"
                    }) {
                        Text("Copy SHA-1")
                    }
                    OutlinedButton(onClick = {
                        copyToClipboard(context, "AI Workforce SHA-256", signingInfo.sha256)
                        copiedHint = "SHA-256 copied"
                    }) {
                        Text("Copy SHA-256")
                    }
                }
                if (copiedHint != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(copiedHint!!, style = MaterialTheme.typography.labelSmall, color = StatusSuccess)
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        enabled = !isCheckingToken,
                        onClick = {
                            isCheckingToken = true
                            scope.launch {
                                tokenCheckResult = probeAppCheckToken(forceRefresh = false)
                                isCheckingToken = false
                            }
                        },
                        modifier = Modifier.testTag("check_app_check_button")
                    ) {
                        Text(if (isCheckingToken) "Checking..." else "Check Token")
                    }
                    OutlinedButton(
                        enabled = !isCheckingToken,
                        onClick = {
                            isCheckingToken = true
                            scope.launch {
                                tokenCheckResult = probeAppCheckToken(forceRefresh = true)
                                isCheckingToken = false
                            }
                        },
                        modifier = Modifier.testTag("refresh_app_check_button")
                    ) {
                        Text("Force Refresh")
                    }
                }
                if (appCheckDiag.isDebugBuild) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        enabled = !isCheckingToken,
                        onClick = {
                            isCheckingToken = true
                            scope.launch {
                                val copied = copyLocalDebugSecretToClipboard(context) { label, value ->
                                    copyToClipboard(context, label, value)
                                }
                                copiedHint = if (copied) {
                                    "Debug token copied! Paste it in Firebase Console -> App Check -> Manage debug tokens."
                                } else {
                                    "Could not read local debug token yet. Tap 'Check Token' and try again."
                                }
                                isCheckingToken = false
                            }
                        },
                        modifier = Modifier.testTag("copy_debug_token_button")
                    ) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy Device Debug Token (No PC)")
                    }
                }
                tokenCheckResult?.let { res ->
                    val statusColor = when (res.state) {
                        AppCheckTokenState.VALID -> StatusSuccess
                        AppCheckTokenState.EXPIRED -> StatusWarning
                        AppCheckTokenState.REJECTED, AppCheckTokenState.ERROR -> StatusError
                        AppCheckTokenState.UNKNOWN -> TextSecondary
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Token Status: ${res.state.name}", style = MaterialTheme.typography.labelMedium, color = statusColor)
                    Text(res.message, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                    if (!res.remediation.isNullOrBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(res.remediation, style = MaterialTheme.typography.bodySmall, color = StatusWarning)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (appCheckDiag.isDebugBuild) {
                        "Security note: Token values are never displayed or logged. The debug copy button exists only in DEBUG builds and is completely removed from RELEASE APKs."
                    } else {
                        "Security note: Token values are never displayed or logged. Release builds use Play Integrity or reCAPTCHA Enterprise only."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
        }
        item {
            WorkforceCard {
                Text("Data Export", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                Spacer(Modifier.height(6.dp))
                OutlinedButton(onClick = { sharePlainText(context, "AI Workforce Tasks CSV", onExportTasksCsv()) }) {
                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Export All Tasks (CSV)")
                }
            }
        }
        item {
            WorkforceCard {
                Text("Safeguards & Architecture", style = MaterialTheme.typography.titleSmall, color = StatusSuccess)
                Spacer(Modifier.height(6.dp))
                Text("• Per-user isolated Cloud Firestore collections\n• Immutable approval terminal state locking (agents cannot self-approve)\n• Firebase AI Logic + App Check (debug provider excluded from release APKs)\n• Release supports Play Integrity & reCAPTCHA Enterprise (no debug tokens shipped)\n• HTTPS-only SSRF-guarded external provider proxy testing\n• Zero-permission Android document picker with MIME validation", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        }
    }
}
