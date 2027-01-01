package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.*
import com.example.data.*
import com.example.ui.AiHeadUiState
import com.example.ui.WorkforceDestination
import com.example.ui.components.FloatingBottomActionDock
import com.example.ui.components.FloatingSafetyApprovalCard
import com.example.ui.components.FloatingTopPillHeader
import com.example.ui.components.SculptedVoiceCoreOrb
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpatialWorkforceOs(
    aiHeadState: AiHeadUiState,
    tasks: List<TaskRecord>,
    approvals: List<ApprovalRecord>,
    connectors: List<ConnectorRecord>,
    events: List<ExecutionEventRecord>,
    onSendGeminiMessage: (String, (String) -> Unit) -> Unit,
    onAutoCreateAgent: (String, (String) -> Unit) -> Unit,
    onAutoCreateTeam: (String, (String) -> Unit) -> Unit,
    onRunMeeting: (String, (String) -> Unit) -> Unit,
    onRunQueuedTasks: () -> Unit,
    onDecideApproval: (ApprovalRecord, ApprovalStatus, String) -> Unit,
    onOpenClassicConsole: (WorkforceDestination) -> Unit,
    onOpenEmailDraft: (String) -> Unit,
    onOpenCalendarDraft: (String) -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    val voiceController = remember(context) { VoiceLiveSessionController(context) }
    val voiceState by voiceController.state.collectAsStateWithLifecycle()
    DisposableEffect(voiceController) {
        onDispose { voiceController.release() }
    }

    var activeMode by remember { mutableStateOf(SpatialMode.VOICE_LIVE) }
    var quickTypeExpanded by remember { mutableStateOf(false) }
    var quickTypeText by remember { mutableStateOf("") }
    var tasksSheetOpen by remember { mutableStateOf(false) }
    var transcriptSheetOpen by remember { mutableStateOf(false) }
    var consentApp by remember { mutableStateOf<ManagedAppCardState?>(null) }
    var pendingSafety by remember { mutableStateOf<PendingSafetyApproval?>(null) }
    var actionLogFeed by remember { mutableStateOf<List<String>>(emptyList()) }
    var actionDialog by remember { mutableStateOf<String?>(null) } // "agent" | "team" | "meeting"
    var actionDialogText by remember { mutableStateOf("") }
    var bgWorkSummary by remember { mutableStateOf("Tap Sync Now to run background check.") }

    // Managed zero-secret app cards (syncs live status from Firestore connectors where matched)
    var managedApps by remember { mutableStateOf(ManagedConnectorCatalog.defaultApps) }
    LaunchedEffect(connectors) {
        managedApps = managedApps.map { app ->
            val matched = connectors.firstOrNull {
                it.name.contains(app.connectorKeyword, ignoreCase = true)
            }
            if (matched != null && app.id != "phone_os" && app.id != "calls") {
                app.copy(connected = matched.status == ConnectorStatus.CONNECTED.name)
            } else {
                app
            }
        }
    }

    var permSnapshot by remember { mutableStateOf(AndroidPhoneBridge.inspectPermissions(context)) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permSnapshot = AndroidPhoneBridge.inspectPermissions(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun appendLog(entry: String) {
        actionLogFeed = (listOf(entry) + actionLogFeed).take(20)
    }

    val pendingFsApprovals = approvals.filter { it.status == ApprovalStatus.PENDING.name }
    val activeTasks = tasks.filter {
        it.status == TaskStatus.RUNNING.name ||
            it.status == TaskStatus.QUEUED.name ||
            it.status == TaskStatus.PENDING.name ||
            it.status == TaskStatus.WAITING_APPROVAL.name
    }

    // Surface Firestore-created pending approval in the Floating Safety Card if no inline card is active
    val displayedApproval: PendingSafetyApproval? = pendingSafety ?: pendingFsApprovals.firstOrNull()?.let { rec ->
        PendingSafetyApproval(
            id = rec.id,
            toolName = "approval_gate",
            title = rec.actionTitle.ifBlank { "Approval Required" },
            description = rec.actionDescription.ifBlank { rec.riskDetails },
            impactLabel = "${rec.riskLevel} impact • ${rec.agentName}",
            onApprove = {
                onDecideApproval(rec, ApprovalStatus.APPROVED, "Approved from floating OS card.")
                appendLog("Approved: ${rec.actionTitle}")
            },
            onCancel = {
                onDecideApproval(rec, ApprovalStatus.REJECTED, "Cancelled from floating OS card.")
                appendLog("Cancelled: ${rec.actionTitle}")
            }
        )
    }

    val toolCallbacks = remember {
        object : WorkforceToolRouter.ToolCallbacks {
            override fun onNavigate(mode: SpatialMode) {
                activeMode = mode
            }
            override fun onOpenLogs() {
                tasksSheetOpen = true
            }
            override fun onTriggerBackgroundTask(taskName: String, params: String) {
                WorkforceBackgroundScheduler.runImmediateCheck(context, taskName)
                appendLog("Queued background task: $taskName")
                onNotify("Background job queued: $taskName")
            }
            override fun onToggleConnector(appId: String, action: String) {
                val target = managedApps.firstOrNull { it.id == appId } ?: return
                if (action == "disconnect") {
                    managedApps = managedApps.map { if (it.id == appId) it.copy(connected = false) else it }
                    appendLog("Disconnected ${target.name}.")
                    onNotify("${target.name} disconnected.")
                } else {
                    consentApp = target
                }
            }
            override fun onRequestApproval(approval: PendingSafetyApproval) {
                pendingSafety = approval
            }
            override fun onOpenEmailDraft(body: String) {
                onOpenEmailDraft(body)
                appendLog("Opened Mail draft.")
            }
            override fun onOpenCalendarDraft(title: String) {
                onOpenCalendarDraft(title)
                appendLog("Opened Calendar draft.")
            }
            override fun onLog(message: String) {
                appendLog(message)
                onNotify(message)
            }
        }
    }

    // Routes natural EN/HI/Hinglish commands through the 9 tool declarations before falling back to Gemini
    fun handleUserInput(raw: String) {
        val clean = raw.trim()
        if (clean.isBlank()) return
        val lower = clean.lowercase()
        appendLog("You: $clean")

        val routed: String? = when {
            "permission" in lower || "accessibility" in lower ->
                WorkforceToolRouter.dispatchToolCall(context, "navigateScreen", mapOf("section" to "permissions"), toolCallbacks)
            "connected app" in lower || "apps hub" in lower || "apps & hub" in lower ->
                WorkforceToolRouter.dispatchToolCall(context, "navigateScreen", mapOf("section" to "connected_apps"), toolCallbacks)
            "show task" in lower || "active task" in lower || "open log" in lower ->
                WorkforceToolRouter.dispatchToolCall(context, "navigateScreen", mapOf("section" to "logs"), toolCallbacks)
            "automation" in lower ->
                WorkforceToolRouter.dispatchToolCall(context, "navigateScreen", mapOf("section" to "tasks"), toolCallbacks)
            "open settings" in lower ->
                WorkforceToolRouter.dispatchToolCall(context, "systemIntent", mapOf("actionType" to "open_settings"), toolCallbacks)
            "set alarm" in lower -> {
                val time = Regex("(\\d{1,2}:\\d{2})").find(lower)?.value ?: "07:00"
                WorkforceToolRouter.dispatchToolCall(context, "systemIntent", mapOf("actionType" to "set_alarm", "params" to time), toolCallbacks)
            }
            lower.startsWith("dial ") || lower.startsWith("call ") -> {
                val number = clean.filter { it.isDigit() || it == '+' }
                WorkforceToolRouter.dispatchToolCall(context, "systemIntent", mapOf("actionType" to "dial_number", "params" to number), toolCallbacks)
            }
            lower.startsWith("share ") ->
                WorkforceToolRouter.dispatchToolCall(context, "systemIntent", mapOf("actionType" to "share_text", "params" to clean.removePrefix("share ").trim()), toolCallbacks)
            "read notification" in lower ->
                WorkforceToolRouter.dispatchToolCall(context, "readNotifications", mapOf("limit" to "5"), toolCallbacks)
            lower.startsWith("tap ") ->
                WorkforceToolRouter.dispatchToolCall(context, "tapScreenElement", mapOf("targetText" to clean.drop(4).trim()), toolCallbacks)
            lower.startsWith("type ") ->
                WorkforceToolRouter.dispatchToolCall(context, "typeText", mapOf("text" to clean.drop(5).trim()), toolCallbacks)
            "connect mail" in lower || "connect gmail" in lower ->
                WorkforceToolRouter.dispatchToolCall(context, "toggleAppConnection", mapOf("appId" to "mail", "action" to "connect"), toolCallbacks)
            "connect calendar" in lower ->
                WorkforceToolRouter.dispatchToolCall(context, "toggleAppConnection", mapOf("appId" to "calendar", "action" to "connect"), toolCallbacks)
            "connect workspace" in lower || "connect drive" in lower ->
                WorkforceToolRouter.dispatchToolCall(context, "toggleAppConnection", mapOf("appId" to "workspace", "action" to "connect"), toolCallbacks)
            "draft email" in lower || "write email" in lower || "send email" in lower ->
                WorkforceToolRouter.dispatchToolCall(
                    context,
                    "runAppAction",
                    mapOf("appId" to "mail", "actionName" to "draft_email", "payload" to clean, "requiresConfirmation" to "true"),
                    toolCallbacks
                )
            "background" in lower && ("sync" in lower || "check" in lower || "run" in lower) ->
                WorkforceToolRouter.dispatchToolCall(
                    context,
                    "triggerBackgroundTask",
                    mapOf("taskName" to "AI Workforce Sync", "params" to clean),
                    toolCallbacks
                )
            "open whatsapp" in lower ->
                WorkforceToolRouter.dispatchToolCall(context, "openApp", mapOf("packageName" to "com.whatsapp"), toolCallbacks)
            "open chrome" in lower ->
                WorkforceToolRouter.dispatchToolCall(context, "openApp", mapOf("packageName" to "com.android.chrome"), toolCallbacks)
            "open youtube" in lower ->
                WorkforceToolRouter.dispatchToolCall(context, "openApp", mapOf("packageName" to "com.google.android.youtube"), toolCallbacks)
            else -> null
        }

        if (routed != null) {
            voiceController.setThinking(clean)
            voiceController.speakReply(routed, ttsEnabled = true)
            return
        }

        voiceController.setThinking(clean)
        onSendGeminiMessage(clean) { reply ->
            voiceController.speakReply(reply, ttsEnabled = true)
            appendLog("AI: ${reply.take(120)}")
        }
    }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            voiceController.startListening(onHeard = ::handleUserInput, onError = onNotify)
        } else {
            onNotify("Microphone permission is needed for Voice Live.")
        }
    }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        permSnapshot = AndroidPhoneBridge.inspectPermissions(context)
        onNotify(if (granted) "Notifications enabled." else "Notifications denied.")
    }

    fun triggerMicOrBargeIn() {
        if (voiceState.coreState == VoiceCoreState.SPEAKING) {
            voiceController.interruptOrBargeIn()
            return
        }
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            voiceController.startListening(onHeard = ::handleUserInput, onError = onNotify)
        } else {
            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    // Main spatial warm-alabaster canvas
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(BgCharcoal, Color(0xFFFFFFFF), BgCharcoal)
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        // Primary Content Canvas
        AnimatedContent(
            targetState = activeMode,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "spatial_mode_switch",
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 74.dp, bottom = 104.dp)
        ) { mode ->
            when (mode) {
                SpatialMode.VOICE_LIVE -> {
                    VoiceLiveHeroCanvas(
                        voiceState = voiceState,
                        streamingReply = aiHeadState.streamingReply,
                        onOrbTap = ::triggerMicOrBargeIn,
                        onOpenTranscript = { transcriptSheetOpen = true }
                    )
                }
                SpatialMode.APPS_HUB -> {
                    ManagedConnectorsGrid(
                        apps = managedApps,
                        onOpenConsent = { consentApp = it },
                        onOpenClassicConnectors = { onOpenClassicConsole(WorkforceDestination.CONNECT_HUB) }
                    )
                }
                SpatialMode.AUTOMATION -> {
                    AutomationSpatialPane(
                        tasks = tasks,
                        events = events,
                        bgWorkSummary = bgWorkSummary,
                        onSyncNow = {
                            WorkforceBackgroundScheduler.runImmediateCheck(context)
                            scope.launch { bgWorkSummary = WorkforceBackgroundScheduler.getWorkSummary(context) }
                            onNotify("Background job queued.")
                        },
                        onRunQueue = onRunQueuedTasks,
                        onOpenDialog = {
                            actionDialogText = ""
                            actionDialog = it
                        },
                        onOpenClassicConsole = onOpenClassicConsole
                    )
                }
                SpatialMode.PERMISSIONS -> {
                    PhonePermissionsPane(
                        snapshot = permSnapshot,
                        onToggleAccessibility = {
                            AndroidPhoneBridge.openAccessibilitySettings(context)
                        },
                        onToggleNotificationListener = {
                            AndroidPhoneBridge.openNotificationListenerSettings(context)
                        },
                        onTogglePostNotifications = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        },
                        onToggleOverlay = {
                            AndroidPhoneBridge.openOverlaySettings(context)
                        }
                    )
                }
            }
        }

        // Floating Top Pill Header
        FloatingTopPillHeader(
            activeMode = activeMode,
            onSelectMode = { activeMode = it },
            bridgeConnected = AndroidPhoneBridge.isNativeAccessibilityReady() || permSnapshot.notificationListenerEnabled,
            isPaused = voiceState.isPaused,
            onTogglePause = { voiceController.togglePause() },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 12.dp)
        )

        // Floating Safety Approval Card + Bottom Action Dock
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AnimatedVisibility(
                visible = displayedApproval != null,
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 }
            ) {
                displayedApproval?.let { approval ->
                    FloatingSafetyApprovalCard(
                        approval = approval,
                        onApprove = {
                            approval.onApprove()
                            if (pendingSafety?.id == approval.id) pendingSafety = null
                        },
                        onCancel = {
                            approval.onCancel()
                            if (pendingSafety?.id == approval.id) pendingSafety = null
                        }
                    )
                }
            }

            FloatingBottomActionDock(
                isListening = voiceState.coreState == VoiceCoreState.LISTENING,
                isMuted = voiceState.isMuted,
                activeTasksCount = activeTasks.size,
                quickTypeExpanded = quickTypeExpanded,
                quickTypeText = quickTypeText,
                onQuickTypeChange = { quickTypeText = it },
                onToggleQuickType = { quickTypeExpanded = !quickTypeExpanded },
                onSubmitQuickType = {
                    val txt = quickTypeText
                    quickTypeText = ""
                    quickTypeExpanded = false
                    handleUserInput(txt)
                },
                onMicClick = ::triggerMicOrBargeIn,
                onEndSession = { voiceController.endSession() },
                onOpenTasksSheet = { tasksSheetOpen = true }
            )
        }
    }

    // One-Tap OAuth Consent Sheet (Zero API keys, zero webhook fields)
    consentApp?.let { app ->
        ModalBottomSheet(
            onDismissRequest = { consentApp = null },
            containerColor = SurfaceObsidian,
            dragHandle = { BottomSheetDefaults.DragHandle(color = BorderSubtle) }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (app.connected) StatusSuccessContainer else BrandBlueDim),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            appIconForId(app.id),
                            contentDescription = null,
                            tint = if (app.connected) StatusSuccess else BrandBlue
                        )
                    }
                    Column {
                        Text(app.name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = TextPrimary)
                        Text(
                            if (app.connected) "Connected" else "One-tap OAuth consent",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (app.connected) StatusSuccess else TextMuted
                        )
                    }
                }
                Text("Requested access:", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                app.scopes.forEach { scopeText ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = StatusSuccess, modifier = Modifier.size(16.dp))
                        Text(scopeText, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                    }
                }
                Text(
                    "Credentials are brokered server-side — no API keys or webhooks required here.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (app.connected) {
                        OutlinedButton(
                            onClick = {
                                managedApps = managedApps.map { if (it.id == app.id) it.copy(connected = false) else it }
                                appendLog("Disconnected ${app.name}.")
                                consentApp = null
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp)
                        ) { Text("Disconnect", color = StatusError) }
                    }
                    Button(
                        onClick = {
                            // TODO: Replace with real backend OAuth authorization URL redirect (Custom Tab)
                            // returning a verified session status for app.id.
                            managedApps = managedApps.map { if (it.id == app.id) it.copy(connected = true) else it }
                            appendLog("Authorized ${app.name} (consent recorded).")
                            onNotify("${app.name} authorized.")
                            consentApp = null
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = BrandBlue, contentColor = Color.White)
                    ) {
                        Text(if (app.connected) "Done" else "Authorize & Connect")
                    }
                }
            }
        }
    }

    // Slide-Over Bottom Sheet: Live Activity & Background Tasks
    if (tasksSheetOpen) {
        ModalBottomSheet(
            onDismissRequest = { tasksSheetOpen = false },
            containerColor = SurfaceObsidian,
            dragHandle = { BottomSheetDefaults.DragHandle(color = BorderSubtle) }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.7f)
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Live Activity & Tasks", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = TextPrimary)
                    TextButton(onClick = { onRunQueuedTasks() }) { Text("Run Queue") }
                }
                if (activeTasks.isEmpty() && tasks.isEmpty()) {
                    Text("No jobs yet. Say or type a goal to start.", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(tasks.take(10)) { task ->
                            CompactTaskTimelineCard(task)
                        }
                    }
                }
                HorizontalDivider(color = BorderSubtle)
                Text("Live Action Log", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(actionLogFeed) { line ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = BgCharcoal,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(line, style = MaterialTheme.typography.bodySmall, color = TextSecondary, modifier = Modifier.padding(10.dp))
                        }
                    }
                    items(events.take(8)) { ev ->
                        Text("• ${ev.actor}: ${ev.summary}", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                    }
                }
            }
        }
    }

    // Expandable Full Transcript Sheet
    if (transcriptSheetOpen) {
        ModalBottomSheet(
            onDismissRequest = { transcriptSheetOpen = false },
            containerColor = SurfaceObsidian,
            dragHandle = { BottomSheetDefaults.DragHandle(color = BorderSubtle) }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.68f)
                    .padding(horizontal = 20.dp)
            ) {
                Text("Voice Transcript", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = TextPrimary)
                Spacer(Modifier.height(10.dp))
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 28.dp)
                ) {
                    if (aiHeadState.messages.isEmpty()) {
                        item { Text("No exchanges yet.", style = MaterialTheme.typography.bodySmall, color = TextMuted) }
                    }
                    items(aiHeadState.messages) { msg ->
                        val isUser = msg.role == "user"
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isUser) BrandBlue else BgVoid,
                                modifier = Modifier.widthIn(max = 300.dp)
                            ) {
                                Text(
                                    msg.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (isUser) Color.White else TextPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Dialog for Auto Agent / Auto Team / Coordination Meeting
    actionDialog?.let { mode ->
        val (title, hint) = when (mode) {
            "agent" -> "Auto-Create & Test Agent" to "Describe the specialist agent role"
            "team" -> "Auto-Create Team & Delegate" to "Enter the mission objective"
            else -> "Agent Coordination Meeting" to "Agenda or topic (optional)"
        }
        AlertDialog(
            onDismissRequest = { actionDialog = null },
            containerColor = SurfaceObsidian,
            title = { Text(title) },
            text = {
                OutlinedTextField(
                    value = actionDialogText,
                    onValueChange = { actionDialogText = it },
                    placeholder = { Text(hint) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val txt = actionDialogText
                        actionDialog = null
                        when (mode) {
                            "agent" -> onAutoCreateAgent(txt) { r -> appendLog(r.take(100)) }
                            "team" -> onAutoCreateTeam(txt) { r -> appendLog(r.take(100)) }
                            else -> onRunMeeting(txt) { _ -> appendLog("Meeting report saved.") }
                        }
                    }
                ) { Text("Start") }
            },
            dismissButton = {
                TextButton(onClick = { actionDialog = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun VoiceLiveHeroCanvas(
    voiceState: VoiceLiveSessionState,
    streamingReply: String,
    onOrbTap: () -> Unit,
    onOpenTranscript: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        SculptedVoiceCoreOrb(
            coreState = voiceState.coreState,
            onClick = onOrbTap
        )

        Spacer(Modifier.height(14.dp))

        Text(
            if (voiceState.isPaused) "Paused" else voiceState.coreState.label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
            color = when (voiceState.coreState) {
                VoiceCoreState.SPEAKING -> StatusSuccess
                VoiceCoreState.INTERRUPTED -> StatusWarning
                VoiceCoreState.LISTENING, VoiceCoreState.THINKING -> BrandBlueBright
                VoiceCoreState.IDLE -> TextMuted
            }
        )

        Spacer(Modifier.height(26.dp))

        // Spotless floating caption strip (only latest 1–2 exchanges)
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = SurfaceObsidian.copy(alpha = 0.92f),
            border = BorderStroke(1.dp, BorderSubtle),
            shadowElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .clickable(onClick = onOpenTranscript)
                .testTag("spatial_caption_strip")
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (voiceState.lastUserLine.isNotBlank()) {
                    Text(
                        voiceState.lastUserLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
                Text(
                    streamingReply.ifBlank { voiceState.lastAssistantLine },
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = TextPrimary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Text(
                    "Tap to expand transcript",
                    style = MaterialTheme.typography.labelSmall,
                    color = BrandBlueBright.copy(alpha = 0.85f)
                )
            }
        }
    }
}

@Composable
private fun ManagedConnectorsGrid(
    apps: List<ManagedAppCardState>,
    onOpenConsent: (ManagedAppCardState) -> Unit,
    onOpenClassicConnectors: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp)
    ) {
        item {
            Text("Managed Connectors", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold), color = TextPrimary)
            Spacer(Modifier.height(4.dp))
            Text("One-tap OAuth authorization. No API keys or setup screens.", style = MaterialTheme.typography.bodySmall, color = TextMuted)
            Spacer(Modifier.height(8.dp))
        }
        items(apps.chunked(2)) { row ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { app ->
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = SurfaceObsidian,
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (app.connected) StatusSuccessContainer else BgVoid),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        appIconForId(app.id),
                                        contentDescription = app.name,
                                        tint = if (app.connected) StatusSuccess else TextSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (app.connected) StatusSuccessContainer else BgVoid
                                ) {
                                    Text(
                                        if (app.connected) "Connected" else "Not Connected",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (app.connected) StatusSuccess else TextMuted,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            Text(app.name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = TextPrimary)
                            Text(app.subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted, maxLines = 2)
                            Button(
                                onClick = { onOpenConsent(app) },
                                shape = RoundedCornerShape(12.dp),
                                colors = if (app.connected) {
                                    ButtonDefaults.buttonColors(containerColor = SurfaceElevated, contentColor = TextPrimary)
                                } else {
                                    ButtonDefaults.buttonColors(containerColor = BrandBlue, contentColor = Color.White)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("connector_btn_${app.id}")
                            ) {
                                Text(if (app.connected) "Manage" else "Connect")
                            }
                        }
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        item {
            Spacer(Modifier.height(6.dp))
            TextButton(onClick = onOpenClassicConnectors) {
                Text("Open Full Connector Directory", color = TextMuted)
                Spacer(Modifier.width(4.dp))
                Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp), tint = TextMuted)
            }
        }
    }
}

@Composable
private fun AutomationSpatialPane(
    tasks: List<TaskRecord>,
    events: List<ExecutionEventRecord>,
    bgWorkSummary: String,
    onSyncNow: () -> Unit,
    onRunQueue: () -> Unit,
    onOpenDialog: (String) -> Unit,
    onOpenClassicConsole: (WorkforceDestination) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp)
    ) {
        item {
            Text("Automation", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold), color = TextPrimary)
            Text(bgWorkSummary, style = MaterialTheme.typography.bodySmall, color = TextMuted)
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { AssistChip(onClick = { onOpenDialog("agent") }, label = { Text("Auto Agent") }, leadingIcon = { Icon(Icons.Outlined.SmartToy, null, Modifier.size(16.dp)) }) }
                item { AssistChip(onClick = { onOpenDialog("team") }, label = { Text("Auto Team") }, leadingIcon = { Icon(Icons.Outlined.Groups, null, Modifier.size(16.dp)) }) }
                item { AssistChip(onClick = { onOpenDialog("meeting") }, label = { Text("Meeting Report") }, leadingIcon = { Icon(Icons.Outlined.Forum, null, Modifier.size(16.dp)) }) }
                item { AssistChip(onClick = onSyncNow, label = { Text("Sync Now") }, leadingIcon = { Icon(Icons.Outlined.Sync, null, Modifier.size(16.dp)) }) }
                item { AssistChip(onClick = onRunQueue, label = { Text("Run Queue") }, leadingIcon = { Icon(Icons.Outlined.PlayArrow, null, Modifier.size(16.dp)) }) }
            }
        }
        items(tasks.take(8)) { task ->
            CompactTaskTimelineCard(task, fillWidth = true)
        }
        item {
            Spacer(Modifier.height(6.dp))
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SurfaceObsidian,
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Workforce Consoles", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = TextPrimary)
                    Text("All 18 existing modules remain intact whenever you need deeper editing.", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            WorkforceDestination.DASHBOARD,
                            WorkforceDestination.MANAGER,
                            WorkforceDestination.AGENT_REGISTRY,
                            WorkforceDestination.AGENT_TEAMS,
                            WorkforceDestination.WORKFLOWS,
                            WorkforceDestination.REPORTS,
                            WorkforceDestination.TOKEN_MANAGER,
                            WorkforceDestination.SETTINGS
                        ).forEach { dest ->
                            item {
                                TextButton(onClick = { onOpenClassicConsole(dest) }) {
                                    Text(dest.shortLabel)
                                }
                            }
                        }
                    }
                }
            }
        }
        if (events.isNotEmpty()) {
            item {
                Text("Recent Events", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
            }
            items(events.take(5)) { ev ->
                Text("• ${ev.actor}: ${ev.summary}", style = MaterialTheme.typography.bodySmall, color = TextMuted)
            }
        }
    }
}

