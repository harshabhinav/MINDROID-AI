package ai.mindroid.designsystem.orb

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Materials of the orb: a titanium-coated glass shell, a smoky glass interior and an energy
 * core. Every state stays inside the OBSIDIAN × TITANIUM × ARCTIC CYAN identity; only the
 * error state warms the core to a muted amber, so it reads as distinct without alarm.
 */
@Immutable
internal data class OrbPalette(
    /** Titanium tint of reflections, rim light and the metal rings. */
    val metal: Color,
    /** Smoky glass seen through the shell. */
    val glass: Color,
    /** Energy core, filaments, comets and waves. */
    val energy: Color,
    /** White-hot centre of the core. */
    val hot: Color,
)

internal object OrbPalettes {
    val Idle = OrbPalette(Color(0xFFBFC7CE), Color(0xFF0E1418), Color(0xFF53DDF2), Color(0xFFE6FAFF))
    val Listening = OrbPalette(Color(0xFFC9D1D8), Color(0xFF0F171C), Color(0xFF6FE6F7), Color(0xFFF2FDFF))
    val Thinking = OrbPalette(Color(0xFFBFC7CE), Color(0xFF0D151A), Color(0xFF3FD3EC), Color(0xFFFFFFFF))
    val Observing = OrbPalette(Color(0xFFD3DAE0), Color(0xFF0E1619), Color(0xFF53DDF2), Color(0xFFE6FAFF))
    val Executing = OrbPalette(Color(0xFFBFC7CE), Color(0xFF0D1418), Color(0xFF45D8F0), Color(0xFFFFFFFF))
    val Completed = OrbPalette(Color(0xFFD9E0E5), Color(0xFF0E171A), Color(0xFF7FEFE2), Color(0xFFF4FFFD))
    val Error = OrbPalette(Color(0xFFB9B3AC), Color(0xFF17120F), Color(0xFFF2A65A), Color(0xFFFFE7CC))
}

/** Platinum dust: the majority of particles and the metal sheen on rings. */
internal val OrbPlatinum = Color(0xFFF2F4F5)

/** Where each animated channel settles for a given state. All values are unitless. */
@Immutable
internal data class OrbTargets(
    /** Overall size multiplier. */
    val scale: Float,
    /** Core activity: filament brightness, turbulence and ring comets, 0..1. */
    val energy: Float,
    /** Rotation speed of the core and shell, rad/s. */
    val spin: Float,
    /** Metal ring visibility, 0..1. */
    val rings: Float,
    /** Ring rotation speed, rad/s. */
    val ringSpeed: Float,
    /** Particle orbital speed multiplier. */
    val particleSpeed: Float,
    /** Particle orbit radius multiplier. */
    val particleSpread: Float,
    /** Halo intensity, 0..1 (kept restrained). */
    val glow: Float,
    /** Sound-reactive waves visibility, 0..1. */
    val listen: Float,
    /** Scanning band and ripples visibility, 0..1. */
    val scan: Float,
    /** Progress ring visibility, 0..1. */
    val progress: Float,
    /** Core pulsation amount, 0..1. */
    val core: Float,
    /** Floating and breathing amplitude, 0..1. */
    val float: Float,
    val palette: OrbPalette,
)

internal fun OrbState.targets(): OrbTargets = when (this) {
    OrbState.Idle -> OrbTargets(
        scale = 1f, energy = 0.28f, spin = 0.22f, rings = 0.6f, ringSpeed = 0.3f,
        particleSpeed = 0.5f, particleSpread = 1f, glow = 0.45f, listen = 0f, scan = 0f,
        progress = 0f, core = 0.35f, float = 1f, palette = OrbPalettes.Idle,
    )
    OrbState.Listening -> OrbTargets(
        scale = 1.06f, energy = 0.5f, spin = 0.32f, rings = 0.45f, ringSpeed = 0.45f,
        particleSpeed = 0.8f, particleSpread = 1.08f, glow = 0.7f, listen = 1f, scan = 0f,
        progress = 0f, core = 0.5f, float = 0.35f, palette = OrbPalettes.Listening,
    )
    OrbState.Thinking -> OrbTargets(
        scale = 1f, energy = 0.85f, spin = 0.7f, rings = 1f, ringSpeed = 1.6f,
        particleSpeed = 1.5f, particleSpread = 0.92f, glow = 0.65f, listen = 0f, scan = 0f,
        progress = 0f, core = 1f, float = 0.2f, palette = OrbPalettes.Thinking,
    )
    OrbState.Observing -> OrbTargets(
        scale = 1.02f, energy = 0.45f, spin = 0.3f, rings = 0.55f, ringSpeed = 0.55f,
        particleSpeed = 0.7f, particleSpread = 1f, glow = 0.55f, listen = 0f, scan = 1f,
        progress = 0f, core = 0.4f, float = 0.2f, palette = OrbPalettes.Observing,
    )
    OrbState.Executing -> OrbTargets(
        scale = 1f, energy = 0.9f, spin = 1.4f, rings = 0.9f, ringSpeed = 2.2f,
        particleSpeed = 1.8f, particleSpread = 0.95f, glow = 0.7f, listen = 0f, scan = 0f,
        progress = 1f, core = 0.8f, float = 0.1f, palette = OrbPalettes.Executing,
    )
    OrbState.Completed -> OrbTargets(
        scale = 1.04f, energy = 0.45f, spin = 0.4f, rings = 0.7f, ringSpeed = 0.6f,
        particleSpeed = 0.8f, particleSpread = 1f, glow = 0.8f, listen = 0f, scan = 0f,
        progress = 0f, core = 0.6f, float = 0.6f, palette = OrbPalettes.Completed,
    )
    OrbState.Error -> OrbTargets(
        scale = 0.97f, energy = 0.3f, spin = 0.12f, rings = 0.45f, ringSpeed = 0.25f,
        particleSpeed = 0.4f, particleSpread = 1f, glow = 0.4f, listen = 0f, scan = 0f,
        progress = 0f, core = 0.3f, float = 0.3f, palette = OrbPalettes.Error,
    )
}
