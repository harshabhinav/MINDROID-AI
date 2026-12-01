package ai.mindroid.designsystem.orb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class OrbAnimatorTest {

    private fun OrbAnimator.run(
        state: OrbState,
        seconds: Float,
        start: Float = 0f,
        audio: Float = 0f,
        progress: Float? = null,
        pressed: Boolean = false,
        reducedMotion: Boolean = false,
        onFrame: (OrbAnimator) -> Unit = {},
    ): Float {
        var t = start
        val end = start + seconds
        while (t < end) {
            t += 1f / 60f
            advance(t, state, audio, progress, pressed, reducedMotion)
            onFrame(this)
        }
        return t
    }

    @Test
    fun `first frame snaps to the requested state without animating`() {
        val animator = OrbAnimator(particleCount = 8)
        animator.advance(0f, OrbState.Thinking, 0f, null, pressed = false, reducedMotion = false)
        assertEquals(OrbState.Thinking.targets().rings, animator.rings.value, 1e-6f)
        assertEquals(OrbState.Thinking.targets().spin, animator.spin.value, 1e-6f)
    }

    @Test
    fun `state transitions settle on the new targets`() {
        val animator = OrbAnimator(particleCount = 8)
        animator.advance(0f, OrbState.Idle, 0f, null, pressed = false, reducedMotion = false)
        animator.run(OrbState.Executing, seconds = 3f)
        val target = OrbState.Executing.targets()
        assertEquals(target.progress, animator.progressRing.value, 0.01f)
        assertEquals(target.spin, animator.spin.value, 0.01f)
        assertEquals(target.scale, animator.scale.value, 0.01f)
    }

    @Test
    fun `completion fires a single pulse that fades out`() {
        val animator = OrbAnimator(particleCount = 8)
        animator.advance(0f, OrbState.Executing, 0f, null, pressed = false, reducedMotion = false)
        val t = animator.run(OrbState.Completed, seconds = 0.1f)
        assertTrue("pulse should be visible right after completing", animator.pulse > 0.8f)
        animator.run(OrbState.Completed, seconds = 1.5f, start = t)
        assertEquals(0f, animator.pulse, 0f)
    }

    @Test
    fun `error shake is gentle and dies out`() {
        val animator = OrbAnimator(particleCount = 8)
        animator.advance(0f, OrbState.Idle, 0f, null, pressed = false, reducedMotion = false)
        var peak = 0f
        animator.run(OrbState.Error, seconds = 2.5f) { peak = maxOf(peak, abs(it.shake.value)) }
        assertTrue("shake should move the orb", peak > 0.01f)
        assertTrue("shake must stay subtle (was $peak radii)", peak < 0.08f)
        assertTrue("shake should settle", abs(animator.shake.value) < 0.005f)
    }

    @Test
    fun `reduced motion skips the shake`() {
        val animator = OrbAnimator(particleCount = 8)
        animator.advance(0f, OrbState.Idle, 0f, null, pressed = false, reducedMotion = true)
        var peak = 0f
        animator.run(OrbState.Error, seconds = 1f, reducedMotion = true) { peak = maxOf(peak, abs(it.shake.value)) }
        assertEquals(0f, peak, 0f)
    }

    @Test
    fun `a long pause does not make the orb jump`() {
        val animator = OrbAnimator(particleCount = 8)
        animator.advance(0f, OrbState.Idle, 0f, null, pressed = false, reducedMotion = false)
        animator.advance(0.016f, OrbState.Idle, 0f, null, pressed = false, reducedMotion = false)
        val before = animator.spinAngle
        animator.advance(30f, OrbState.Idle, 0f, null, pressed = false, reducedMotion = false)
        val advanced = animator.spinAngle - before
        // Clamped to a 0.1 s step at idle spin speed.
        assertTrue("spin advanced $advanced rad", advanced <= OrbState.Idle.targets().spin * 0.1f + 1e-4f)
    }

    @Test
    fun `microphone level attacks fast and releases slowly`() {
        val animator = OrbAnimator(particleCount = 8)
        animator.advance(0f, OrbState.Listening, 0f, null, pressed = false, reducedMotion = false)
        val t = animator.run(OrbState.Listening, seconds = 0.15f, audio = 1f)
        assertTrue("attack should reach most of the level quickly", animator.audio > 0.9f)
        animator.run(OrbState.Listening, seconds = 0.15f, start = t, audio = 0f)
        assertTrue("release should be gradual", animator.audio > 0.3f)
    }

    @Test
    fun `pressing squashes the orb and releasing restores it`() {
        val animator = OrbAnimator(particleCount = 8)
        animator.advance(0f, OrbState.Idle, 0f, null, pressed = false, reducedMotion = false)
        val t = animator.run(OrbState.Idle, seconds = 0.4f, pressed = true)
        assertEquals(OrbAnimator.PRESSED_SCALE, animator.press.value, 0.01f)
        animator.run(OrbState.Idle, seconds = 1.5f, start = t, pressed = false)
        assertEquals(1f, animator.press.value, 0.01f)
    }

    @Test
    fun `particles project in front of and behind the sphere`() {
        val particles = OrbParticles(count = 200, seed = 3)
        particles.project(centerX = 0f, centerY = 0f, radiusPx = 100f, clock = 1.3f, spread = 1f, breatheTime = 0f)
        val front = particles.depth.count { it >= 0f }
        assertTrue("expected a mix of near and far particles, got $front of 200 in front", front in 40..160)
    }
}
