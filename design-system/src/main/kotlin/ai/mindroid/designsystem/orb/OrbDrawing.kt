package ai.mindroid.designsystem.orb

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/** Half-extent of the orb canvas in orb radii: room for rings, particles, waves and glow. */
internal const val ORB_EXTENT = 1.95f

private const val RING_SEGMENTS = 96

/** Half vector between the key light (upper left) and the viewer, in orb space (y up). */
private const val HALF_X = -0.3113f
private const val HALF_Y = 0.3509f
private const val HALF_Z = 0.8831f

/** Reusable per-frame buffers, so drawing the orb allocates nothing. */
internal class OrbScratch {
    val wavePath = Path()
    val ringPath = Path()
    val clipPath = Path()
    val ringX = FloatArray(RING_SEGMENTS + 1)
    val ringY = FloatArray(RING_SEGMENTS + 1)
    val ringZ = FloatArray(RING_SEGMENTS + 1)
    val ringScreenX = FloatArray(RING_SEGMENTS + 1)
    val ringScreenY = FloatArray(RING_SEGMENTS + 1)
    val ringPerspective = FloatArray(RING_SEGMENTS + 1)
}

// ---------------------------------------------------------------------------------------------
// Halo: a restrained cyan glow just outside the shell.
// ---------------------------------------------------------------------------------------------

internal fun DrawScope.drawOrbGlow(a: OrbAnimator, center: Offset, radius: Float, isDark: Boolean) {
    val strength = a.glow.value * if (isDark) 1f else 0.6f
    val glowRadius = radius * 1.8f
    drawCircle(
        brush = Brush.radialGradient(
            0f to a.energyColor.copy(alpha = 0.3f * strength),
            0.55f to a.energyColor.copy(alpha = 0.15f * strength),
            0.75f to a.energyColor.copy(alpha = 0.04f * strength),
            1f to Color.Transparent,
            center = center,
            radius = glowRadius,
        ),
        radius = glowRadius,
        center = center,
    )
}

// ---------------------------------------------------------------------------------------------
// Particles: fine platinum dust with a few cyan sparks.
// ---------------------------------------------------------------------------------------------

