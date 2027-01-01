package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.StatusError

enum class OverlordExpression(val label: String) {
    IDLE("Standing By"),
    LISTENING("Listening"),
    THINKING("Analyzing"),
    SPEAKING("Speaking"),
    EXECUTING("Executing"),
    ALERT("Alert"),
    INTERRUPTED("Interrupted")
}

/**
 * Iron Man-inspired animated armored AI OVERLORD character.
 * Draws a sculpted crimson & gold helmet, faceplate, expressive glowing visor/eyes,
 * armored shoulders/torso, hover thruster glow, holographic diagnostic ring,
 * and pulsing chest Arc Reactor core that reacts to live OverlordExpression states.
 */
@Composable
fun AiOverlordCharacterButton(
    expression: OverlordExpression,
    alertCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hoverTransition = rememberInfiniteTransition(label = "overlord_hover")
    val hoverY by hoverTransition.animateFloat(
        initialValue = -3f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (expression) {
                    OverlordExpression.EXECUTING -> 950
                    OverlordExpression.ALERT -> 700
                    else -> 1850
                },
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "hover_y"
    )

    Box(
        modifier = modifier
            .offset(y = hoverY.dp)
            .size(width = 74.dp, height = 82.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        AiOverlordCharacterArt(
            expression = expression,
            sizeDp = 72.dp,
            showAura = true
        )
        if (alertCount > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 2.dp, end = 4.dp)
                    .size(20.dp)
                    .shadow(4.dp, CircleShape)
                    .clip(CircleShape)
                    .background(StatusError),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (alertCount > 9) "9+" else "$alertCount",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = Color.White
                )
            }
        }
    }
}

