package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.PendingSafetyApproval
import com.example.core.SpatialMode
import com.example.core.VoiceCoreState
import com.example.ui.theme.*
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Centered floating top pill header — calm, compact, never a heavy full-width bar.
 */
@Composable
fun FloatingTopPillHeader(
    activeMode: SpatialMode,
    onSelectMode: (SpatialMode) -> Unit,
    bridgeConnected: Boolean,
    isPaused: Boolean,
    onTogglePause: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(32.dp),
        color = SurfaceObsidian.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, BorderSubtle),
        shadowElevation = 6.dp,
        modifier = modifier
            .padding(horizontal = 12.dp)
            .widthIn(max = 620.dp)
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Logo dot
            Box(
                modifier = Modifier
                    .padding(start = 6.dp, end = 4.dp)
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(BrandBlue, StatusCyan)))
            )

            // Mode Switcher Pills
            SpatialMode.entries.forEach { mode ->
                val selected = activeMode == mode
                val bgColor by animateColorAsState(
                    if (selected) BrandBlueDim else Color.Transparent,
                    label = "mode_pill_bg"
                )
                val fgColor by animateColorAsState(
                    if (selected) BrandBlueBright else TextSecondary,
                    label = "mode_pill_fg"
                )
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(22.dp))
                        .background(bgColor)
                        .clickable { onSelectMode(mode) }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("spatial_mode_${mode.sectionKey}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        mode.label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = fgColor,
                        maxLines = 1
                    )
                }
            }

            // Divider dot
            Box(
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .width(1.dp)
                    .height(18.dp)
                    .background(BorderSubtle)
            )

            // Android Bridge Live Status Dot
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(horizontal = 6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (bridgeConnected) StatusSuccess else StatusWarning)
                )
                Text(
                    if (bridgeConnected) "Bridge" else "Preview",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    maxLines = 1
                )
            }

            // Quick Pause Button
            IconButton(
                onClick = onTogglePause,
                modifier = Modifier.testTag("spatial_pause_button")
            ) {
                Icon(
                    if (isPaused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
                    contentDescription = if (isPaused) "Resume Voice Live" else "Pause Voice Live",
                    tint = if (isPaused) BrandBlue else TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/**
 * Fluid organic Voice Core / Orb that smoothly morphs across all 5 audio states:
 * Idle, Listening, Thinking, Speaking, and Interrupted.
 */
@Composable
fun SculptedVoiceCoreOrb(
    coreState: VoiceCoreState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "voice_core_fluid")

    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (coreState) {
                    VoiceCoreState.LISTENING -> 1900
                    VoiceCoreState.THINKING -> 1600
                    VoiceCoreState.SPEAKING -> 1250
                    VoiceCoreState.INTERRUPTED -> 700
                    VoiceCoreState.IDLE -> 4800
                },
                easing = LinearEasing
            )
        ),
        label = "phase"
    )

    val breath by transition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (coreState) {
                    VoiceCoreState.SPEAKING -> 580
                    VoiceCoreState.LISTENING -> 850
                    else -> 2400
                },
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breath"
    )

    val primaryAccent by animateColorAsState(
        when (coreState) {
            VoiceCoreState.IDLE -> Color(0xFF4F46E5)
            VoiceCoreState.LISTENING -> Color(0xFF4338CA)
            VoiceCoreState.THINKING -> Color(0xFF6366F1)
            VoiceCoreState.SPEAKING -> Color(0xFF0D9488)
            VoiceCoreState.INTERRUPTED -> Color(0xFFD97706)
        },
        animationSpec = tween(260),
        label = "orb_primary"
    )

    val secondaryAccent by animateColorAsState(
        when (coreState) {
            VoiceCoreState.IDLE -> Color(0xFF93C5FD)
            VoiceCoreState.LISTENING -> Color(0xFF6366F1)
            VoiceCoreState.THINKING -> Color(0xFF14B8A6)
            VoiceCoreState.SPEAKING -> Color(0xFF38BDF8)
            VoiceCoreState.INTERRUPTED -> Color(0xFFFBBF24)
        },
        animationSpec = tween(260),
        label = "orb_secondary"
    )

    Box(
        modifier = modifier
            .size(230.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag("spatial_voice_orb"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val center = Offset(w / 2f, h / 2f)
            val maxR = minOf(w, h) / 2f

            // 1. Soft atmospheric breathing halo
            val haloAlpha = when (coreState) {
                VoiceCoreState.IDLE -> 0.12f
                VoiceCoreState.LISTENING -> 0.22f
                VoiceCoreState.THINKING -> 0.18f
                VoiceCoreState.SPEAKING -> 0.26f
                VoiceCoreState.INTERRUPTED -> 0.28f
            }
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(primaryAccent.copy(alpha = haloAlpha), Color.Transparent),
                    center = center,
                    radius = maxR * breath
                ),
                radius = maxR * breath,
                center = center
            )

            // 2. Listening indigo ripple rings
            if (coreState == VoiceCoreState.LISTENING || coreState == VoiceCoreState.SPEAKING) {
                val p1 = (phase / (2 * PI).toFloat())
                val p2 = ((phase / (2 * PI).toFloat()) + 0.5f) % 1f
                listOf(p1, p2).forEach { progress ->
                    val r = maxR * (0.48f + progress * 0.48f)
                    val a = (1f - progress) * 0.34f
                    drawCircle(
                        color = primaryAccent.copy(alpha = a),
                        radius = r,
                        center = center,
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
            }

            // 3. Thinking orbital shimmer arcs
            if (coreState == VoiceCoreState.THINKING) {
                val angle = (phase * 180f / PI).toFloat()
                val inset = maxR * 0.2f
                drawArc(
                    color = primaryAccent.copy(alpha = 0.55f),
                    startAngle = angle,
                    sweepAngle = 95f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = Size(w - inset * 2, h - inset * 2),
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )
                drawArc(
                    color = secondaryAccent.copy(alpha = 0.65f),
                    startAngle = -angle * 1.25f + 120f,
                    sweepAngle = 70f,
                    useCenter = false,
                    topLeft = Offset(inset + 12f, inset + 12f),
                    size = Size(w - (inset + 12f) * 2, h - (inset + 12f) * 2),
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // 4. Harmonic speaking wave orbs
            val coreR = maxR * 0.46f * when (coreState) {
                VoiceCoreState.INTERRUPTED -> 0.88f
                else -> (0.94f + (breath - 0.92f) * 0.5f)
            }
            val wobbleAmp = when (coreState) {
                VoiceCoreState.SPEAKING -> maxR * 0.055f
                VoiceCoreState.LISTENING -> maxR * 0.032f
                VoiceCoreState.THINKING -> maxR * 0.025f
                else -> maxR * 0.012f
            }

            // Outer translucent pearl shell
            drawCircle(
                color = Color.White.copy(alpha = 0.85f),
                radius = coreR + 10.dp.toPx(),
                center = center
            )

            // Fluid layered morph lobes
            val lobe1 = Offset(
                center.x + cos(phase) * wobbleAmp,
                center.y + sin(phase * 1.3f) * wobbleAmp
            )
            val lobe2 = Offset(
                center.x - cos(phase * 0.9f) * wobbleAmp,
                center.y + sin(phase * 1.1f) * wobbleAmp
            )
            drawCircle(
                brush = Brush.linearGradient(listOf(primaryAccent, secondaryAccent)),
                radius = coreR,
                center = lobe1,
                alpha = 0.88f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.72f), secondaryAccent.copy(alpha = 0.25f), Color.Transparent),
                    center = Offset(lobe2.x - coreR * 0.25f, lobe2.y - coreR * 0.28f),
                    radius = coreR * 0.9f
                ),
                radius = coreR * 0.92f,
                center = lobe2
            )

            // Fine specular highlight rim
            drawCircle(
                color = Color.White.copy(alpha = 0.55f),
                radius = coreR * 0.99f,
                center = center,
                style = Stroke(width = 1.5.dp.toPx())
            )
        }
    }
}