internal fun DrawScope.drawParticles(a: OrbAnimator, front: Boolean) {
    val p = a.particles
    val dp = density
    for (i in 0 until p.count) {
        val z = p.depth[i]
        if ((z >= 0f) != front) continue
        val depthFactor = ((z + 1.9f) / 3.8f).coerceIn(0f, 1f)
        val twinkle = 0.6f + 0.4f * sin(a.ambientTime * 2.1f + p.twinkle[i])
        drawCircle(
            color = if (p.accent[i]) a.energyColor else OrbPlatinum,
            radius = p.size[i] * 0.8f * dp * p.perspective[i],
            center = Offset(p.screenX[i], p.screenY[i]),
            alpha = (0.1f + 0.45f * depthFactor) * twinkle,
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Titanium rings: true 3D hoops (tilt, roll, slow precession) under perspective. The far half
// is drawn behind the sphere and the near half in front. Each hoop is a continuous metal line
// with a moving specular sheen; cyan energy comets travel along them only when the core is
// active.
// ---------------------------------------------------------------------------------------------

private class RingSpec(
    val radius: Float,
    val tilt: Float,
    val roll: Float,
    val precession: Float,
    val width: Float,
    /** Comet laps per ring-phase revolution. Integer, so phase wrapping stays seamless. */
    val cometLaps: Int,
    val cometOffset: Float,
)

private val Rings = arrayOf(
    RingSpec(1.30f, 1.22f, 0.42f, 0.35f, 2.0f, cometLaps = 1, cometOffset = 0f),
    RingSpec(1.46f, 1.32f, -0.55f, -0.22f, 1.3f, cometLaps = -1, cometOffset = 2.1f),
    RingSpec(1.20f, 1.05f, 1.9f, 0.5f, 1.0f, cometLaps = 2, cometOffset = 4.2f),
)

private val RingCos = FloatArray(RING_SEGMENTS + 1) { cos(it * TWO_PI / RING_SEGMENTS) }
private val RingSin = FloatArray(RING_SEGMENTS + 1) { sin(it * TWO_PI / RING_SEGMENTS) }

internal fun DrawScope.drawRings(
    a: OrbAnimator,
    center: Offset,
    radius: Float,
    front: Boolean,
    scratch: OrbScratch,
) {
    val visibility = a.rings.value
    if (visibility < 0.01f) return
    val dp = density
    val depthAlpha = if (front) 1f else 0.45f
    // At rest the rings are pure metal; energy flows along them as the core becomes active.
    val cometStrength = ((a.energy.value - 0.3f) / 0.6f).coerceIn(0f, 1f)

    for (ring in Rings) {
        val cosT = cos(ring.tilt)
        val sinT = sin(ring.tilt)
        val cosR = cos(ring.roll)
        val sinR = sin(ring.roll)
        val precession = a.spinAngle * ring.precession
        val cosP = cos(precession)
        val sinP = sin(precession)

        // Pass 1: project the hoop and draw the continuous metal line for this half.
        val path = scratch.ringPath
        path.rewind()
        var penDown = false
        for (k in 0..RING_SEGMENTS) {
            val x0 = ring.radius * RingCos[k]
            val y0 = ring.radius * RingSin[k]
            val y1 = y0 * cosT
            val z1 = y0 * sinT
            val x2 = x0 * cosR - y1 * sinR
            val y2 = x0 * sinR + y1 * cosR
            val x3 = x2 * cosP + z1 * sinP
            val z3 = -x2 * sinP + z1 * cosP
            val f = CAMERA_DISTANCE / (CAMERA_DISTANCE - z3)
            scratch.ringX[k] = x3
            scratch.ringY[k] = y2
            scratch.ringZ[k] = z3
            scratch.ringPerspective[k] = f
            scratch.ringScreenX[k] = center.x + x3 * radius * f
            scratch.ringScreenY[k] = center.y - y2 * radius * f
            if (k > 0) {
                if ((scratch.ringZ[k] + scratch.ringZ[k - 1] >= 0f) == front) {
                    if (!penDown) {
                        path.moveTo(scratch.ringScreenX[k - 1], scratch.ringScreenY[k - 1])
                        penDown = true
                    }
                    path.lineTo(scratch.ringScreenX[k], scratch.ringScreenY[k])
                } else {
                    penDown = false
                }
            }
        }
        drawPath(
            path = path,
            color = a.metal,
            alpha = visibility * 0.42f * depthAlpha,
            style = Stroke(width = ring.width * dp * 0.85f, cap = StrokeCap.Round),
        )

        // Pass 2: specular sheen and energy comets on top of the metal.
        val head = positiveAngle(a.ringPhase * ring.cometLaps + ring.cometOffset)
        val direction = if (ring.cometLaps >= 0) 1f else -1f
        for (k in 1..RING_SEGMENTS) {
            if ((scratch.ringZ[k] + scratch.ringZ[k - 1] >= 0f) != front) continue
            val start = Offset(scratch.ringScreenX[k - 1], scratch.ringScreenY[k - 1])
            val end = Offset(scratch.ringScreenX[k], scratch.ringScreenY[k])
            val perspective = (scratch.ringPerspective[k] + scratch.ringPerspective[k - 1]) * 0.5f

            // Brightest where the hoop's outward normal faces the light-view half vector.
            val inv = 0.5f / ring.radius
            val facing = (
                (scratch.ringX[k] + scratch.ringX[k - 1]) * inv * HALF_X +
                    (scratch.ringY[k] + scratch.ringY[k - 1]) * inv * HALF_Y +
                    (scratch.ringZ[k] + scratch.ringZ[k - 1]) * inv * HALF_Z
                ).coerceAtLeast(0f)
            val sheen = facing.pow(12)
            if (sheen > 0.03f) {
                drawLine(
                    color = OrbPlatinum,
                    start = start,
                    end = end,
                    strokeWidth = ring.width * dp * perspective,
                    cap = StrokeCap.Butt,
                    alpha = (visibility * sheen * depthAlpha * 0.9f).coerceAtMost(1f),
                )
            }

            if (cometStrength > 0.01f) {
                val theta = (k - 0.5f) * TWO_PI / RING_SEGMENTS
                val comet = exp(-positiveAngle((head - theta) * direction) * 2.4f)
                if (comet > 0.04f) {
                    drawLine(
                        color = a.energyColor,
                        start = start,
                        end = end,
                        strokeWidth = ring.width * dp * (0.7f + 0.6f * comet) * perspective,
                        cap = StrokeCap.Butt,
                        alpha = (visibility * cometStrength * comet * depthAlpha).coerceAtMost(1f),
                    )
                }
            }
        }
    }
}

private fun positiveAngle(angle: Float): Float {
    val wrapped = angle % TWO_PI
    return if (wrapped < 0f) wrapped + TWO_PI else wrapped
}

// ---------------------------------------------------------------------------------------------
// State overlays
// ---------------------------------------------------------------------------------------------

/** Listening: three thin, sound-reactive cyan contours around the sphere. */
internal fun DrawScope.drawListeningWaves(a: OrbAnimator, center: Offset, radius: Float, path: Path) {
    val visibility = a.listen.value
    if (visibility < 0.01f) return
    val steps = 72
    for (k in 0 until 3) {
        path.rewind()
        val base = radius * (1.1f + 0.12f * k + 0.08f * a.audio)
        val amplitude = radius * (0.01f + 0.04f * a.audio) * (1f - 0.22f * k)
        val frequency = 5 + 2 * k
        val phase = a.ambientTime * (2.2f + 0.6f * k) + k * 1.3f
        for (j in 0..steps) {
            val theta = j * TWO_PI / steps
            val envelope = 0.6f + 0.4f * sin(theta * 3f - phase * 0.7f)
            val r = base + amplitude * sin(theta * frequency + phase) * envelope
            val x = center.x + r * cos(theta)
            val y = center.y + r * sin(theta)
            if (j == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        drawPath(
            path = path,
            color = a.energyColor,
            alpha = visibility * (0.32f - 0.09f * k) * (0.3f + 0.7f * a.audio),
            style = Stroke(width = 1.1f * density),
        )
    }
}

/** Observing: titanium ripples expanding outward from the sphere. */
internal fun DrawScope.drawScanWaves(a: OrbAnimator, center: Offset, radius: Float) {
    val visibility = a.scan.value
    if (visibility < 0.01f) return
    for (k in 0 until 3) {
        val progress = (a.wavePhase + k / 3f) % 1f
        drawCircle(
            color = if (k == 0) a.energyColor else a.metal,
            radius = radius * (1.02f + 0.95f * progress),
            center = center,
            alpha = visibility * (1f - progress).pow(1.7f) * 0.4f,
            style = Stroke(width = 1.2f * density * (1f - 0.4f * progress)),
        )
    }
}

/** Executing: cyan progress on a titanium track; a travelling arc when progress is unknown. */
internal fun DrawScope.drawProgressRing(a: OrbAnimator, center: Offset, radius: Float) {
    val visibility = a.progressRing.value
    if (visibility < 0.01f) return
    val ringRadius = radius * 1.17f
    val stroke = 2.6f * density
    drawCircle(a.metal, ringRadius, center, alpha = 0.16f * visibility, style = Stroke(stroke))

    val start: Float
    val sweep: Float
    if (a.progressKnown) {
        start = -90f
        sweep = 360f * a.progress
    } else {
        start = a.indeterminateAngle - 90f
        sweep = 80f
    }
    if (sweep <= 0.5f) return
    drawArc(
        color = a.energyColor,
        startAngle = start,
        sweepAngle = sweep,
        useCenter = false,
        topLeft = Offset(center.x - ringRadius, center.y - ringRadius),
        size = Size(ringRadius * 2f, ringRadius * 2f),
        alpha = visibility,
        style = Stroke(stroke, cap = StrokeCap.Round),
    )
    val headAngle = Math.toRadians((start + sweep).toDouble())
    val head = Offset(
        center.x + ringRadius * cos(headAngle).toFloat(),
        center.y + ringRadius * sin(headAngle).toFloat(),
    )
    drawCircle(a.energyColor, stroke * 2.4f, head, alpha = 0.22f * visibility)
    drawCircle(a.hot, stroke * 0.85f, head, alpha = visibility)
}

/** Completed: one expanding cyan ring and a soft flash. */
internal fun DrawScope.drawCompletionPulse(a: OrbAnimator, center: Offset, radius: Float) {
    val pulse = a.pulse
    if (pulse <= 0f) return
    // Pulse decays 1 -> 0, so elapsed = 1 - pulse; ease-out cubic of that is 1 - pulse^3.
    val travel = 1f - pulse.pow(3f)
    drawCircle(a.energyColor, radius * (1f + 0.4f * travel), center, alpha = pulse * 0.1f)
    drawCircle(
        color = a.energyColor,
        radius = radius * (1f + 0.85f * travel),
        center = center,
        alpha = pulse.pow(1.4f) * 0.7f,
        style = Stroke(width = density * (0.5f + 2.2f * pulse)),
    )
}

// ---------------------------------------------------------------------------------------------
// Canvas fallback body (Android 11-12): layered gradients approximating the shader's
// smoky glass, inner shells, energy core and titanium reflections.
// ---------------------------------------------------------------------------------------------

internal fun DrawScope.drawOrbBodyFallback(a: OrbAnimator, center: Offset, radius: Float, clip: Path) {
    // Smoky glass volume, lit from the upper left.
    drawCircle(
        brush = Brush.radialGradient(
            0f to lerp(a.glass, a.metal, 0.22f),
            0.6f to a.glass,
            1f to lerp(a.glass, Color.Black, 0.35f),
            center = Offset(center.x - radius * 0.3f, center.y - radius * 0.35f),
            radius = radius * 1.5f,
        ),
        radius = radius,
        center = center,
    )

    // Energy core: wide halo, then a white-hot centre.
    val beat = 0.5f + 0.5f * sin(a.noiseTime * (2.2f + 3.5f * a.energy.value))
    val coreRadius = radius * (0.3f + 0.03f * a.core.value * beat + 0.09f * a.audio * a.listen.value)
    drawCircle(
        brush = Brush.radialGradient(
            0f to a.energyColor.copy(alpha = 0.35f + 0.3f * a.energy.value),
            1f to Color.Transparent,
            center = center,
            radius = coreRadius * 2.4f,
        ),
        radius = coreRadius * 2.4f,
        center = center,
    )
    drawCircle(
        brush = Brush.radialGradient(
            0f to a.hot,
            0.45f to a.energyColor.copy(alpha = 0.7f),
            1f to Color.Transparent,
            center = center,
            radius = coreRadius,
        ),
        radius = coreRadius,
        center = center,
    )

    // Energy swirl inside the core region.
    val swirlAlpha = 0.12f + 0.2f * a.energy.value
    rotate(Math.toDegrees(a.spinAngle.toDouble()).toFloat(), center) {
        drawCircle(
            brush = Brush.sweepGradient(
                0f to Color.Transparent,
                0.25f to a.energyColor.copy(alpha = swirlAlpha),
                0.5f to Color.Transparent,
                0.75f to a.energyColor.copy(alpha = swirlAlpha * 0.6f),
                1f to Color.Transparent,
                center = center,
            ),
            radius = radius * 0.62f,
            center = center,
        )
    }

    // Transparent inner glass layers.
    drawCircle(a.metal, radius * 0.76f, center, alpha = 0.16f, style = Stroke(density))
    drawCircle(a.metal, radius * 0.52f, center, alpha = 0.12f, style = Stroke(density))

    // Polished titanium rim.
    drawCircle(
        brush = Brush.radialGradient(
            0.78f to Color.Transparent,
            1f to a.metal.copy(alpha = 0.6f),
            center = center,
            radius = radius,
        ),
        radius = radius,
        center = center,
    )

    // Softbox reflection and specular point, upper left.
    val reflectionCenter = Offset(center.x - radius * 0.34f, center.y - radius * 0.4f)
    drawOval(
        brush = Brush.radialGradient(
            listOf(Color.White.copy(alpha = 0.42f), Color.Transparent),
            center = reflectionCenter,
            radius = radius * 0.3f,
        ),
        topLeft = Offset(reflectionCenter.x - radius * 0.3f, reflectionCenter.y - radius * 0.2f),
        size = Size(radius * 0.6f, radius * 0.4f),
    )
    drawCircle(Color.White.copy(alpha = 0.85f), radius * 0.035f, reflectionCenter)

    // Observing scan band and touch energy, clipped to the sphere.
    if (a.scan.value > 0.01f || a.touchGlow > 0.01f) {
        clip.rewind()
        clip.addOval(Rect(center, radius))
        clipPath(clip) {
            if (a.scan.value > 0.01f) {
                val bandY = center.y - a.scanPosition * radius
                val half = radius * 0.2f
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.5f to a.energyColor.copy(alpha = 0.45f * a.scan.value),
                        1f to Color.Transparent,
                        startY = bandY - half,
                        endY = bandY + half,
                    ),
                    topLeft = Offset(center.x - radius, bandY - half),
                    size = Size(radius * 2f, half * 2f),
                )
            }
            if (a.touchGlow > 0.01f) {
                val touch = Offset(center.x + a.touchX * radius, center.y - a.touchY * radius)
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(a.energyColor.copy(alpha = 0.35f * a.touchGlow), Color.Transparent),
                        center = touch,
                        radius = radius * 0.6f,
                    ),
                    radius = radius * 0.6f,
                    center = touch,
                )
            }
        }
    }

    if (a.pulse > 0f) drawCircle(a.hot, radius, center, alpha = a.pulse * 0.18f)
}
