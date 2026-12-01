package ai.mindroid.designsystem.orb

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

internal const val TWO_PI = (2.0 * PI).toFloat()

/** Perspective camera distance from the orb centre, in orb radii. */
internal const val CAMERA_DISTANCE = 4.2f

/**
 * Damped harmonic oscillator (unit mass), integrated with sub-stepped semi-implicit Euler so it
 * stays stable at any frame rate. Gives state transitions real spring physics.
 */
internal class Spring(initial: Float, private val stiffness: Float, dampingRatio: Float) {
    private val damping = 2f * dampingRatio * sqrt(stiffness)

    var value: Float = initial
        private set
    var velocity: Float = 0f
        private set

    fun step(target: Float, dt: Float) {
        var remaining = dt
        while (remaining > 0f) {
            val h = min(remaining, MAX_STEP)
            val acceleration = stiffness * (target - value) - damping * velocity
            velocity += acceleration * h
            value += velocity * h
            remaining -= h
        }
    }

    fun snapTo(target: Float) {
        value = target
        velocity = 0f
    }

    fun kick(impulse: Float) {
        velocity += impulse
    }

    fun isSettled(target: Float, epsilon: Float = 0.002f): Boolean =
        abs(target - value) < epsilon && abs(velocity) < epsilon

    private companion object {
        const val MAX_STEP = 1f / 240f
    }
}

/**
 * All time-varying state of the orb. Plain Kotlin: advanced once per frame from the draw pass
 * and read by the renderers. It owns no Compose state, so stepping it never recomposes.
 */
internal class OrbAnimator(particleCount: Int, seed: Int = 7) {

    var state: OrbState = OrbState.Idle
        private set
    private var initialized = false
    private var lastClock = 0f

    val scale = Spring(1f, stiffness = 140f, dampingRatio = 0.55f)
    val energy = Spring(0f, stiffness = 60f, dampingRatio = 0.9f)
    val spin = Spring(0f, stiffness = 30f, dampingRatio = 1f)
    val rings = Spring(0f, stiffness = 45f, dampingRatio = 0.9f)
    val ringSpeed = Spring(0f, stiffness = 30f, dampingRatio = 1f)
    val particleSpeed = Spring(0f, stiffness = 30f, dampingRatio = 1f)
    val particleSpread = Spring(1f, stiffness = 60f, dampingRatio = 0.7f)
    val glow = Spring(0f, stiffness = 45f, dampingRatio = 0.9f)
    val listen = Spring(0f, stiffness = 70f, dampingRatio = 0.9f)
    val scan = Spring(0f, stiffness = 45f, dampingRatio = 0.9f)
    val progressRing = Spring(0f, stiffness = 60f, dampingRatio = 0.9f)
    val core = Spring(0f, stiffness = 45f, dampingRatio = 0.9f)
    val floatAmount = Spring(1f, stiffness = 25f, dampingRatio = 1f)

    /** Squash while pressed; bouncy recovery on release. */
    val press = Spring(1f, stiffness = 520f, dampingRatio = 0.42f)

    /** Lateral offset for the error shake, in orb radii. Lightly damped, kicked once. */
    val shake = Spring(0f, stiffness = 420f, dampingRatio = 0.16f)

    var metal: Color = OrbPalettes.Idle.metal
        private set
    var glass: Color = OrbPalettes.Idle.glass
        private set
    var energyColor: Color = OrbPalettes.Idle.energy
        private set
    var hot: Color = OrbPalettes.Idle.hot
        private set

    /** Surface rotation, radians. */
    var spinAngle = 0f
        private set

    /** Ring comet phase, radians. */
    var ringPhase = 0f
        private set

    /** Particle orbital clock (speed-weighted seconds). */
    var particleClock = 0f
        private set

    /** Shader animation time; runs faster with energy so thinking looks turbulent. */
    var noiseTime = 0f
        private set

    /** Unweighted animation time for breathing, twinkle and waves. */
    var ambientTime = 0f
        private set

    var scanPhase = 0f
        private set

    /** Observing ripple phase, 0..1. */
    var wavePhase = 0f
        private set

    var indeterminateAngle = 0f
        private set

    /** Completion pulse, 1 at the moment of completion decaying to 0. */
    var pulse = 0f
        private set

    var touchGlow = 0f
        private set
    var touchX = 0f
        private set
    var touchY = 0f
        private set

    /** Smoothed microphone level, 0..1: fast attack, slower release. */
    var audio = 0f
        private set

