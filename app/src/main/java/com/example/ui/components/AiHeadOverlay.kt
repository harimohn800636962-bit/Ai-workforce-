package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AssistantIntent
import com.example.core.SecureTokenVault
import com.example.core.VoiceCallUpdateHelper
import com.example.core.VoiceCoreState
import com.example.core.VoiceLiveSessionController
import com.example.core.WorkforceBackgroundScheduler
import com.example.core.WorkforceNotifier
import com.example.core.routeAssistantCommand
import com.example.data.MemoryCategory
import com.example.data.MemoryRecord
import com.example.data.WorkflowRecord
import com.example.ui.AiHeadUiState
import com.example.ui.WorkforceDestination
import com.example.ui.theme.*
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private enum class OverlordDialogMode {
    NONE,
    AUTO_PLAN,
    AUTO_AGENT,
    AUTO_TEAM,
    MEETING,
    WORKFLOW_PICKER,
    SAVE_MEMORY,
    VOICE_CALL,
    BACKGROUND_HUB
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiHeadOverlay(
    aiHeadState: AiHeadUiState,
    activeAgentsCount: Int,
    teamsCount: Int,
    queuedTasksCount: Int,
    runningTasksCount: Int,
    failedTasksCount: Int,
    pendingApprovalsCount: Int,
    workflows: List<WorkflowRecord>,
    memoriesCount: Int,
    connectedAppsCount: Int,
    isQueueExecuting: Boolean,
    briefingSummary: String,
    onSendMessage: (String, (String) -> Unit) -> Unit,
    onClearChat: () -> Unit,
    onAutoCreateAgent: (String, (String) -> Unit) -> Unit,
    onAutoCreateTeam: (String, (String) -> Unit) -> Unit,
    onRunMeeting: (String, (String) -> Unit) -> Unit,
    onPlanAndQueueObjective: (String) -> Unit,
    onRunQueuedTasks: () -> Unit,
    onRunWorkflow: (WorkflowRecord) -> Unit,
    onSaveMemory: (MemoryRecord) -> Unit,
    onNavigate: (WorkforceDestination) -> Unit,
    onOpenConnectHub: (String) -> Unit,
    onOpenEmailDraft: (String) -> Unit,
    onOpenCalendarDraft: (String) -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val voiceController = remember(context) { VoiceLiveSessionController(context) }
    val voiceState by voiceController.state.collectAsStateWithLifecycle()
    val tokenVault = remember(context) { SecureTokenVault(context) }

    DisposableEffect(voiceController) {
        onDispose { voiceController.release() }
    }

    var sheetOpen by remember { mutableStateOf(false) }
    var ttsEnabled by remember { mutableStateOf(true) }
    var inputText by remember { mutableStateOf("") }
    var dialogMode by remember { mutableStateOf(OverlordDialogMode.NONE) }
    var dialogInput by remember { mutableStateOf("") }
    var memoryTitle by remember { mutableStateOf("") }

    var periodicEnabled by remember { mutableStateOf(false) }
    var bgWorkSummary by remember { mutableStateOf("Tap Refresh to check WorkManager status.") }
    var hasNotifPermission by remember { mutableStateOf(WorkforceNotifier.hasPermission(context)) }

    var callNumber by remember { mutableStateOf(tokenVault.getToken("voice_call_number").orEmpty()) }
    var callWebhookUrl by remember { mutableStateOf("") }
    var callWebhookConfirm by remember { mutableStateOf(false) }
    var isTriggeringCall by remember { mutableStateOf(false) }

    val totalAlerts = pendingApprovalsCount + failedTasksCount

    // Live interactive expression state for the Iron Man-inspired AI OVERLORD character
    val expression = when {
        voiceState.coreState == VoiceCoreState.INTERRUPTED -> OverlordExpression.INTERRUPTED
        voiceState.coreState == VoiceCoreState.LISTENING -> OverlordExpression.LISTENING
        voiceState.coreState == VoiceCoreState.SPEAKING -> OverlordExpression.SPEAKING
        aiHeadState.isThinking || aiHeadState.isMeetingRunning || aiHeadState.isAutomating -> OverlordExpression.THINKING
        isQueueExecuting || runningTasksCount > 0 -> OverlordExpression.EXECUTING
        totalAlerts > 0 -> OverlordExpression.ALERT
        else -> OverlordExpression.IDLE
    }

    fun speakIfEnabled(text: String) {
        voiceController.speakReply(text, ttsEnabled = ttsEnabled)
    }

    // Complete operational Hindi / Hinglish / English command router across all modules
    fun handleCommand(raw: String) {
        val clean = raw.trim()
        if (clean.isBlank()) return
        val lower = clean.lowercase()

        // Direct AI OVERLORD autonomous & module commands
        when {
            lower == "stop" || lower == "ruko" || lower == "chup" || "interrupt" in lower -> {
                voiceController.interruptOrBargeIn()
                return
            }
            "create agent" in lower || "new agent" in lower || "agent banao" in lower -> {
                dialogInput = clean
                dialogMode = OverlordDialogMode.AUTO_AGENT
                speakIfEnabled("Opening Agent Factory. Describe the agent to create and test.")
                return
            }
            "create team" in lower || "form team" in lower || "team banao" in lower -> {
                dialogInput = clean
                dialogMode = OverlordDialogMode.AUTO_TEAM
                speakIfEnabled("Opening Team Delegation.")
                return
            }
            "meeting" in lower || "coordinate" in lower -> {
                dialogInput = clean
                dialogMode = OverlordDialogMode.MEETING
                speakIfEnabled("Starting AI Overlord coordination meeting.")
                return
            }
            "execute workflow" in lower || "run workflow" in lower || "workflow chalao" in lower -> {
                dialogMode = OverlordDialogMode.WORKFLOW_PICKER
                speakIfEnabled("Choose a workflow to execute.")
                return
            }
            "save memory" in lower || "remember this" in lower || "yaad rakho" in lower -> {
                memoryTitle = clean.take(40)
                dialogInput = clean
                dialogMode = OverlordDialogMode.SAVE_MEMORY
                speakIfEnabled("Saving note to Shared Memory.")
                return
            }
            "run queue" in lower || "execute queue" in lower || "tasks chalao" in lower -> {
                onRunQueuedTasks()
                speakIfEnabled("Executing queued tasks.")
                return
            }
            "monitor" in lower || "alerts" in lower || "status" in lower && "open" in lower -> {
                sheetOpen = false
                onNavigate(WorkforceDestination.MONITOR)
                speakIfEnabled("Opening Execution Monitor.")
                return
            }
            "open reports" in lower || "show reports" in lower || "reports kholo" in lower -> {
                sheetOpen = false
                onNavigate(WorkforceDestination.REPORTS)
                speakIfEnabled("Opening Reports.")
                return
            }
            "open memory" in lower || "shared memory" in lower -> {
                sheetOpen = false
                onNavigate(WorkforceDestination.SHARED_MEMORY)
                speakIfEnabled("Opening Shared Memory.")
                return
            }
            "open tasks" in lower || "task manager" in lower -> {
                sheetOpen = false
                onNavigate(WorkforceDestination.TASK_MANAGER)
                speakIfEnabled("Opening Task Manager.")
                return
            }
            "open teams" in lower || "agent teams" in lower -> {
                sheetOpen = false
                onNavigate(WorkforceDestination.AGENT_TEAMS)
                speakIfEnabled("Opening Agent Teams.")
                return
            }
            "open agents" in lower || "agent registry" in lower -> {
                sheetOpen = false
                onNavigate(WorkforceDestination.AGENT_REGISTRY)
                speakIfEnabled("Opening Agent Registry.")
                return
            }
            "open dashboard" in lower || "dashboard kholo" in lower -> {
                sheetOpen = false
                onNavigate(WorkforceDestination.DASHBOARD)
                speakIfEnabled("Returning to Dashboard.")
                return
            }
            "open providers" in lower || "ai providers" in lower -> {
                sheetOpen = false
                onNavigate(WorkforceDestination.PROVIDERS)
                speakIfEnabled("Opening AI Providers.")
                return
            }
            "open comms" in lower || "communication" in lower -> {
                sheetOpen = false
                onNavigate(WorkforceDestination.COMMUNICATION)
                speakIfEnabled("Opening Communication Centre.")
                return
            }
        }

        // Existing assistant intents (Connect Hub, Token Manager, Email/Calendar drafts, APK help, etc.)
        when (val intent = routeAssistantCommand(clean)) {
            is AssistantIntent.OpenConnectHub -> {
                sheetOpen = false
                onOpenConnectHub(intent.searchQuery)
                speakIfEnabled("Opening App Connect Hub.")
            }
            AssistantIntent.OpenTokenManager -> {
                sheetOpen = false
                onNavigate(WorkforceDestination.TOKEN_MANAGER)
                speakIfEnabled("Opening Token Manager.")
            }
            AssistantIntent.OpenSettings -> {
                sheetOpen = false
                onNavigate(WorkforceDestination.SETTINGS)
                speakIfEnabled("Opening Settings.")
            }
            AssistantIntent.OpenWorkflows -> {
                sheetOpen = false
                onNavigate(WorkforceDestination.WORKFLOWS)
                speakIfEnabled("Opening Workflows.")
            }
            AssistantIntent.OpenApprovals -> {
                sheetOpen = false
                onNavigate(WorkforceDestination.APPROVALS)
                speakIfEnabled("Opening Approval Centre.")
            }
            AssistantIntent.OpenProjectsFiles -> {
                sheetOpen = false
                onNavigate(WorkforceDestination.PROJECTS_FILES)
                speakIfEnabled("Opening Projects and Files.")
            }
            AssistantIntent.OpenEmailDraft -> {
                onOpenEmailDraft(clean)
                speakIfEnabled("Opening email draft.")
            }
            AssistantIntent.OpenCalendarDraft -> {
                onOpenCalendarDraft(clean)
                speakIfEnabled("Opening calendar event draft.")
            }
            is AssistantIntent.ExplainBuildApk -> {
                onNotify(intent.message)
                speakIfEnabled("APK builds run via GitHub Actions.")
            }
            is AssistantIntent.ExplainFeature -> {
                onNotify(intent.message)
                speakIfEnabled(intent.message)
            }
            is AssistantIntent.SendToManagerAi -> {
                voiceController.setThinking(clean)
                onSendMessage(clean) { reply ->
                    speakIfEnabled(reply)
                }
            }
        }
    }

    fun startVoiceWithBargeIn() {
        voiceController.startListening(
            onHeard = { heard ->
                inputText = heard
                handleCommand(heard)
            },
            onError = { err -> onNotify(err) }
        )
    }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startVoiceWithBargeIn() else onNotify("Microphone permission is required.")
    }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
        onNotify(if (granted) "Proactive notifications enabled." else "Notifications disabled by system.")
    }

    fun requestMicAndListen() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) startVoiceWithBargeIn() else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    LaunchedEffect(dialogMode) {
        if (dialogMode == OverlordDialogMode.BACKGROUND_HUB) {
            bgWorkSummary = WorkforceBackgroundScheduler.getWorkSummary(context)
        }
    }

    // Floating draggable Iron Man-inspired AI OVERLORD character over the existing dashboard
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val charWidthPx = with(density) { 74.dp.toPx() }
        val charHeightPx = with(density) { 82.dp.toPx() }
        val marginPx = with(density) { 10.dp.toPx() }
        val bottomSafePx = with(density) { 94.dp.toPx() }
        val maxXPx = (constraints.maxWidth - charWidthPx - marginPx).coerceAtLeast(marginPx)
        val maxYPx = (constraints.maxHeight - charHeightPx - bottomSafePx).coerceAtLeast(marginPx)

        var offsetX by remember(constraints.maxWidth) { mutableFloatStateOf(maxXPx) }
        var offsetY by remember(constraints.maxHeight) { mutableFloatStateOf(maxYPx) }

        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        offsetX.coerceIn(marginPx, maxXPx).roundToInt(),
                        offsetY.coerceIn(marginPx, maxYPx).roundToInt()
                    )
                }
                .pointerInput(maxXPx, maxYPx) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        offsetX = (offsetX + dragAmount.x).coerceIn(marginPx, maxXPx)
                        offsetY = (offsetY + dragAmount.y).coerceIn(marginPx, maxYPx)
                    }
                }
        ) {
            AiOverlordCharacterButton(
                expression = expression,
                alertCount = totalAlerts,
                onClick = { sheetOpen = true },
                modifier = Modifier.testTag("ai_overlord_floating_character")
            )
        }
    }

    if (sheetOpen) {
        val listState = rememberLazyListState()
        LaunchedEffect(aiHeadState.messages.size, aiHeadState.streamingReply.length) {
            if (aiHeadState.messages.isNotEmpty() || aiHeadState.streamingReply.isNotEmpty()) {
                val target = aiHeadState.messages.size + if (aiHeadState.streamingReply.isNotEmpty()) 1 else 0
                if (target > 0) listState.animateScrollToItem(target - 1)
            }
        }

        ModalBottomSheet(
            onDismissRequest = { sheetOpen = false },
            containerColor = SurfaceObsidian,
            dragHandle = { BottomSheetDefaults.DragHandle(color = BorderSubtle) }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.84f)
                    .padding(horizontal = 16.dp)
            ) {
                // Dedicated Compact AI OVERLORD Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AiOverlordCharacterArt(expression = expression, sizeDp = 48.dp, showAura = true)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "AI OVERLORD",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                        Text(
                            "${expression.label} • ${aiHeadState.activeStatus}",
                            style = MaterialTheme.typography.bodySmall,
                            color = when (expression) {
                                OverlordExpression.ALERT -> StatusError
                                OverlordExpression.EXECUTING -> StatusSuccess
                                OverlordExpression.THINKING -> StatusWarning
                                OverlordExpression.LISTENING, OverlordExpression.SPEAKING -> StatusCyan
                                OverlordExpression.INTERRUPTED -> StatusWarning
                                OverlordExpression.IDLE -> TextSecondary
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (voiceState.coreState == VoiceCoreState.SPEAKING) {
                        IconButton(onClick = { voiceController.interruptOrBargeIn() }) {
                            Icon(Icons.Outlined.PanTool, contentDescription = "Interrupt AI Overlord", tint = StatusWarning)
                        }
                    }
                    IconButton(
                        onClick = {
                            ttsEnabled = !ttsEnabled
                            if (!ttsEnabled) voiceController.interruptOrBargeIn()
                        },
                        modifier = Modifier.testTag("overlord_tts_toggle")
                    ) {
                        Icon(
                            if (ttsEnabled) Icons.AutoMirrored.Outlined.VolumeUp else Icons.AutoMirrored.Outlined.VolumeOff,
                            contentDescription = if (ttsEnabled) "Mute voice reply" else "Enable voice reply",
                            tint = if (ttsEnabled) BrandBlue else TextMuted
                        )
                    }
                    IconButton(
                        onClick = onClearChat,
                        modifier = Modifier.testTag("overlord_clear_chat")
                    ) {
                        Icon(Icons.Outlined.DeleteSweep, contentDescription = "Clear chat", tint = TextSecondary)
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Proactive Alert Strip when approvals or failures exist
                if (totalAlerts > 0) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = StatusWarningContainer.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, StatusWarning.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                sheetOpen = false
                                onNavigate(
                                    if (pendingApprovalsCount > 0) WorkforceDestination.APPROVALS
                                    else WorkforceDestination.MONITOR
                                )
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.NotificationsActive, contentDescription = null, tint = StatusWarning, modifier = Modifier.size(18.dp))
                            Text(
                                buildString {
                                    if (pendingApprovalsCount > 0) append("$pendingApprovalsCount approval(s) waiting")
                                    if (pendingApprovalsCount > 0 && failedTasksCount > 0) append(" • ")
                                    if (failedTasksCount > 0) append("$failedTasksCount failed task(s)")
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = TextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            Text("Review", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = BrandBlueBright)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }

                // Live Full-OS Telemetry Strip
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = BgVoid,
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        OverlordMetric("Agents", "$activeAgentsCount", BrandBlueBright)
                        OverlordMetric("Teams", "$teamsCount", BrandVioletBright)
                        OverlordMetric("Tasks", "${queuedTasksCount + runningTasksCount}", StatusCyan)
                        OverlordMetric("Flows", "${workflows.size}", StatusSuccess)
                        OverlordMetric("Mem", "$memoriesCount", TextPrimary)
                        OverlordMetric("Apps", "$connectedAppsCount", BrandBlue)
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Operational Control Strip across all existing modules
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OverlordActionPill("Create Agent", Icons.Outlined.SmartToy, BrandViolet) {
                        dialogInput = ""
                        dialogMode = OverlordDialogMode.AUTO_AGENT
                    }
                    OverlordActionPill("Assign / Plan", Icons.Outlined.AutoAwesome, BrandBlue) {
                        dialogInput = ""
                        dialogMode = OverlordDialogMode.AUTO_PLAN
                    }
                    OverlordActionPill("Run Queue", Icons.Outlined.PlayArrow, StatusSuccess) {
                        onRunQueuedTasks()
                    }
                    OverlordActionPill("Form Team", Icons.Outlined.Groups, BrandBlue) {
                        dialogInput = ""
                        dialogMode = OverlordDialogMode.AUTO_TEAM
                    }
                    OverlordActionPill("Meeting", Icons.Outlined.Forum, StatusCyan) {
                        dialogInput = ""
                        dialogMode = OverlordDialogMode.MEETING
                    }
                    OverlordActionPill("Workflow", Icons.Outlined.AccountTree, StatusSuccess) {
                        dialogMode = OverlordDialogMode.WORKFLOW_PICKER
                    }
                    OverlordActionPill("Memory", Icons.Outlined.Psychology, BrandViolet) {
                        memoryTitle = ""
                        dialogInput = ""
                        dialogMode = OverlordDialogMode.SAVE_MEMORY
                    }
                    OverlordActionPill("Monitor", Icons.Outlined.Sync, StatusCyan) {
                        dialogMode = OverlordDialogMode.BACKGROUND_HUB
                    }
                    OverlordActionPill("Connect", Icons.Outlined.AddLink, BrandBlue) {
                        sheetOpen = false
                        onOpenConnectHub("")
                    }
                    OverlordActionPill("Call Brief", Icons.Outlined.Phone, StatusSuccess) {
                        callNumber = tokenVault.getToken("voice_call_number").orEmpty()
                        callWebhookConfirm = false
                        dialogMode = OverlordDialogMode.VOICE_CALL
                    }
                }

                Spacer(Modifier.height(8.dp))

                if (aiHeadState.lastError.isNotBlank()) {
                    ErrorBanner(aiHeadState.lastError, Modifier.padding(bottom = 8.dp))
                }

                // Multi-turn Gemini Live-style Conversation Feed
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    if (aiHeadState.messages.isEmpty() && aiHeadState.streamingReply.isBlank()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = BrandBlueDim.copy(alpha = 0.42f),
                                border = BorderStroke(1.dp, BorderGlow),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        "Autonomous Controller Ready",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = BrandBlueBright
                                    )
                                    Text(
                                        "Speak or type in Hindi, Hinglish, or English. Tap the mic anytime to interrupt and issue a new command.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                    listOf(
                                        "Mere agents aur tasks ka status batao",
                                        "Create agent for social media strategy",
                                        "Run workflow",
                                        "Connect Gmail"
                                    ).forEach { prompt ->
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = SurfaceObsidian,
                                            border = BorderStroke(1.dp, BorderSubtle),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { handleCommand(prompt) }
                                        ) {
                                            Text(
                                                "“$prompt”",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = BrandBlueBright,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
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
                                border = if (isUser) null else BorderStroke(1.dp, BorderSubtle),
                                modifier = Modifier.widthIn(max = 310.dp)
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

                    if (aiHeadState.streamingReply.isNotBlank()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = BrandVioletDim.copy(alpha = 0.55f),
                                border = BorderStroke(1.dp, BrandViolet.copy(alpha = 0.3f)),
                                modifier = Modifier.widthIn(max = 310.dp)
                            ) {
                                Text(
                                    aiHeadState.streamingReply,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                                )
                            }
                        }
                    }
                }

                if (aiHeadState.isThinking || aiHeadState.isAutomating || aiHeadState.isMeetingRunning) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        color = BrandBlue,
                        trackColor = BrandBlueDim
                    )
                }

                // Voice (with barge-in) & Text Input Dock
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        placeholder = { Text("Command AI OVERLORD (HI / EN)…") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("overlord_input"),
                        shape = RoundedCornerShape(24.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = BrandBlue,
                            unfocusedBorderColor = BorderSubtle,
                            focusedContainerColor = BgVoid,
                            unfocusedContainerColor = BgVoid
                        )
                    )
                    FilledIconButton(
                        onClick = {
                            if (voiceState.coreState == VoiceCoreState.LISTENING || voiceState.coreState == VoiceCoreState.SPEAKING) {
                                voiceController.interruptOrBargeIn()
                            } else {
                                requestMicAndListen()
                            }
                        },
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = when (voiceState.coreState) {
                                VoiceCoreState.LISTENING -> StatusCyan
                                VoiceCoreState.SPEAKING -> StatusWarning
                                else -> SurfaceElevated
                            },
                            contentColor = if (voiceState.coreState == VoiceCoreState.LISTENING || voiceState.coreState == VoiceCoreState.SPEAKING) {
                                Color.White
                            } else {
                                BrandBlue
                            }
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("overlord_mic_button")
                    ) {
                        Icon(
                            when (voiceState.coreState) {
                                VoiceCoreState.LISTENING, VoiceCoreState.SPEAKING -> Icons.Outlined.Stop
                                else -> Icons.Outlined.Mic
                            },
                            contentDescription = "Voice command / interrupt"
                        )
                    }
                    FilledIconButton(
                        onClick = {
                            val txt = inputText
                            inputText = ""
                            handleCommand(txt)
                        },
                        enabled = inputText.isNotBlank() && !aiHeadState.isThinking,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = BrandBlue,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("overlord_send_button")
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = "Send command")
                    }
                }
            }
        }
    }

    // Operational Action Dialogs
    when (dialogMode) {
        OverlordDialogMode.NONE -> Unit
        OverlordDialogMode.AUTO_PLAN -> {
            AlertDialog(
                onDismissRequest = { dialogMode = OverlordDialogMode.NONE },
                containerColor = SurfaceObsidian,
                title = { Text("Assign & Plan Tasks") },
                text = {
                    OutlinedTextField(
                        value = dialogInput,
                        onValueChange = { dialogInput = it },
                        label = { Text("Goal or objective") },
                        placeholder = { Text("e.g., Plan launch checklist & assign agents") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    Button(
                        enabled = dialogInput.isNotBlank(),
                        onClick = {
                            val obj = dialogInput
                            dialogMode = OverlordDialogMode.NONE
                            sheetOpen = false
                            onPlanAndQueueObjective(obj)
                            onNavigate(WorkforceDestination.MANAGER)
                            speakIfEnabled("Autonomous plan queued in Manager AI.")
                        }
                    ) { Text("Plan & Assign") }
                },
                dismissButton = { TextButton(onClick = { dialogMode = OverlordDialogMode.NONE }) { Text("Cancel") } }
            )
        }
        OverlordDialogMode.AUTO_AGENT -> {
            AlertDialog(
                onDismissRequest = { dialogMode = OverlordDialogMode.NONE },
                containerColor = SurfaceObsidian,
                title = { Text("Auto-Create, Test & Register Agent") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Designs the agent with Gemini, runs a live smoke test, and registers it only if the test passes.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        OutlinedTextField(
                            value = dialogInput,
                            onValueChange = { dialogInput = it },
                            label = { Text("Agent role") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(
                        enabled = dialogInput.isNotBlank(),
                        onClick = {
                            val desc = dialogInput
                            dialogMode = OverlordDialogMode.NONE
                            onAutoCreateAgent(desc) { reply -> speakIfEnabled(reply.take(200)) }
                        }
                    ) { Text("Create & Test") }
                },
                dismissButton = { TextButton(onClick = { dialogMode = OverlordDialogMode.NONE }) { Text("Cancel") } }
            )
        }
        OverlordDialogMode.AUTO_TEAM -> {
            AlertDialog(
                onDismissRequest = { dialogMode = OverlordDialogMode.NONE },
                containerColor = SurfaceObsidian,
                title = { Text("Coordinate Team & Delegate") },
                text = {
                    OutlinedTextField(
                        value = dialogInput,
                        onValueChange = { dialogInput = it },
                        label = { Text("Mission objective") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    Button(
                        enabled = dialogInput.isNotBlank(),
                        onClick = {
                            val obj = dialogInput
                            dialogMode = OverlordDialogMode.NONE
                            onAutoCreateTeam(obj) { reply -> speakIfEnabled(reply.take(200)) }
                        }
                    ) { Text("Form Team") }
                },
                dismissButton = { TextButton(onClick = { dialogMode = OverlordDialogMode.NONE }) { Text("Cancel") } }
            )
        }
        OverlordDialogMode.MEETING -> {
            AlertDialog(
                onDismissRequest = { dialogMode = OverlordDialogMode.NONE },
                containerColor = SurfaceObsidian,
                title = { Text("Agent Coordination Meeting") },
                text = {
                    OutlinedTextField(
                        value = dialogInput,
                        onValueChange = { dialogInput = it },
                        label = { Text("Meeting agenda (optional)") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    Button(onClick = {
                        val topic = dialogInput
                        dialogMode = OverlordDialogMode.NONE
                        onRunMeeting(topic) { _ -> speakIfEnabled("Meeting report saved.") }
                    }) { Text("Start") }
                },
                dismissButton = { TextButton(onClick = { dialogMode = OverlordDialogMode.NONE }) { Text("Cancel") } }
            )
        }
        OverlordDialogMode.WORKFLOW_PICKER -> {
            AlertDialog(
                onDismissRequest = { dialogMode = OverlordDialogMode.NONE },
                containerColor = SurfaceObsidian,
                title = { Text("Execute Workflow") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (workflows.isEmpty()) {
                            Text("No workflows saved yet. Open Workflows to create one.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        } else {
                            workflows.take(8).forEach { wf ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = BgVoid,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            dialogMode = OverlordDialogMode.NONE
                                            onRunWorkflow(wf)
                                            speakIfEnabled("Executed workflow ${wf.name}.")
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(wf.name, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = TextPrimary)
                                            Text("Runs: ${wf.runCount} • ${wf.status}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                        }
                                        Icon(Icons.Outlined.PlayArrow, contentDescription = "Run", tint = StatusSuccess)
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        dialogMode = OverlordDialogMode.NONE
                        sheetOpen = false
                        onNavigate(WorkforceDestination.WORKFLOWS)
                    }) { Text("Manage") }
                },
                dismissButton = { TextButton(onClick = { dialogMode = OverlordDialogMode.NONE }) { Text("Close") } }
            )
        }
        OverlordDialogMode.SAVE_MEMORY -> {
            AlertDialog(
                onDismissRequest = { dialogMode = OverlordDialogMode.NONE },
                containerColor = SurfaceObsidian,
                title = { Text("Save to Shared Memory") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = memoryTitle,
                            onValueChange = { memoryTitle = it },
                            label = { Text("Title") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = dialogInput,
                            onValueChange = { dialogInput = it },
                            label = { Text("Fact or instruction") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(
                        enabled = dialogInput.isNotBlank(),
                        onClick = {
                            onSaveMemory(
                                MemoryRecord(
                                    category = MemoryCategory.USER_INPUT.name,
                                    title = memoryTitle.ifBlank { dialogInput.take(50) },
                                    content = dialogInput,
                                    sourceRef = "AI OVERLORD",
                                    createdBy = "User",
                                    verified = true
                                )
                            )
                            dialogMode = OverlordDialogMode.NONE
                            speakIfEnabled("Saved to Shared Memory.")
                        }
                    ) { Text("Save") }
                },
                dismissButton = { TextButton(onClick = { dialogMode = OverlordDialogMode.NONE }) { Text("Cancel") } }
            )
        }
        OverlordDialogMode.BACKGROUND_HUB -> {
            AlertDialog(
                onDismissRequest = { dialogMode = OverlordDialogMode.NONE },
                containerColor = SurfaceObsidian,
                title = { Text("Monitor, Alerts & Background Jobs") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(bgWorkSummary, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                        HorizontalDivider(color = BorderSubtle)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("15m Periodic Monitor", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                            Switch(
                                checked = periodicEnabled,
                                onCheckedChange = { enabled ->
                                    periodicEnabled = enabled
                                    if (enabled) WorkforceBackgroundScheduler.enablePeriodicMonitor(context)
                                    else WorkforceBackgroundScheduler.cancelPeriodicMonitor(context)
                                    scope.launch { bgWorkSummary = WorkforceBackgroundScheduler.getWorkSummary(context) }
                                }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Proactive Alerts", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
                                TextButton(onClick = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                                    Text("Allow")
                                }
                            } else {
                                Text(
                                    if (hasNotifPermission) "Enabled" else "Off",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (hasNotifPermission) StatusSuccess else StatusWarning
                                )
                            }
                        }
                        Button(
                            onClick = {
                                WorkforceBackgroundScheduler.runImmediateCheck(context)
                                onNotify("Background check queued.")
                                scope.launch { bgWorkSummary = WorkforceBackgroundScheduler.getWorkSummary(context) }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Run Background Check Now") }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        dialogMode = OverlordDialogMode.NONE
                        sheetOpen = false
                        onNavigate(WorkforceDestination.MONITOR)
                    }) { Text("Open Monitor") }
                },
                dismissButton = { TextButton(onClick = { dialogMode = OverlordDialogMode.NONE }) { Text("Close") } }
            )
        }
        OverlordDialogMode.VOICE_CALL -> {
            AlertDialog(
                onDismissRequest = { dialogMode = OverlordDialogMode.NONE },
                containerColor = SurfaceObsidian,
                title = { Text("Authorized Voice Briefing") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(briefingSummary, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                        OutlinedButton(
                            onClick = { speakIfEnabled(briefingSummary) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Speak Live Briefing") }
                        OutlinedTextField(
                            value = callNumber,
                            onValueChange = { callNumber = it },
                            label = { Text("Callback Number (optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                if (callNumber.isNotBlank()) tokenVault.saveToken("voice_call_number", callNumber)
                                val ok = VoiceCallUpdateHelper.openDialerWithNumber(context, callNumber)
                                onNotify(if (ok) "Opened Dialer for confirmation." else "No dialer app available.")
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Open Dialer") }
                        OutlinedTextField(
                            value = callWebhookUrl,
                            onValueChange = { callWebhookUrl = it },
                            label = { Text("HTTPS Voice Webhook (optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = callWebhookConfirm, onCheckedChange = { callWebhookConfirm = it })
                            Text("Confirm webhook trigger", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                        if (isTriggeringCall) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                },
                confirmButton = {
                    Button(
                        enabled = callWebhookConfirm && callWebhookUrl.isNotBlank() && !isTriggeringCall,
                        onClick = {
                            isTriggeringCall = true
                            val token = tokenVault.getToken("voice_call_webhook_token").orEmpty()
                            scope.launch {
                                val res = VoiceCallUpdateHelper.triggerAuthorizedCallWebhook(
                                    webhookUrl = callWebhookUrl,
                                    bearerToken = token,
                                    phoneNumber = callNumber,
                                    briefingText = briefingSummary
                                )
                                isTriggeringCall = false
                                res.onSuccess { msg ->
                                    onNotify(msg)
                                    dialogMode = OverlordDialogMode.NONE
                                }.onFailure { err -> onNotify(err.localizedMessage ?: "Webhook failed.") }
                            }
                        }
                    ) { Text("Send") }
                },
                dismissButton = { TextButton(onClick = { dialogMode = OverlordDialogMode.NONE }) { Text("Close") } }
            )
        }
    }
}

@Composable
private fun OverlordMetric(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = color)
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
    }
}

@Composable
private fun OverlordActionPill(
    label: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = tint.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.25f)),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = tint, maxLines = 1)
        }
    }
}
