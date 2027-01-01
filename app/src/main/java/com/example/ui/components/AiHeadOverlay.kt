package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.example.core.AssistantIntent
import com.example.core.SecureTokenVault
import com.example.core.VoiceCallUpdateHelper
import com.example.core.VoiceCommandEngine
import com.example.core.WorkforceBackgroundScheduler
import com.example.core.WorkforceNotifier
import com.example.core.routeAssistantCommand
import com.example.ui.AiHeadUiState
import com.example.ui.WorkforceDestination
import com.example.ui.theme.*
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class AiHeadVisualState {
    IDLE,
    LISTENING,
    THINKING,
    RUNNING,
    ERROR
}

private enum class AiHeadDialogMode {
    NONE,
    AUTO_PLAN,
    AUTO_AGENT,
    AUTO_TEAM,
    MEETING,
    VOICE_CALL,
    BACKGROUND_HUB
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiHeadOverlay(
    aiHeadState: AiHeadUiState,
    activeAgentsCount: Int,
    queuedTasksCount: Int,
    runningTasksCount: Int,
    pendingApprovalsCount: Int,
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
    onNavigate: (WorkforceDestination) -> Unit,
    onOpenConnectHub: (String) -> Unit,
    onOpenEmailDraft: (String) -> Unit,
    onOpenCalendarDraft: (String) -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val voiceEngine = remember(context) { VoiceCommandEngine(context) }
    val tokenVault = remember(context) { SecureTokenVault(context) }

    DisposableEffect(voiceEngine) {
        onDispose { voiceEngine.release() }
    }

    var sheetOpen by remember { mutableStateOf(false) }
    var isListening by remember { mutableStateOf(false) }
    var ttsEnabled by remember { mutableStateOf(true) }
    var inputText by remember { mutableStateOf("") }
    var dialogMode by remember { mutableStateOf(AiHeadDialogMode.NONE) }
    var dialogInput by remember { mutableStateOf("") }

    var periodicEnabled by remember { mutableStateOf(false) }
    var bgWorkSummary by remember { mutableStateOf("Tap Refresh to check WorkManager status.") }
    var hasNotifPermission by remember { mutableStateOf(WorkforceNotifier.hasPermission(context)) }

    var callNumber by remember { mutableStateOf(tokenVault.getToken("voice_call_number").orEmpty()) }
    var callWebhookUrl by remember { mutableStateOf("") }
    var callWebhookConfirm by remember { mutableStateOf(false) }
    var isTriggeringCall by remember { mutableStateOf(false) }

    val visualState = when {
        isListening -> AiHeadVisualState.LISTENING
        aiHeadState.lastError.isNotBlank() && !aiHeadState.isThinking -> AiHeadVisualState.ERROR
        aiHeadState.isThinking || aiHeadState.isMeetingRunning || aiHeadState.isAutomating -> AiHeadVisualState.THINKING
        isQueueExecuting || runningTasksCount > 0 -> AiHeadVisualState.RUNNING
        else -> AiHeadVisualState.IDLE
    }

    fun speakIfEnabled(text: String) {
        if (ttsEnabled && text.isNotBlank()) {
            voiceEngine.speak(text)
        }
    }

    fun handleCommand(raw: String) {
        val clean = raw.trim()
        if (clean.isBlank()) return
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
                speakIfEnabled("Opening Settings and Firebase diagnostics.")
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
                onSendMessage(clean) { reply ->
                    speakIfEnabled(reply)
                }
            }
        }
    }

    fun startVoiceCapture() {
        voiceEngine.startListening(
            onResult = { heard ->
                inputText = heard
                handleCommand(heard)
            },
            onError = { err -> onNotify(err) },
            onListeningChange = { listening -> isListening = listening }
        )
    }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startVoiceCapture() else onNotify("Microphone permission denied.")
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
        if (granted) startVoiceCapture() else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    LaunchedEffect(dialogMode) {
        if (dialogMode == AiHeadDialogMode.BACKGROUND_HUB) {
            bgWorkSummary = WorkforceBackgroundScheduler.getWorkSummary(context)
        }
    }

    // Floating draggable AI HEAD Orb overlay (in-app, zero SYSTEM_ALERT_WINDOW needed)
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val orbSizeDp = 64.dp
        val marginPx = with(density) { 14.dp.toPx() }
        val bottomSafePx = with(density) { 92.dp.toPx() }
        val maxXPx = (constraints.maxWidth - with(density) { orbSizeDp.toPx() } - marginPx).coerceAtLeast(marginPx)
        val maxYPx = (constraints.maxHeight - with(density) { orbSizeDp.toPx() } - bottomSafePx).coerceAtLeast(marginPx)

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
            AiHeadOrbButton(
                visualState = visualState,
                badgeCount = pendingApprovalsCount,
                onClick = { sheetOpen = true },
                modifier = Modifier.testTag("ai_head_floating_orb")
            )
        }
    }

    if (sheetOpen) {
        val listState = rememberLazyListState()
        LaunchedEffect(aiHeadState.messages.size, aiHeadState.streamingReply.length) {
            if (aiHeadState.messages.isNotEmpty() || aiHeadState.streamingReply.isNotEmpty()) {
                val target = (aiHeadState.messages.size + if (aiHeadState.streamingReply.isNotEmpty()) 1 else 0)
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
                    .fillMaxHeight(0.86f)
                    .padding(horizontal = 16.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AiHeadMiniOrb(visualState = visualState, sizeDp = 42.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "AI HEAD",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                        Text(
                            if (isListening) "Listening..." else aiHeadState.activeStatus,
                            style = MaterialTheme.typography.bodySmall,
                            color = when (visualState) {
                                AiHeadVisualState.LISTENING -> StatusCyan
                                AiHeadVisualState.ERROR -> StatusError
                                AiHeadVisualState.THINKING -> BrandViolet
                                AiHeadVisualState.RUNNING -> StatusSuccess
                                AiHeadVisualState.IDLE -> TextSecondary
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = { ttsEnabled = !ttsEnabled },
                        modifier = Modifier.testTag("ai_head_tts_toggle")
                    ) {
                        Icon(
                            if (ttsEnabled) Icons.AutoMirrored.Outlined.VolumeUp else Icons.AutoMirrored.Outlined.VolumeOff,
                            contentDescription = if (ttsEnabled) "Mute voice reply" else "Enable voice reply",
                            tint = if (ttsEnabled) BrandBlue else TextMuted
                        )
                    }
                    IconButton(
                        onClick = onClearChat,
                        modifier = Modifier.testTag("ai_head_clear_chat")
                    ) {
                        Icon(Icons.Outlined.DeleteSweep, contentDescription = "Clear AI HEAD conversation", tint = TextSecondary)
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Live Telemetry Strip
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = BgVoid,
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MiniMetric("Agents", "$activeAgentsCount", BrandBlueBright)
                        MiniMetric("Queue", "$queuedTasksCount", StatusCyan)
                        MiniMetric("Run", "$runningTasksCount", StatusSuccess)
                        MiniMetric("Approvals", "$pendingApprovalsCount", if (pendingApprovalsCount > 0) StatusWarning else TextSecondary)
                        MiniMetric("Apps", "$connectedAppsCount", BrandVioletBright)
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Central Command Action Strip covering all capabilities
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HeadActionPill("Auto Plan", Icons.Outlined.AutoAwesome, BrandBlue) {
                        dialogInput = ""
                        dialogMode = AiHeadDialogMode.AUTO_PLAN
                    }
                    HeadActionPill("Auto Agent", Icons.Outlined.SmartToy, BrandViolet) {
                        dialogInput = ""
                        dialogMode = AiHeadDialogMode.AUTO_AGENT
                    }
                    HeadActionPill("Auto Team", Icons.Outlined.Groups, BrandBlue) {
                        dialogInput = ""
                        dialogMode = AiHeadDialogMode.AUTO_TEAM
                    }
                    HeadActionPill("Meeting", Icons.Outlined.Forum, StatusCyan) {
                        dialogInput = ""
                        dialogMode = AiHeadDialogMode.MEETING
                    }
                    HeadActionPill("Run Queue", Icons.Outlined.PlayArrow, StatusSuccess) {
                        onRunQueuedTasks()
                    }
                    HeadActionPill("Connect Apps", Icons.Outlined.AddLink, BrandBlue) {
                        sheetOpen = false
                        onOpenConnectHub("")
                    }
                    HeadActionPill("Tokens", Icons.Outlined.Key, BrandViolet) {
                        sheetOpen = false
                        onNavigate(WorkforceDestination.TOKEN_MANAGER)
                    }
                    HeadActionPill("Background", Icons.Outlined.Sync, StatusCyan) {
                        dialogMode = AiHeadDialogMode.BACKGROUND_HUB
                    }
                    HeadActionPill("Call Update", Icons.Outlined.Phone, StatusSuccess) {
                        callNumber = tokenVault.getToken("voice_call_number").orEmpty()
                        callWebhookConfirm = false
                        dialogMode = AiHeadDialogMode.VOICE_CALL
                    }
                }

                Spacer(Modifier.height(10.dp))

                if (aiHeadState.lastError.isNotBlank()) {
                    ErrorBanner(aiHeadState.lastError, Modifier.padding(bottom = 8.dp))
                }

                // Multi-turn Chat Stream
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
                                shape = RoundedCornerShape(16.dp),
                                color = BrandBlueDim.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, BorderGlow),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        "Central Command Ready",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = BrandBlueBright
                                    )
                                    Text(
                                        "Speak or type in English, Hindi, or Hinglish to control agents, teams, apps, meetings, background checks, and secure tokens.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    listOf(
                                        "Summarize my workspace status",
                                        "Connect Gmail",
                                        "Draft an email update",
                                        "Open Token Manager"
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
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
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
                                color = BrandVioletDim.copy(alpha = 0.6f),
                                border = BorderStroke(1.dp, BrandViolet.copy(alpha = 0.35f)),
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

                // Bottom Input Bar
                if (aiHeadState.isThinking || aiHeadState.isAutomating || aiHeadState.isMeetingRunning) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        color = BrandBlue,
                        trackColor = BrandBlueDim
                    )
                }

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
                        placeholder = { Text("Ask AI HEAD (EN / HI / Hinglish)...") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ai_head_input"),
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
                            if (isListening) voiceEngine.stopListening() else requestMicAndListen()
                        },
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = if (isListening) StatusCyan else SurfaceElevated,
                            contentColor = if (isListening) Color.White else BrandBlue
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("ai_head_mic_button")
                    ) {
                        Icon(
                            if (isListening) Icons.Outlined.Stop else Icons.Outlined.Mic,
                            contentDescription = "Voice command"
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
                            .testTag("ai_head_send_button")
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = "Send to AI HEAD")
                    }
                }
            }
        }
    }

    // Specialized Dialogs inside AI HEAD
    when (dialogMode) {
        AiHeadDialogMode.NONE -> Unit
        AiHeadDialogMode.AUTO_PLAN -> {
            AlertDialog(
                onDismissRequest = { dialogMode = AiHeadDialogMode.NONE },
                containerColor = SurfaceObsidian,
                title = { Text("Autonomous Plan & Queue") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Manager AI (Gemini) decomposes your goal into subtasks, flags risky actions for human approval, and queues safe tasks for autonomous execution.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        OutlinedTextField(
                            value = dialogInput,
                            onValueChange = { dialogInput = it },
                            label = { Text("Enter goal or objective") },
                            placeholder = { Text("e.g., Audit my onboarding flow and draft updates") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val obj = dialogInput
                            dialogMode = AiHeadDialogMode.NONE
                            sheetOpen = false
                            onPlanAndQueueObjective(obj)
                            onNavigate(WorkforceDestination.MANAGER)
                            speakIfEnabled("Autonomous plan started in Manager AI.")
                        },
                        enabled = dialogInput.isNotBlank()
                    ) { Text("Plan & Open") }
                },
                dismissButton = {
                    TextButton(onClick = { dialogMode = AiHeadDialogMode.NONE }) { Text("Cancel") }
                }
            )
        }
        AiHeadDialogMode.AUTO_AGENT -> {
            AlertDialog(
                onDismissRequest = { dialogMode = AiHeadDialogMode.NONE },
                containerColor = SurfaceObsidian,
                title = { Text("Auto-Create, Test & Register Agent") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Gemini will design the specialist agent, run a live smoke test, and register it into Firestore only if the test passes.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        OutlinedTextField(
                            value = dialogInput,
                            onValueChange = { dialogInput = it },
                            label = { Text("Describe the agent role") },
                            placeholder = { Text("e.g., GST & Invoice Reviewer for India SMEs") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val desc = dialogInput
                            dialogMode = AiHeadDialogMode.NONE
                            onAutoCreateAgent(desc) { reply -> speakIfEnabled(reply.take(200)) }
                        },
                        enabled = dialogInput.isNotBlank()
                    ) { Text("Create & Test") }
                },
                dismissButton = {
                    TextButton(onClick = { dialogMode = AiHeadDialogMode.NONE }) { Text("Cancel") }
                }
            )
        }
        AiHeadDialogMode.AUTO_TEAM -> {
            AlertDialog(
                onDismissRequest = { dialogMode = AiHeadDialogMode.NONE },
                containerColor = SurfaceObsidian,
                title = { Text("Auto-Create Team & Delegate") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Gemini assembles a mission team from your enabled agents, saves it to Agent Teams, and delegates tasks (flagging risky actions for approval).",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        OutlinedTextField(
                            value = dialogInput,
                            onValueChange = { dialogInput = it },
                            label = { Text("Mission objective") },
                            placeholder = { Text("e.g., Launch marketing plan for AI Workforce") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val obj = dialogInput
                            dialogMode = AiHeadDialogMode.NONE
                            onAutoCreateTeam(obj) { reply -> speakIfEnabled(reply.take(200)) }
                        },
                        enabled = dialogInput.isNotBlank()
                    ) { Text("Form Team") }
                },
                dismissButton = {
                    TextButton(onClick = { dialogMode = AiHeadDialogMode.NONE }) { Text("Cancel") }
                }
            )
        }
        AiHeadDialogMode.MEETING -> {
            AlertDialog(
                onDismissRequest = { dialogMode = AiHeadDialogMode.NONE },
                containerColor = SurfaceObsidian,
                title = { Text("Run Coordination Meeting") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Gemini chairs a structured coordination meeting across active agents and saves minutes to Communication Centre and Reports.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        OutlinedTextField(
                            value = dialogInput,
                            onValueChange = { dialogInput = it },
                            label = { Text("Meeting agenda (optional)") },
                            placeholder = { Text("Sprint blockers, approvals & next actions") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val topic = dialogInput
                            dialogMode = AiHeadDialogMode.NONE
                            onRunMeeting(topic) { _ -> speakIfEnabled("Coordination meeting report saved.") }
                        }
                    ) { Text("Start Meeting") }
                },
                dismissButton = {
                    TextButton(onClick = { dialogMode = AiHeadDialogMode.NONE }) { Text("Cancel") }
                }
            )
        }
        AiHeadDialogMode.BACKGROUND_HUB -> {
            AlertDialog(
                onDismissRequest = { dialogMode = AiHeadDialogMode.NONE },
                containerColor = SurfaceObsidian,
                title = { Text("Background Tasks & Notifications") },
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
                                    if (enabled) {
                                        WorkforceBackgroundScheduler.enablePeriodicMonitor(context)
                                        onNotify("Periodic background monitoring enabled (every 15 min).")
                                    } else {
                                        WorkforceBackgroundScheduler.cancelPeriodicMonitor(context)
                                        onNotify("Periodic background monitoring turned off.")
                                    }
                                    scope.launch { bgWorkSummary = WorkforceBackgroundScheduler.getWorkSummary(context) }
                                }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Proactive Notifications", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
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
                                onNotify("Background check queued with WorkManager.")
                                scope.launch { bgWorkSummary = WorkforceBackgroundScheduler.getWorkSummary(context) }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Run Background Check Now")
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        scope.launch { bgWorkSummary = WorkforceBackgroundScheduler.getWorkSummary(context) }
                    }) { Text("Refresh") }
                },
                dismissButton = {
                    TextButton(onClick = { dialogMode = AiHeadDialogMode.NONE }) { Text("Close") }
                }
            )
        }
        AiHeadDialogMode.VOICE_CALL -> {
            AlertDialog(
                onDismissRequest = { dialogMode = AiHeadDialogMode.NONE },
                containerColor = SurfaceObsidian,
                title = { Text("Authorized Voice-Call Update") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            briefingSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary
                        )
                        OutlinedButton(
                            onClick = { speakIfEnabled(briefingSummary) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Play On-Device Voice Briefing")
                        }
                        HorizontalDivider(color = BorderSubtle)
                        OutlinedTextField(
                            value = callNumber,
                            onValueChange = { callNumber = it },
                            label = { Text("Callback Number (optional)") },
                            placeholder = { Text("+91XXXXXXXXXX") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                if (callNumber.isNotBlank()) tokenVault.saveToken("voice_call_number", callNumber)
                                val ok = VoiceCallUpdateHelper.openDialerWithNumber(context, callNumber)
                                onNotify(if (ok) "Opened Android Dialer for your confirmation." else "No dialer app available.")
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Open Dialer (Zero Permission)")
                        }
                        OutlinedTextField(
                            value = callWebhookUrl,
                            onValueChange = { callWebhookUrl = it },
                            label = { Text("HTTPS Voice Webhook (Twilio/SIP Proxy)") },
                            placeholder = { Text("https://your-server.example/call") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = callWebhookConfirm,
                                onCheckedChange = { callWebhookConfirm = it }
                            )
                            Text(
                                "I authorize sending this briefing to my webhook.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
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
                                    dialogMode = AiHeadDialogMode.NONE
                                }.onFailure { err ->
                                    onNotify(err.localizedMessage ?: "Webhook failed.")
                                }
                            }
                        }
                    ) { Text("Send Webhook") }
                },
                dismissButton = {
                    TextButton(onClick = { dialogMode = AiHeadDialogMode.NONE }) { Text("Close") }
                }
            )
        }
    }
}