    var progress = 0f
        private set
    var progressKnown = false
        private set

    val particles = OrbParticles(particleCount, seed)

    /** Scanning band height in orb space (-1 bottom .. 1 top). */
    val scanPosition: Float get() = 0.82f * sin(scanPhase)

    fun touchAt(x: Float, y: Float) {
        touchX = x.coerceIn(-1.2f, 1.2f)
        touchY = y.coerceIn(-1.2f, 1.2f)
    }

    fun advance(
        clockSeconds: Float,
        target: OrbState,
        audioLevel: Float,
        progressValue: Float?,
        pressed: Boolean,
        reducedMotion: Boolean,
    ) {
        if (!initialized) {
            initialized = true
            lastClock = clockSeconds
            snapTo(target)
            audio = audioLevel.coerceIn(0f, 1f)
            if (progressValue != null) {
                progress = progressValue.coerceIn(0f, 1f)
                progressKnown = true
            }
            return
        }
        var dt = clockSeconds - lastClock
        lastClock = clockSeconds
        if (dt == 0f) return
        if (dt < 0f) dt = FALLBACK_DT // the shared clock wrapped
        dt = min(dt, MAX_DT) // resuming after a pause must not jump

        if (target != state) {
            onStateEntered(target, reducedMotion)
            state = target
        }

        val t = target.targets()
        scale.step(t.scale, dt)
        energy.step(t.energy, dt)
        spin.step(t.spin, dt)
        rings.step(t.rings, dt)
        ringSpeed.step(t.ringSpeed, dt)
        particleSpeed.step(t.particleSpeed, dt)
        particleSpread.step(t.particleSpread, dt)
        glow.step(t.glow, dt)
        listen.step(t.listen, dt)
        scan.step(t.scan, dt)
        progressRing.step(t.progress, dt)
        core.step(t.core, dt)
        floatAmount.step(if (reducedMotion) 0f else t.float, dt)
        press.step(if (pressed) PRESSED_SCALE else 1f, dt)
        shake.step(0f, dt)

        val blend = 1f - exp(-dt * PALETTE_RATE)
        metal = lerp(metal, t.palette.metal, blend)
        glass = lerp(glass, t.palette.glass, blend)
        energyColor = lerp(energyColor, t.palette.energy, blend)
        hot = lerp(hot, t.palette.hot, blend)

        val motion = if (reducedMotion) REDUCED_MOTION_FACTOR else 1f
        spinAngle = (spinAngle + spin.value * dt * motion) % TWO_PI
        ringPhase = (ringPhase + ringSpeed.value * dt * motion) % TWO_PI
        particleClock = (particleClock + particleSpeed.value * dt * motion) % TIME_WRAP
        noiseTime = (noiseTime + dt * (0.25f + 0.85f * energy.value) * motion) % TIME_WRAP
        ambientTime = (ambientTime + dt * motion) % TIME_WRAP
        scanPhase = (scanPhase + dt * 1.15f * motion) % TWO_PI
        wavePhase = (wavePhase + dt / 2.6f * motion) % 1f
        indeterminateAngle = (indeterminateAngle + dt * 250f * motion) % 360f

        pulse = max(0f, pulse - dt / PULSE_SECONDS)
        touchGlow = if (pressed) min(1f, touchGlow + dt * 6f) else max(0f, touchGlow - dt * 1.8f)

        val level = audioLevel.coerceIn(0f, 1f)
        val audioRate = if (level > audio) 22f else 5f
        audio += (level - audio) * (1f - exp(-dt * audioRate))

        if (progressValue != null) {
            progress += (progressValue.coerceIn(0f, 1f) - progress) * (1f - exp(-dt * 6f))
            progressKnown = true
        } else {
            progressKnown = false
        }
    }

    private fun onStateEntered(target: OrbState, reducedMotion: Boolean) {
        when (target) {
            OrbState.Completed -> pulse = 1f
            OrbState.Error -> if (!reducedMotion) shake.kick(SHAKE_IMPULSE)
            OrbState.Executing -> progress = 0f
            else -> Unit
        }
    }

    private fun snapTo(target: OrbState) {
        state = target
        val t = target.targets()
        scale.snapTo(t.scale)
        energy.snapTo(t.energy)
        spin.snapTo(t.spin)
        rings.snapTo(t.rings)
        ringSpeed.snapTo(t.ringSpeed)
        particleSpeed.snapTo(t.particleSpeed)
        particleSpread.snapTo(t.particleSpread)
        glow.snapTo(t.glow)
        listen.snapTo(t.listen)
        scan.snapTo(t.scan)
        progressRing.snapTo(t.progress)
        core.snapTo(t.core)
        floatAmount.snapTo(t.float)
        metal = t.palette.metal
        glass = t.palette.glass
        energyColor = t.palette.energy
        hot = t.palette.hot
    }