@Composable
fun AiOverlordCharacterArt(
    expression: OverlordExpression,
    sizeDp: Dp = 56.dp,
    showAura: Boolean = false
) {
    val transition = rememberInfiniteTransition(label = "overlord_fx")

    val spin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (expression) {
                    OverlordExpression.THINKING -> 1200
                    OverlordExpression.EXECUTING -> 1800
                    OverlordExpression.LISTENING -> 2400
                    else -> 6000
                },
                easing = LinearEasing
            )
        ),
        label = "halo_spin"
    )

    val corePulse by transition.animateFloat(
        initialValue = 0.78f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (expression) {
                    OverlordExpression.SPEAKING -> 340
                    OverlordExpression.ALERT -> 420
                    OverlordExpression.LISTENING -> 620
                    OverlordExpression.EXECUTING -> 520
                    else -> 1400
                },
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "core_pulse"
    )

    val energyColor by animateColorAsState(
        targetValue = when (expression) {
            OverlordExpression.IDLE -> Color(0xFF38BDF8)        // Cool cyan arc glow
            OverlordExpression.LISTENING -> Color(0xFF06B6D4)   // Scanning cyan
            OverlordExpression.THINKING -> Color(0xFFF59E0B)    // Diagnostic gold
            OverlordExpression.SPEAKING -> Color(0xFF22D3EE)    // Expressive electric cyan
            OverlordExpression.EXECUTING -> Color(0xFF10B981)   // Power surge emerald-cyan
            OverlordExpression.ALERT -> Color(0xFFEF4444)       // Alert crimson
            OverlordExpression.INTERRUPTED -> Color(0xFFFBBF24) // Barge-in flash amber
        },
        animationSpec = tween(220),
        label = "overlord_energy"
    )

    val armorCrimson = Color(0xFFB91C1C)
    val armorCrimsonDark = Color(0xFF7F1D1D)
    val armorGold = Color(0xFFF59E0B)
    val armorGoldLight = Color(0xFFFDE68A)
    val darkSlate = Color(0xFF0F172A)

    Canvas(modifier = Modifier.size(sizeDp)) {
        val w = size.width
        val h = size.height
        val cx = w / 2f

        // 1. Ambient holographic energy aura & rotating HUD arc
        if (showAura) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(energyColor.copy(alpha = 0.28f * corePulse), Color.Transparent),
                    center = Offset(cx, h * 0.5f),
                    radius = w * 0.52f
                ),
                radius = w * 0.52f,
                center = Offset(cx, h * 0.5f)
            )
            val arcInset = w * 0.04f
            drawArc(
                color = energyColor.copy(alpha = if (expression == OverlordExpression.IDLE) 0.45f else 0.85f),
                startAngle = spin,
                sweepAngle = if (expression == OverlordExpression.THINKING) 110f else 68f,
                useCenter = false,
                topLeft = Offset(arcInset, arcInset),
                size = Size(w - arcInset * 2, h - arcInset * 2),
                style = Stroke(width = w * 0.03f, cap = StrokeCap.Round)
            )
            drawArc(
                color = armorGold.copy(alpha = 0.55f),
                startAngle = spin + 180f,
                sweepAngle = 56f,
                useCenter = false,
                topLeft = Offset(arcInset, arcInset),
                size = Size(w - arcInset * 2, h - arcInset * 2),
                style = Stroke(width = w * 0.025f, cap = StrokeCap.Round)
            )
        }

        // 2. Hover thruster glow under chest armor
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(energyColor.copy(alpha = 0.72f * corePulse), Color.Transparent),
                center = Offset(cx, h * 0.90f),
                radius = w * 0.28f
            ),
            topLeft = Offset(cx - w * 0.24f, h * 0.82f),
            size = Size(w * 0.48f, h * 0.14f)
        )

        // 3. Armored Shoulders (pauldrons)
        val leftShoulder = Path().apply {
            moveTo(cx - w * 0.15f, h * 0.53f)
            lineTo(cx - w * 0.38f, h * 0.58f)
            lineTo(cx - w * 0.42f, h * 0.74f)
            lineTo(cx - w * 0.24f, h * 0.77f)
            close()
        }
        val rightShoulder = Path().apply {
            moveTo(cx + w * 0.15f, h * 0.53f)
            lineTo(cx + w * 0.38f, h * 0.58f)
            lineTo(cx + w * 0.42f, h * 0.74f)
            lineTo(cx + w * 0.24f, h * 0.77f)
            close()
        }
        drawPath(leftShoulder, Brush.linearGradient(listOf(armorCrimson, armorCrimsonDark)))
        drawPath(rightShoulder, Brush.linearGradient(listOf(armorCrimson, armorCrimsonDark)))
        drawPath(leftShoulder, armorGoldLight.copy(alpha = 0.5f), style = Stroke(width = w * 0.015f))
        drawPath(rightShoulder, armorGoldLight.copy(alpha = 0.5f), style = Stroke(width = w * 0.015f))

        // 4. Sculpted Upper Torso Armor
        val torso = Path().apply {
            moveTo(cx - w * 0.28f, h * 0.54f)
            lineTo(cx + w * 0.28f, h * 0.54f)
            lineTo(cx + w * 0.23f, h * 0.82f)
            lineTo(cx, h * 0.89f)
            lineTo(cx - w * 0.23f, h * 0.82f)
            close()
        }
        drawPath(
            torso,
            Brush.verticalGradient(
                colors = listOf(armorCrimson, armorCrimsonDark),
                startY = h * 0.54f,
                endY = h * 0.89f
            )
        )
        drawPath(torso, darkSlate.copy(alpha = 0.55f), style = Stroke(width = w * 0.018f))

        // Gold collarbone chest accent plates
        val collarLeft = Path().apply {
            moveTo(cx - w * 0.24f, h * 0.56f)
            lineTo(cx - w * 0.06f, h * 0.62f)
            lineTo(cx - w * 0.08f, h * 0.66f)
            lineTo(cx - w * 0.25f, h * 0.61f)
            close()
        }
        val collarRight = Path().apply {
            moveTo(cx + w * 0.24f, h * 0.56f)
            lineTo(cx + w * 0.06f, h * 0.62f)
            lineTo(cx + w * 0.08f, h * 0.66f)
            lineTo(cx + w * 0.25f, h * 0.61f)
            close()
        }
        drawPath(collarLeft, Brush.linearGradient(listOf(armorGoldLight, armorGold)))
        drawPath(collarRight, Brush.linearGradient(listOf(armorGoldLight, armorGold)))

        // 5. Glowing Arc Reactor Chest Core (pulsing triangle-in-ring)
        val coreCenter = Offset(cx, h * 0.70f)
        drawCircle(
            color = energyColor.copy(alpha = 0.35f * corePulse),
            radius = w * 0.14f * corePulse,
            center = coreCenter
        )
        drawCircle(
            color = darkSlate,
            radius = w * 0.095f,
            center = coreCenter
        )
        drawCircle(
            color = armorGoldLight,
            radius = w * 0.095f,
            center = coreCenter,
            style = Stroke(width = w * 0.018f)
        )
        val triCore = Path().apply {
            moveTo(cx - w * 0.058f, h * 0.668f)
            lineTo(cx + w * 0.058f, h * 0.668f)
            lineTo(cx, h * 0.752f)
            close()
        }
        drawPath(triCore, energyColor)
        drawCircle(
            color = Color.White.copy(alpha = 0.92f * corePulse),
            radius = w * 0.028f * corePulse,
            center = Offset(cx, h * 0.698f)
        )

        // 6. Neck collar connector
        drawRoundRect(
            color = darkSlate,
            topLeft = Offset(cx - w * 0.10f, h * 0.46f),
            size = Size(w * 0.20f, h * 0.10f),
            cornerRadius = CornerRadius(w * 0.03f, w * 0.03f)
        )

        // 7. Armored Helmet (outer crimson shell)
        val helmet = Path().apply {
            moveTo(cx, h * 0.10f)
            lineTo(cx + w * 0.18f, h * 0.16f)
            lineTo(cx + w * 0.22f, h * 0.34f)
            lineTo(cx + w * 0.17f, h * 0.49f)
            lineTo(cx, h * 0.54f)
            lineTo(cx - w * 0.17f, h * 0.49f)
            lineTo(cx - w * 0.22f, h * 0.34f)
            lineTo(cx - w * 0.18f, h * 0.16f)
            close()
        }
        drawPath(
            helmet,
            Brush.verticalGradient(
                colors = listOf(Color(0xFFDC2626), armorCrimson, armorCrimsonDark),
                startY = h * 0.10f,
                endY = h * 0.54f
            )
        )
        drawPath(helmet, darkSlate.copy(alpha = 0.5f), style = Stroke(width = w * 0.018f))

        // Side ear pods
        drawRoundRect(
            color = armorGold,
            topLeft = Offset(cx - w * 0.24f, h * 0.28f),
            size = Size(w * 0.04f, h * 0.12f),
            cornerRadius = CornerRadius(w * 0.02f, w * 0.02f)
        )
        drawRoundRect(
            color = armorGold,
            topLeft = Offset(cx + w * 0.20f, h * 0.28f),
            size = Size(w * 0.04f, h * 0.12f),
            cornerRadius = CornerRadius(w * 0.02f, w * 0.02f)
        )

        // 8. Sculpted Gold Faceplate
        val faceplate = Path().apply {
            moveTo(cx - w * 0.13f, h * 0.17f)
            lineTo(cx - w * 0.05f, h * 0.14f)
            lineTo(cx + w * 0.05f, h * 0.14f)
            lineTo(cx + w * 0.13f, h * 0.17f)
            lineTo(cx + w * 0.16f, h * 0.30f)
            lineTo(cx + w * 0.12f, h * 0.45f)
            lineTo(cx + w * 0.06f, h * 0.50f)
            lineTo(cx - w * 0.06f, h * 0.50f)
            lineTo(cx - w * 0.12f, h * 0.45f)
            lineTo(cx - w * 0.16f, h * 0.30f)
            close()
        }
        drawPath(
            faceplate,
            Brush.linearGradient(
                colors = listOf(armorGoldLight, armorGold, Color(0xFFD97706)),
                start = Offset(cx - w * 0.14f, h * 0.14f),
                end = Offset(cx + w * 0.14f, h * 0.50f)
            )
        )
        drawPath(faceplate, Color(0xFF92400E).copy(alpha = 0.5f), style = Stroke(width = w * 0.012f))

        // 9. Interactive Expressive Glowing Eyes / Visor
        val eyeHeight = when (expression) {
            OverlordExpression.ALERT -> h * 0.042f
            OverlordExpression.THINKING -> h * 0.024f
            OverlordExpression.SPEAKING -> h * (0.026f + 0.018f * corePulse)
            OverlordExpression.INTERRUPTED -> h * 0.046f
            OverlordExpression.LISTENING -> h * 0.036f
            else -> h * 0.030f
        }
        val eyeSlant = when (expression) {
            OverlordExpression.ALERT -> h * 0.018f
            OverlordExpression.EXECUTING -> h * 0.012f
            else -> h * 0.008f
        }

        val leftEye = Path().apply {
            moveTo(cx - w * 0.125f, h * 0.285f - eyeSlant * 0.4f)
            lineTo(cx - w * 0.028f, h * 0.295f + eyeSlant * 0.5f)
            lineTo(cx - w * 0.038f, h * 0.295f + eyeHeight)
            lineTo(cx - w * 0.118f, h * 0.285f + eyeHeight * 0.85f)
            close()
        }
        val rightEye = Path().apply {
            moveTo(cx + w * 0.125f, h * 0.285f - eyeSlant * 0.4f)
            lineTo(cx + w * 0.028f, h * 0.295f + eyeSlant * 0.5f)
            lineTo(cx + w * 0.038f, h * 0.295f + eyeHeight)
            lineTo(cx + w * 0.118f, h * 0.285f + eyeHeight * 0.85f)
            close()
        }
        drawPath(leftEye, energyColor)
        drawPath(rightEye, energyColor)
        // Bright inner eye highlight
        drawPath(leftEye, Color.White.copy(alpha = 0.72f * corePulse), style = Stroke(width = w * 0.010f))
        drawPath(rightEye, Color.White.copy(alpha = 0.72f * corePulse), style = Stroke(width = w * 0.010f))

        // 10. Chin mouth slit expression bar (subtle glowing voice line while speaking)
        val mouthAlpha = if (expression == OverlordExpression.SPEAKING) 0.85f * corePulse else 0.45f
        val mouthColor = if (expression == OverlordExpression.SPEAKING) energyColor else Color(0xFF78350F)
        drawLine(
            color = mouthColor.copy(alpha = mouthAlpha),
            start = Offset(cx - w * 0.055f, h * 0.44f),
            end = Offset(cx + w * 0.055f, h * 0.44f),
            strokeWidth = if (expression == OverlordExpression.SPEAKING) w * 0.022f else w * 0.015f,
            cap = StrokeCap.Round
        )

        // Subtle visor brow crease line
        drawLine(
            color = armorCrimsonDark.copy(alpha = 0.65f),
            start = Offset(cx - w * 0.07f, h * 0.20f),
            end = Offset(cx + w * 0.07f, h * 0.20f),
            strokeWidth = w * 0.012f,
            cap = StrokeCap.Round
        )
    }
}