/**
 * Floating Safety Approval Card — appears cleanly above the dock before high-impact actions.
 */
@Composable
fun FloatingSafetyApprovalCard(
    approval: PendingSafetyApproval,
    onApprove: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = SurfaceObsidian,
        border = BorderStroke(1.dp, StatusWarning.copy(alpha = 0.4f)),
        shadowElevation = 10.dp,
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 540.dp)
            .padding(horizontal = 16.dp)
            .testTag("safety_approval_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(StatusWarningContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Outlined.Shield, contentDescription = null, tint = StatusWarning, modifier = Modifier.size(16.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(approval.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = TextPrimary)
                    Text(approval.impactLabel, style = MaterialTheme.typography.labelSmall, color = StatusWarning)
                }
            }
            Text(approval.description, style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier.testTag("safety_approval_cancel")
                ) {
                    Text("Cancel", color = TextSecondary)
                }
                Button(
                    onClick = onApprove,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BrandBlue, contentColor = Color.White),
                    modifier = Modifier.testTag("safety_approval_approve")
                ) {
                    Text("Approve")
                }
            }
        }
    }
}

/**
 * Minimal Floating Bottom Action Dock:
 * Large Mic Mute/Unmute circle, End Session icon, Quick Type input pill, and Active Tasks pill.
 */