@Composable
private fun AiHeadOrbButton(
    visualState: AiHeadVisualState,
    badgeCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(64.dp)
            .shadow(elevation = 10.dp, shape = CircleShape, spotColor = BrandBlue.copy(alpha = 0.45f))
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        AiHeadMiniOrb(visualState = visualState, sizeDp = 64.dp)
        if (badgeCount > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(StatusWarning),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (badgeCount > 9) "9+" else "$badgeCount",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = Color.White
                )
            }
        }
    }
}

@Composable
fun AiHeadMiniOrb(
    visualState: AiHeadVisualState,
    sizeDp: androidx.compose.ui.unit.Dp
) {
    val transition = rememberInfiniteTransition(label = "ai_head_orb")
    val spin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (visualState) {
                    AiHeadVisualState.THINKING -> 1400
                    AiHeadVisualState.LISTENING -> 2000
                    AiHeadVisualState.RUNNING -> 2800
                    else -> 6500
                },
                easing = LinearEasing
            )
        ),
        label = "spin"
    )
    val pulse by transition.animateFloat(
        initialValue = 0.86f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    val (coreColor, ringColor, glowColor) = when (visualState) {
        AiHeadVisualState.LISTENING -> Triple(StatusCyan, Color.White, StatusCyan)
        AiHeadVisualState.THINKING -> Triple(BrandViolet, StatusCyan, BrandViolet)
        AiHeadVisualState.RUNNING -> Triple(StatusSuccess, Color.White, StatusSuccess)
        AiHeadVisualState.ERROR -> Triple(StatusError, Color.White, StatusError)
        AiHeadVisualState.IDLE -> Triple(BrandBlue, StatusCyan, BrandBlueBright)
    }

    Canvas(modifier = Modifier.size(sizeDp)) {
        val w = size.width
        val h = size.height
        val c = Offset(w / 2f, h / 2f)
        val r = minOf(w, h) / 2f

        // Crisp porcelain/cobalt circular shell
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(coreColor, Color(0xFF0F172A)),
                center = c,
                radius = r
            ),
            radius = r,
            center = c
        )

        // Rotating JARVIS outer segmented arc
        val outerInset = r * 0.14f
        drawArc(
            color = ringColor.copy(alpha = 0.85f),
            startAngle = spin,
            sweepAngle = 110f,
            useCenter = false,
            topLeft = Offset(outerInset, outerInset),
            size = Size(w - outerInset * 2, h - outerInset * 2),
            style = Stroke(width = r * 0.08f, cap = StrokeCap.Round)
        )
        drawArc(
            color = glowColor.copy(alpha = 0.7f),
            startAngle = spin + 180f,
            sweepAngle = 80f,
            useCenter = false,
            topLeft = Offset(outerInset, outerInset),
            size = Size(w - outerInset * 2, h - outerInset * 2),
            style = Stroke(width = r * 0.06f, cap = StrokeCap.Round)
        )

        // Counter-rotating inner arc
        val innerInset = r * 0.32f
        drawArc(
            color = Color.White.copy(alpha = 0.65f),
            startAngle = -spin * 1.4f,
            sweepAngle = 140f,
            useCenter = false,
            topLeft = Offset(innerInset, innerInset),
            size = Size(w - innerInset * 2, h - innerInset * 2),
            style = Stroke(width = r * 0.055f, cap = StrokeCap.Round)
        )

        // Pulsing arc-reactor core
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White, ringColor, coreColor.copy(alpha = 0f)),
                center = c,
                radius = r * 0.42f * pulse
            ),
            radius = r * 0.42f * pulse,
            center = c
        )
    }
}

@Composable
private fun MiniMetric(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = color)
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
    }
}

@Composable
private fun HeadActionPill(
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
