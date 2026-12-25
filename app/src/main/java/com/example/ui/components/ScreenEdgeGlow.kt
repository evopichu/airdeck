package com.example.ui.components

import android.graphics.Color as AndroidColor
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

// Seamless cyclic Apple Intelligence / Siri iridescent light spectrum (start == end)
private val SIRI_PRIMARY_SPECTRUM_DARK = intArrayOf(
    AndroidColor.rgb(255, 94, 156),  // luminous rose
    AndroidColor.rgb(255, 142, 98),  // warm coral
    AndroidColor.rgb(255, 208, 114), // soft champagne
    AndroidColor.rgb(74, 224, 245),  // electric cyan
    AndroidColor.rgb(88, 142, 255),  // Siri azure
    AndroidColor.rgb(168, 117, 255), // royal iris
    AndroidColor.rgb(232, 96, 200),  // orchid pink
    AndroidColor.rgb(255, 94, 156)   // wrap seamlessly
)

private val SIRI_SECONDARY_SPECTRUM_DARK = intArrayOf(
    AndroidColor.rgb(112, 214, 255), // ice sky
    AndroidColor.rgb(174, 122, 255), // soft violet
    AndroidColor.rgb(255, 116, 178), // blush magenta
    AndroidColor.rgb(255, 176, 112), // peach glow
    AndroidColor.rgb(112, 214, 255)  // wrap seamlessly
)

private val SIRI_PRIMARY_SPECTRUM_LIGHT = intArrayOf(
    AndroidColor.rgb(238, 72, 138),
    AndroidColor.rgb(245, 124, 72),
    AndroidColor.rgb(234, 176, 62),
    AndroidColor.rgb(24, 182, 220),
    AndroidColor.rgb(58, 112, 245),
    AndroidColor.rgb(142, 86, 240),
    AndroidColor.rgb(214, 72, 178),
    AndroidColor.rgb(238, 72, 138)
)

private val SIRI_SECONDARY_SPECTRUM_LIGHT = intArrayOf(
    AndroidColor.rgb(72, 178, 245),
    AndroidColor.rgb(146, 94, 240),
    AndroidColor.rgb(235, 88, 154),
    AndroidColor.rgb(242, 146, 86),
    AndroidColor.rgb(72, 178, 245)
)

private val SIRI_SPECULAR_RIM = intArrayOf(
    AndroidColor.rgb(255, 208, 228),
    AndroidColor.rgb(255, 226, 198),
    AndroidColor.rgb(206, 248, 255),
    AndroidColor.rgb(206, 222, 255),
    AndroidColor.rgb(232, 210, 255),
    AndroidColor.rgb(255, 208, 228)
)

private val PRIMARY_STOPS = floatArrayOf(0f, 0.14f, 0.28f, 0.44f, 0.60f, 0.74f, 0.88f, 1f)
private val SECONDARY_STOPS = floatArrayOf(0f, 0.25f, 0.50f, 0.75f, 1f)
private val SPECULAR_STOPS = floatArrayOf(0f, 0.2f, 0.42f, 0.64f, 0.84f, 1f)

/**
 * Apple Intelligence / Siri-inspired iridescent edge glow rendered with
 * counter-rotating sweep gradients, exponentially feathered Gaussian-like
 * perimeter layers, orbiting corner light blooms, and a specular rim.
 * Non-interactive overlay — never intercepts touches.
 */
