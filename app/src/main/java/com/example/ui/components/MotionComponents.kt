package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

object AirdeckMotion {
    fun <T> snappySpring() = spring<T>(
        dampingRatio = 0.78f,
        stiffness = Spring.StiffnessMedium
    )

    fun <T> gentleSpring() = spring<T>(
        dampingRatio = 0.86f,
        stiffness = Spring.StiffnessLow
    )
}

/**
 * Tactile spring scale press feedback for interactive controls.
 */
fun Modifier.pressScale(pressed: Boolean, scaleDown: Float = 0.96f): Modifier = composed {
    val scale by animateFloatAsState(
        targetValue = if (pressed) scaleDown else 1f,
        animationSpec = AirdeckMotion.snappySpring(),
        label = "pressScale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Ultra-subtle atmospheric radial light wash behind the canvas so dark surfaces feel machined.
 */
fun Modifier.airdeckAtmosphere(
    accent: Color,
    intensity: Float = 0.09f
): Modifier = this.drawBehind {
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(
                accent.copy(alpha = intensity),
                Color.Transparent
            ),
            center = Offset(size.width * 0.5f, size.height * 0.24f),
            radius = size.width * 0.95f
        )
    )
}

/**
 * Choreographed upward fade-slide entrance for staggered lists and hero elements.
 */
@Composable
fun StaggeredEntrance(
    index: Int,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    if (reduceMotion) {
        Box(modifier = modifier) { content() }
        return
    }
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay((index * 45L).coerceAtMost(240L))
        visible = true
    }
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "staggerAlpha"
    )
    val offsetY by animateFloatAsState(
        targetValue = if (visible) 0f else 18f,
        animationSpec = AirdeckMotion.gentleSpring(),
        label = "staggerY"
    )
    Box(
        modifier = modifier.graphicsLayer {
            this.alpha = alpha
            translationY = offsetY
        }
    ) {
        content()
    }
}

/**
 * Signature interactive Airdeck acoustic/agent orb with concentric hairline orbital rings,
 * state-responsive sweep arc, radial inner glow, and tactile spring press physics.
 */
@Composable
fun AirdeckOrb(
    listening: Boolean,
    armed: Boolean,
    running: Boolean,
    reduceMotion: Boolean,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val outline = MaterialTheme.colorScheme.outlineVariant
    val surface = MaterialTheme.colorScheme.surface
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    val onBg = MaterialTheme.colorScheme.onBackground

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val infinite = rememberInfiniteTransition(label = "orbMotion")
    val pulse by if (!reduceMotion) {
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(if (listening) 1400 else 3400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "orbPulse"
        )
    } else {
        remember { mutableStateOf(0.5f) }
    }

    val sweepAngle by if (!reduceMotion && (listening || running || armed)) {
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(if (listening || running) 2200 else 9000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "orbSweep"
        )
    } else {
        remember { mutableStateOf(0f) }
    }

    val activeFill by animateFloatAsState(
        targetValue = if (listening) 1f else 0f,
        animationSpec = AirdeckMotion.snappySpring(),
        label = "orbFill"
    )

    Box(
        modifier = modifier
            .size(132.dp)
            .pressScale(isPressed, scaleDown = 0.92f),
        contentAlignment = Alignment.Center
    ) {
        // Concentric orbital rings & luminous sweep arc
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = size.minDimension * 0.34f
            val outerRing = size.minDimension * (0.43f + (if (listening) 0.055f else 0.02f) * pulse)

            // Soft radial ambient glow behind the orb
            if (listening || armed || running) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            primary.copy(alpha = if (listening) 0.28f else 0.14f + 0.06f * pulse),
                            Color.Transparent
                        ),
                        center = center,
                        radius = size.minDimension * 0.56f
                    ),
                    radius = size.minDimension * 0.56f,
                    center = center
                )
            }

            // Outer breathing hairline ring
            drawCircle(
                color = if (listening || armed || running) primary.copy(alpha = 0.22f + 0.14f * pulse)
                else outline.copy(alpha = 0.55f),
                radius = outerRing,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )

            // Rotating precision telemetry arc
            if (listening || armed || running) {
                val arcSize = Size(outerRing * 2f, outerRing * 2f)
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            Color.Transparent,
                            primary.copy(alpha = 0.9f),
                            secondary.copy(alpha = 0.65f),
                            Color.Transparent
                        ),
                        center = center
                    ),
                    startAngle = sweepAngle,
                    sweepAngle = if (listening || running) 130f else 85f,
                    useCenter = false,
                    topLeft = Offset(center.x - outerRing, center.y - outerRing),
                    size = arcSize,
                    style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // Subtle inner recessed disc ring
            drawCircle(
                color = outline.copy(alpha = 0.3f),
                radius = baseRadius + 4.dp.toPx(),
                center = center,
                style = Stroke(width = 0.75.dp.toPx())
            )
        }

        // Tactile inner core button
        Surface(
            onClick = onClick,
            interactionSource = interactionSource,
            shape = CircleShape,
            color = Color(
                red = surface.red + (primary.red - surface.red) * activeFill,
                green = surface.green + (primary.green - surface.green) * activeFill,
                blue = surface.blue + (primary.blue - surface.blue) * activeFill,
                alpha = 1f
            ),
            border = BorderStroke(
                width = 1.dp,
                color = if (listening) primary
                else if (armed || running) primary.copy(alpha = 0.45f)
                else outline.copy(alpha = 0.85f)
            ),
            shadowElevation = if (listening) 10.dp else 0.dp,
            modifier = Modifier
                .size(76.dp)
                .testTag("hero_voice_trigger")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = "Speak command",
                    tint = if (listening) onPrimary else onBg,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }
}

