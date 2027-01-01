package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import coil.compose.AsyncImage
import com.example.R
import com.example.core.attemptAutoSignIn
import com.example.core.getAppSigningInfo
import com.example.core.onGoogleSignInClicked
import com.example.data.*
import com.example.ui.WorkforceDestination
import com.example.ui.components.*
import com.example.ui.theme.*

@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val signingInfo = remember(context) { getAppSigningInfo(context) }

    var isCheckingSession by remember { mutableStateOf(true) }
    var isLoading by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showShaDiagnostics by remember { mutableStateOf(false) }
    var copiedLabel by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            scope = scope,
            onAuthSuccess = {
                isCheckingSession = false
                onAuthSuccess()
            },
            onUnauthenticated = {
                isCheckingSession = false
            }
        )
    }

    val previewEmblem = if (LocalInspectionMode.current) painterResource(R.drawable.img_auth_emblem_1798720697343) else null

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(Color(0xFFFFFFFF), BgCharcoal, Color(0xFFE0ECFF)))
            )
            .safeDrawingPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            AsyncImage(
                model = R.drawable.img_auth_emblem_1798720697343,
                contentDescription = "AI Workforce prism emblem",
                placeholder = previewEmblem,
                error = previewEmblem,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(148.dp)
                    .clip(RoundedCornerShape(30.dp))
            )

            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "AI WORKFORCE",
                    style = MaterialTheme.typography.displaySmall,
                    color = TextPrimary,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "One Intelligence. Unlimited Possibilities.",
                    style = MaterialTheme.typography.titleMedium,
                    color = BrandBlueBright,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Coordinate specialized AI agents, workflows, shared memory, and human approvals from one secure operating system.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )
            }

            if (isCheckingSession && !isLoading) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = BrandBlueBright)
                    Text("Checking saved session...", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            }

            if (statusText.isNotBlank() && isLoading) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = BrandBlueDim.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, BrandBlue.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = BrandBlueBright)
                        Text(statusText, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                    }
                }
            }

            if (errorMsg != null) {
                ErrorBanner(errorMsg!!, modifier = Modifier.testTag("auth_error_banner"))
            }

            if (showShaDiagnostics) {
                Surface(
                    modifier = Modifier.fillMaxWidth().testTag("auth_sha_diagnostics"),
                    shape = RoundedCornerShape(12.dp),
                    color = SurfaceObsidian,
                    border = BorderStroke(1.dp, StatusWarning.copy(alpha = 0.55f))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            "Firebase SHA-1 Check (installed APK)",
                            style = MaterialTheme.typography.titleSmall,
                            color = StatusWarning
                        )
                        Text(
                            "Package: ${signingInfo.packageName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                        Text(
                            "SHA-1: ${signingInfo.sha1}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextPrimary
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    copyToClipboard(context, "AI Workforce SHA-1", signingInfo.sha1)
                                    copiedLabel = "SHA-1 copied!"
                                }
                            ) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Copy SHA-1")
                            }
                            if (copiedLabel != null) {
                                Text(copiedLabel!!, style = MaterialTheme.typography.labelSmall, color = StatusSuccess)
                            }
                        }
                    }
                }
            }

            Button(
                onClick = {
                    isLoading = true
                    errorMsg = null
                    showShaDiagnostics = false
                    copiedLabel = null
                    statusText = "Starting Google Sign-In..."
                    onGoogleSignInClicked(
                        context = context,
                        credentialManager = credentialManager,
                        scope = scope,
                        onStatusUpdate = { status -> statusText = status },
                        onAuthSuccess = {
                            statusText = "Signed in! Opening dashboard..."
                            isLoading = false
                            onAuthSuccess()
                        },
                        onAuthError = { msg, showSha ->
                            statusText = ""
                            isLoading = false
                            errorMsg = msg
                            showShaDiagnostics = showSha
                        },
                        onAuthCancelled = { msg, showSha ->
                            statusText = ""
                            isLoading = false
                            errorMsg = msg
                            showShaDiagnostics = showSha
                        }
                    )
                },
                enabled = !isLoading,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = BrandBlue),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("google_sign_in_button")
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = Color.White,
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(12.dp))
                    Text("Signing in...", style = MaterialTheme.typography.labelLarge)
                } else {
                    Icon(Icons.Outlined.Login, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Sign in with Google", style = MaterialTheme.typography.labelLarge)
                }
            }

            Text(
                text = "Your workspace data is isolated to your Google account in Cloud Firestore. Gemini orchestration runs securely via Firebase AI Logic with no hardcoded API keys.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun DashboardScreen(
    agents: List<AgentRecord>,
    projects: List<ProjectRecord>,
    tasks: List<TaskRecord>,
    approvals: List<ApprovalRecord>,
    providers: List<ProviderRecord>,
    events: List<ExecutionEventRecord>,
    onNavigate: (WorkforceDestination) -> Unit
) {
    val activeAgents = agents.count { it.enabled }
    val runningTasks = tasks.count { it.status == TaskStatus.RUNNING.name }
    val completedTasks = tasks.count { it.status == TaskStatus.COMPLETED.name }
    val failedTasks = tasks.count { it.status == TaskStatus.FAILED.name }
    val pendingApprovals = approvals.count { it.status == ApprovalStatus.PENDING.name }
    val totalTokens = providers.sumOf { it.totalTokens }

    val previewHero = if (LocalInspectionMode.current) painterResource(R.drawable.img_hero_nexus_1798720698398) else null

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, BorderGlow.copy(alpha = 0.6f)),
                color = SurfaceObsidian
            ) {
                Box(modifier = Modifier.fillMaxWidth().height(190.dp)) {
                    AsyncImage(
                        model = R.drawable.img_hero_nexus_1798720698398,
                        contentDescription = "AI Workforce Command Center",
                        placeholder = previewHero,
                        error = previewHero,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color.White.copy(alpha = 0.96f), Color.White.copy(alpha = 0.80f), Color.White.copy(alpha = 0.30f))
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusPill(
                                text = if (runningTasks > 0) "$runningTasks RUNNING" else "SYSTEM READY",
                                color = if (runningTasks > 0) BrandBlueBright else StatusSuccess
                            )
                            Text(
                                "AI WORKFORCE OS",
                                style = MaterialTheme.typography.headlineMedium,
                                color = TextPrimary
                            )
                            Text(
                                "One Intelligence. Unlimited Possibilities.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                        Button(
                            onClick = { onNavigate(WorkforceDestination.MANAGER) },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = BrandBlue),
                            modifier = Modifier.testTag("launch_manager_button")
                        ) {
                            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Give Objective to Manager AI")
                        }
                    }
                }
            }
        }

        if (pendingApprovals > 0) {
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigate(WorkforceDestination.APPROVALS) }
                        .testTag("pending_approvals_banner"),
                    shape = RoundedCornerShape(14.dp),
                    color = StatusWarningContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, StatusWarning.copy(alpha = 0.6f))
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Outlined.VerifiedUser, contentDescription = null, tint = StatusWarning)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "$pendingApprovals action(s) awaiting your approval",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            Text(
                                "Agents cannot approve consequential actions on their own.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = "Open", tint = StatusWarning)
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricTile("Active Agents", "$activeAgents / ${agents.size}", Icons.Outlined.SmartToy, BrandBlueBright, Modifier.weight(1f))
                    MetricTile("Projects", "${projects.size}", Icons.Outlined.FolderOpen, BrandVioletBright, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricTile("Completed", "$completedTasks", Icons.Outlined.CheckCircle, StatusSuccess, Modifier.weight(1f))
                    MetricTile("Tokens Est.", "$totalTokens", Icons.Outlined.DataUsage, StatusCyan, Modifier.weight(1f))
                }
                if (failedTasks > 0) {
                    MetricTile("Failed Tasks", "$failedTasks", Icons.Outlined.ErrorOutline, StatusError, Modifier.fillMaxWidth())
                }
            }
        }

        item {
            SectionHeader("Quick Modules", "All 16 operating system consoles")
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val quick = listOf(
                    WorkforceDestination.AGENT_LIBRARY,
                    WorkforceDestination.AGENT_TEAMS,
                    WorkforceDestination.COMMUNICATION,
                    WorkforceDestination.SHARED_MEMORY,
                    WorkforceDestination.WORKFLOWS,
                    WorkforceDestination.MONITOR,
                    WorkforceDestination.CONNECTORS,
                    WorkforceDestination.PROJECTS_FILES,
                    WorkforceDestination.REPORTS,
                    WorkforceDestination.PROVIDERS,
                )
                items(quick) { dest ->
                    Surface(
                        modifier = Modifier
                            .width(132.dp)
                            .clickable { onNavigate(dest) }
                            .testTag("quick_${dest.route}"),
                        shape = RoundedCornerShape(14.dp),
                        color = SurfaceElevated,
                        border = BorderStroke(1.dp, BorderSubtle)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(dest.icon, contentDescription = dest.label, tint = BrandBlueBright, modifier = Modifier.size(22.dp))
                            Text(
                                dest.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        item {
            SectionHeader(
                title = "Live Activity Timeline",
                subtitle = "Real backend events from Firestore",
                trailing = {
                    TextButton(onClick = { onNavigate(WorkforceDestination.MONITOR) }) {
                        Text("Monitor")
                    }
                }
            )
        }

        if (events.isEmpty()) {
            item {
                EmptyStatePanel(
                    title = "No execution events yet",
                    message = "Send an objective to Manager AI to watch live orchestration.",
                    icon = Icons.Outlined.Analytics,
                    actionLabel = "Open AI Manager",
                    onAction = { onNavigate(WorkforceDestination.MANAGER) }
                )
            }
        } else {
            items(events.take(8), key = { it.id }) { event ->
                val color = when (safeEnum(event.severity, EventSeverity.INFO)) {
                    EventSeverity.SUCCESS -> StatusSuccess
                    EventSeverity.WARNING -> StatusWarning
                    EventSeverity.ERROR -> StatusError
                    EventSeverity.INFO -> BrandBlueBright
                }
                WorkforceCard(containerColor = SurfaceObsidian) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatusPill(event.severity, color)
                        Text(event.actor, style = MaterialTheme.typography.labelLarge, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(event.summary, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            }
        }
    }
}
