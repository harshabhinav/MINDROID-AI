package ai.mindroid.designsystem.orb

/** Visual states of the MINDROID orb. Each one mirrors an assistant phase. */
enum class OrbState {
    /** Floating, breathing, quietly alive. */
    Idle,

    /** Expanded and sound-reactive while the microphone is open. */
    Listening,

    /** Energy rings spin up around a pulsing core. */
    Thinking,

    /** A scanning band sweeps the sphere while waves ripple outward. */
    Observing,

    /** Faster rotation and a progress ring while actions run. */
    Executing,

    /** A brief success pulse. */
    Completed,

    /** Warm, muted tones and a single soft shake; distinct, never alarming. */
    Error,
}

/** How the orb body is rendered. */
enum class OrbRenderer {
    /** AGSL shader on Android 13+, layered Canvas gradients below that. */
    Auto,

    /** Force the Canvas renderer (diagnostics and visual comparison). */
    Canvas,
}