@Composable
fun FloatingBottomActionDock(
    isListening: Boolean,
    isMuted: Boolean,
    activeTasksCount: Int,
    quickTypeExpanded: Boolean,
    quickTypeText: String,
    onQuickTypeChange: (String) -> Unit,
    onToggleQuickType: () -> Unit,
    onSubmitQuickType: () -> Unit,
    onMicClick: () -> Unit,
    onEndSession: () -> Unit,
    onOpenTasksSheet: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 560.dp)
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (quickTypeExpanded) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = SurfaceObsidian,
                border = BorderStroke(1.dp, BorderSubtle),
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextField(
                        value = quickTypeText,
                        onValueChange = onQuickTypeChange,
                        placeholder = { Text("Ask or run a phone action…", color = TextMuted) },
                        singleLine = true,
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("spatial_quick_type_input")
                    )
                    FilledIconButton(
                        onClick = onSubmitQuickType,
                        enabled = quickTypeText.isNotBlank(),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = BrandBlue,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = "Send command")
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(36.dp),
            color = SurfaceObsidian.copy(alpha = 0.96f),
            border = BorderStroke(1.dp, BorderSubtle),
            shadowElevation = 8.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Quick Type toggle pill
                IconButton(
                    onClick = onToggleQuickType,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(if (quickTypeExpanded) BrandBlueDim else SurfaceElevated)
                        .testTag("spatial_quick_type_toggle")
                ) {
                    Icon(
                        Icons.Outlined.Keyboard,
                        contentDescription = "Quick type",
                        tint = if (quickTypeExpanded) BrandBlueBright else TextSecondary
                    )
                }

                // Large primary Mic / Unmute circle
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .shadow(6.dp, CircleShape, spotColor = BrandBlue.copy(alpha = 0.35f))
                        .clip(CircleShape)
                        .background(
                            when {
                                isListening -> StatusSuccess
                                isMuted -> TextMuted
                                else -> BrandBlue
                            }
                        )
                        .clickable(onClick = onMicClick)
                        .testTag("spatial_mic_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        when {
                            isMuted -> Icons.Outlined.MicOff
                            isListening -> Icons.Outlined.GraphicEq
                            else -> Icons.Outlined.Mic
                        },
                        contentDescription = if (isMuted) "Unmute microphone" else "Start listening",
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }

                // End session icon
                IconButton(
                    onClick = onEndSession,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(SurfaceElevated)
                        .testTag("spatial_end_session")
                ) {
                    Icon(Icons.Outlined.Close, contentDescription = "End voice session", tint = TextSecondary)
                }

                // Active Tasks counter pill
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = if (activeTasksCount > 0) BrandBlueDim else SurfaceElevated,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable(onClick = onOpenTasksSheet)
                        .testTag("spatial_active_tasks_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (activeTasksCount > 0) BrandBlue else TextMuted)
                        )
                        Text(
                            "$activeTasksCount Tasks",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = if (activeTasksCount > 0) BrandBlueBright else TextSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