@Composable
fun ScreenEdgeGlow(
    active: Boolean,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier
) {
    val visibility by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (active) 340 else 580,
            easing = FastOutSlowInEasing
        ),
        label = "siriGlowVisibility"
    )
    if (visibility <= 0.005f) return

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    val infinite = rememberInfiniteTransition(label = "siriGlowInfinite")

    val primaryAngle by if (!reduceMotion) {
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 5400, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "primaryAngle"
        )
    } else {
        remember { androidx.compose.runtime.mutableFloatStateOf(35f) }
    }

    val secondaryAngle by if (!reduceMotion) {
        infinite.animateFloat(
            initialValue = 360f,
            targetValue = 0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 8200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "secondaryAngle"
        )
    } else {
        remember { androidx.compose.runtime.mutableFloatStateOf(160f) }
    }

    val breathePhase by if (!reduceMotion) {
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "breathePhase"
        )
    } else {
        remember { androidx.compose.runtime.mutableFloatStateOf(0.8f) }
    }

    // Feathered inward layers: (strokeWidthDp, alphaMultiplier, cornerInsetDp)
    val featherLayers = remember {
        arrayOf(
            floatArrayOf(68f, 0.020f, 10f),
            floatArrayOf(54f, 0.026f, 8.5f),
            floatArrayOf(42f, 0.034f, 7f),
            floatArrayOf(32f, 0.044f, 5.5f),
            floatArrayOf(24f, 0.056f, 4.5f),
            floatArrayOf(17f, 0.072f, 3.5f),
            floatArrayOf(12f, 0.095f, 2.5f),
            floatArrayOf(8.0f, 0.135f, 1.8f),
            floatArrayOf(5.0f, 0.195f, 1.2f),
            floatArrayOf(2.8f, 0.300f, 0.7f),
            floatArrayOf(1.5f, 0.440f, 0.3f)
        )
    }

    Spacer(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val w = size.width
                val h = size.height
                val cx = w * 0.5f
                val cy = h * 0.5f
                val density = this.density

                val primaryColors = if (isDark) SIRI_PRIMARY_SPECTRUM_DARK else SIRI_PRIMARY_SPECTRUM_LIGHT
                val secondaryColors = if (isDark) SIRI_SECONDARY_SPECTRUM_DARK else SIRI_SECONDARY_SPECTRUM_LIGHT

                val primaryShader = SweepGradient(cx, cy, primaryColors, PRIMARY_STOPS)
                val secondaryShader = SweepGradient(cx, cy, secondaryColors, SECONDARY_STOPS)
                val specularShader = SweepGradient(cx, cy, SIRI_SPECULAR_RIM, SPECULAR_STOPS)

                val primaryMatrix = Matrix()
                val secondaryMatrix = Matrix()
                val specularMatrix = Matrix()

                val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                }
                val bloomPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                }
                val rect = RectF()
                val outerCornerPx = 42f * density

                val bloomRadius = max(w, h) * 0.36f
                val bloomShaders = arrayOf(
                    RadialGradient(
                        0f, 0f, bloomRadius,
                        intArrayOf(
                            AndroidColor.argb(if (isDark) 115 else 68, 255, 96, 166),
                            AndroidColor.TRANSPARENT
                        ),
                        floatArrayOf(0f, 1f),
                        Shader.TileMode.CLAMP
                    ),
                    RadialGradient(
                        0f, 0f, bloomRadius * 0.92f,
                        intArrayOf(
                            AndroidColor.argb(if (isDark) 110 else 64, 72, 198, 255),
                            AndroidColor.TRANSPARENT
                        ),
                        floatArrayOf(0f, 1f),
                        Shader.TileMode.CLAMP
                    ),
                    RadialGradient(
                        0f, 0f, bloomRadius * 0.88f,
                        intArrayOf(
                            AndroidColor.argb(if (isDark) 96 else 56, 168, 114, 255),
                            AndroidColor.TRANSPARENT
                        ),
                        floatArrayOf(0f, 1f),
                        Shader.TileMode.CLAMP
                    ),
                    RadialGradient(
                        0f, 0f, bloomRadius * 0.78f,
                        intArrayOf(
                            AndroidColor.argb(if (isDark) 78 else 48, 255, 196, 108),
                            AndroidColor.TRANSPARENT
                        ),
                        floatArrayOf(0f, 1f),
                        Shader.TileMode.CLAMP
                    )
                )
                val bloomMatrix = Matrix()

                onDrawBehind {
                    val pulse = 1f + 0.085f * sin(breathePhase) + 0.04f * cos(breathePhase * 2f)
                    val modeScale = if (isDark) 1.0f else 0.72f
                    val masterAlpha = (visibility * modeScale).coerceIn(0f, 1f)
                    val breathScale = 0.92f + 0.08f * visibility

                    val canvas = drawContext.canvas.nativeCanvas

                    // Rotate shaders cleanly around display center
                    primaryMatrix.setRotate(primaryAngle, cx, cy)
                    primaryShader.setLocalMatrix(primaryMatrix)

                    secondaryMatrix.setRotate(secondaryAngle, cx, cy)
                    secondaryShader.setLocalMatrix(secondaryMatrix)

                    specularMatrix.setRotate((primaryAngle + 28f) % 360f, cx, cy)
                    specularShader.setLocalMatrix(specularMatrix)

                    // 1. Subtle orbiting chromatic light pools hugging the screen perimeter
                    val rad = (primaryAngle * PI / 180.0).toFloat()
                    val poolPoints = arrayOf(
                        floatArrayOf(w * (0.5f + 0.44f * cos(rad)), h * (0.04f + 0.04f * sin(rad * 2f))),
                        floatArrayOf(w * (0.5f - 0.44f * cos(rad + 1.1f)), h * (0.96f - 0.04f * cos(rad * 2f))),
                        floatArrayOf(w * (0.03f + 0.03f * sin(rad)), h * (0.48f + 0.36f * sin(rad + 0.8f))),
                        floatArrayOf(w * (0.97f - 0.03f * cos(rad)), h * (0.52f - 0.34f * cos(rad + 1.5f)))
                    )
                    bloomPaint.alpha = (255f * masterAlpha * (0.52f + 0.22f * pulse)).toInt().coerceIn(0, 255)
                    for (i in bloomShaders.indices) {
                        val px = poolPoints[i][0]
                        val py = poolPoints[i][1]
                        bloomMatrix.setTranslate(px, py)
                        bloomShaders[i].setLocalMatrix(bloomMatrix)
                        bloomPaint.shader = bloomShaders[i]
                        canvas.drawCircle(px, py, bloomRadius, bloomPaint)
                    }

                    // 2. Primary deep iridescent feathered glow (11 exponential layers)
                    strokePaint.shader = primaryShader
                    for (layer in featherLayers) {
                        val widthPx = layer[0] * density * breathScale * pulse
                        val alpha = (255f * layer[1] * masterAlpha).toInt().coerceIn(0, 255)
                        val inset = layer[2] * density * 0.2f
                        val radius = (outerCornerPx - inset).coerceAtLeast(18f * density)

                        strokePaint.strokeWidth = widthPx
                        strokePaint.alpha = alpha
                        rect.set(0f, 0f, w, h)
                        canvas.drawRoundRect(rect, radius, radius, strokePaint)
                    }

                    // 3. Counter-rotating secondary harmonic aura for fluid Siri color refraction
                    strokePaint.shader = secondaryShader
                    val secondaryBands = arrayOf(
                        floatArrayOf(38f, 0.042f),
                        floatArrayOf(20f, 0.068f),
                        floatArrayOf(9.5f, 0.125f),
                        floatArrayOf(4.2f, 0.210f)
                    )
                    for (band in secondaryBands) {
                        strokePaint.strokeWidth = band[0] * density * breathScale
                        strokePaint.alpha = (255f * band[1] * masterAlpha * (0.85f + 0.15f * pulse)).toInt().coerceIn(0, 255)
                        rect.set(0f, 0f, w, h)
                        canvas.drawRoundRect(rect, outerCornerPx, outerCornerPx, strokePaint)
                    }

                    // 4. Razor-thin crystalline specular highlight tucked cleanly inside bezel
                    strokePaint.shader = specularShader
                    val rimWidth = 1.6f * density
                    val rimInset = rimWidth * 0.45f
                    strokePaint.strokeWidth = rimWidth
                    strokePaint.alpha = (255f * (if (isDark) 0.86f else 0.72f) * masterAlpha).toInt().coerceIn(0, 255)
                    rect.set(rimInset, rimInset, w - rimInset, h - rimInset)
                    canvas.drawRoundRect(
                        rect,
                        (outerCornerPx - rimInset).coerceAtLeast(16f * density),
                        (outerCornerPx - rimInset).coerceAtLeast(16f * density),
                        strokePaint
                    )
                }
            }
    )
}