/**
 * Refined animated progress bar shimmer used during active AI agent steps.
 */
@Composable
fun AgentShimmerBar(
    reduceMotion: Boolean,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)

    val phase = if (!reduceMotion) {
        val transition = rememberInfiniteTransition(label = "shimmer")
        val anim by transition.animateFloat(
            initialValue = -0.35f,
            targetValue = 1.35f,
            animationSpec = infiniteRepeatable(
                animation = tween(1450, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "phase"
        )
        anim
    } else {
        0.5f
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(2.dp)
            .clip(CircleShape)
            .background(track)
    ) {
        val highlightWidth = size.width * 0.42f
        val left = (phase * size.width) - highlightWidth / 2f
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(Color.Transparent, primary.copy(alpha = 0.9f), Color.Transparent),
                startX = left,
                endX = left + highlightWidth
            ),
            size = size
        )
    }
}

data class DockDestinationItem(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
)

/**
 * Floating minimal pill navigation dock with fluid spring-sliding active indicator.
 * Respects system navigation bar insets safely.
 */
@Composable
fun AirdeckFloatingDock(
    items: List<DockDestinationItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 44.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp),
            shape = RoundedCornerShape(29.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
            border = BorderStroke(
                width = 0.75.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.9f)
            ),
            tonalElevation = 2.dp
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(5.dp)
            ) {
                val segmentWidth = maxWidth / items.size
                val indicatorOffset by animateDpAsState(
                    targetValue = segmentWidth * selectedIndex,
                    animationSpec = AirdeckMotion.snappySpring(),
                    label = "dockPillOffset"
                )

                // Sliding active pill indicator
                Box(
                    modifier = Modifier
                        .offset(x = indicatorOffset)
                        .width(segmentWidth)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f))
                )

                Row(modifier = Modifier.fillMaxSize()) {
                    items.forEachIndexed { idx, item ->
                        val selected = idx == selectedIndex
                        val interactionSource = remember { MutableInteractionSource() }
                        val pressed by interactionSource.collectIsPressedAsState()

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(24.dp))
                                .pressScale(pressed, 0.95f)
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null
                                ) { onSelect(idx) }
                                .testTag(item.tag),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                contentDescription = item.label,
                                tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(modifier = Modifier.width(7.dp))
                            Text(
                                text = item.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