    companion object {
        const val PRESSED_SCALE = 0.92f
        const val PULSE_SECONDS = 1.3f
        private const val SHAKE_IMPULSE = 1.1f
        private const val PALETTE_RATE = 3.5f
        private const val REDUCED_MOTION_FACTOR = 0.3f
        private const val FALLBACK_DT = 1f / 30f
        private const val MAX_DT = 0.1f
        private const val TIME_WRAP = 4096f
    }
}

/**
 * Particles orbiting the orb on individual inclined circular orbits. Orbit parameters are
 * fixed at creation; positions are projected every frame into preallocated arrays, so the
 * draw loop allocates nothing.
 */
internal class OrbParticles(val count: Int, seed: Int) {
    private val orbit = FloatArray(count)
    private val ux = FloatArray(count)
    private val uy = FloatArray(count)
    private val uz = FloatArray(count)
    private val vx = FloatArray(count)
    private val vy = FloatArray(count)
    private val vz = FloatArray(count)
    private val phase = FloatArray(count)
    private val speed = FloatArray(count)

    val size = FloatArray(count)
    val twinkle = FloatArray(count)
    val accent = BooleanArray(count)

    val screenX = FloatArray(count)
    val screenY = FloatArray(count)

    /** Depth in orb radii, positive toward the viewer. */
    val depth = FloatArray(count)
    val perspective = FloatArray(count)

    init {
        val random = Random(seed)
        for (i in 0 until count) {
            // Denser close to the sphere, thinning outward.
            orbit[i] = 1.16f + random.nextFloat().pow(1.4f) * 0.7f
            // Mostly near-equatorial orbits (a disc-like swarm), a few steep ones for volume.
            val inclination = if (random.nextFloat() < 0.7f) {
                (random.nextFloat() - 0.5f) * 1.1f
            } else {
                (random.nextFloat() - 0.5f) * PI.toFloat()
            }
            val azimuth = random.nextFloat() * TWO_PI
            val nx = sin(inclination) * cos(azimuth)
            val ny = cos(inclination)
            val nz = sin(inclination) * sin(azimuth)
            // u = normalize(n x a), v = n x u, with a chosen away from n.
            val (ax, ay, az) = if (abs(nz) < 0.9f) Triple(0f, 0f, 1f) else Triple(1f, 0f, 0f)
            var cx = ny * az - nz * ay
            var cy = nz * ax - nx * az
            var cz = nx * ay - ny * ax
            val length = sqrt(cx * cx + cy * cy + cz * cz)
            cx /= length
            cy /= length
            cz /= length
            ux[i] = cx
            uy[i] = cy
            uz[i] = cz
            vx[i] = ny * cz - nz * cy
            vy[i] = nz * cx - nx * cz
            vz[i] = nx * cy - ny * cx
            phase[i] = random.nextFloat() * TWO_PI
            speed[i] = (0.35f + random.nextFloat() * 0.65f) * if (random.nextFloat() < 0.18f) -1f else 1f
            size[i] = 0.9f + random.nextFloat().pow(2f) * 1.6f
            twinkle[i] = random.nextFloat() * TWO_PI
            accent[i] = random.nextFloat() < 0.16f
        }
    }

    /** Projects every particle for this frame into screen space with perspective. */
    fun project(
        centerX: Float,
        centerY: Float,
        radiusPx: Float,
        clock: Float,
        spread: Float,
        breatheTime: Float,
    ) {
        for (i in 0 until count) {
            val angle = phase[i] + speed[i] * clock
            val c = cos(angle)
            val s = sin(angle)
            val r = orbit[i] * spread * (1f + 0.04f * sin(breatheTime * 0.9f + phase[i]))
            val x = r * (ux[i] * c + vx[i] * s)
            val y = r * (uy[i] * c + vy[i] * s)
            val z = r * (uz[i] * c + vz[i] * s)
            val f = CAMERA_DISTANCE / (CAMERA_DISTANCE - z)
            screenX[i] = centerX + x * radiusPx * f
            screenY[i] = centerY - y * radiusPx * f
            depth[i] = z
            perspective[i] = f
        }
    }
}