@Composable
private fun CompactTaskTimelineCard(task: TaskRecord, fillWidth: Boolean = false) {
    val (label, tint, progress) = when (task.status) {
        TaskStatus.COMPLETED.name -> Triple("Done", StatusSuccess, 1f)
        TaskStatus.RUNNING.name -> Triple("Running", BrandBlue, 0.65f)
        TaskStatus.WAITING_APPROVAL.name -> Triple("Needs Approval", StatusWarning, 0.4f)
        TaskStatus.FAILED.name -> Triple("Error", StatusError, 1f)
        else -> Triple("Queued", TextMuted, 0.2f)
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SurfaceObsidian,
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = if (fillWidth) Modifier.fillMaxWidth() else Modifier.width(230.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(task.agentName.ifBlank { "Agent" }, style = MaterialTheme.typography.labelSmall, color = TextMuted, maxLines = 1)
                Text(label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = tint)
            }
            Text(task.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            LinearProgressIndicator(
                progress = { progress },
                color = tint,
                trackColor = BgVoid,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(4.dp))
            )
        }
    }
}

@Composable
private fun PhonePermissionsPane(
    snapshot: PhonePermissionSnapshot,
    onToggleAccessibility: () -> Unit,
    onToggleNotificationListener: () -> Unit,
    onTogglePostNotifications: () -> Unit,
    onToggleOverlay: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp)
    ) {
        item {
            Text("Phone OS Permissions", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold), color = TextPrimary)
            Spacer(Modifier.height(4.dp))
            Text("Toggle rows open official Android system settings. Permissions are checked live.", style = MaterialTheme.typography.bodySmall, color = TextMuted)
            Spacer(Modifier.height(8.dp))
        }
        item {
            PermissionToggleRow(
                title = "Accessibility Control",
                subtitle = "Allow tapping visible elements and typing into focused fields",
                enabled = snapshot.accessibilityEnabled,
                onClick = onToggleAccessibility
            )
        }
        item {
            PermissionToggleRow(
                title = "Notification Access",
                subtitle = "Read recent phone notifications for summaries & briefings",
                enabled = snapshot.notificationListenerEnabled,
                onClick = onToggleNotificationListener
            )
        }
        item {
            PermissionToggleRow(
                title = "Call / SMS & Proactive Alerts",
                subtitle = "Zero-permission Dialer intents + Android 13+ task progress alerts",
                enabled = snapshot.notificationsAllowed,
                onClick = onTogglePostNotifications
            )
        }
        item {
            PermissionToggleRow(
                title = "Overlay Window",
                subtitle = "Optional system-level floating access outside the app",
                enabled = snapshot.overlayAllowed,
                onClick = onToggleOverlay
            )
        }
    }
}

@Composable
private fun PermissionToggleRow(
    title: String,
    subtitle: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = SurfaceObsidian,
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = TextPrimary)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted)
            }
            Switch(
                checked = enabled,
                onCheckedChange = { onClick() },
                colors = SwitchDefaults.colors(checkedTrackColor = StatusSuccess)
            )
        }
    }
}

private fun appIconForId(id: String): ImageVector = when (id) {
    "mail" -> Icons.Outlined.MailOutline
    "calendar" -> Icons.Outlined.CalendarToday
    "calls" -> Icons.Outlined.Phone
    "workspace" -> Icons.Outlined.FolderOpen
    else -> Icons.Outlined.Smartphone
}
