package ai.mindroid.core.device

/**
 * How much local AI a device can carry. Decides which models MINDROID offers and whether the
 * vision projector may stay resident next to the language model.
 *
 * Thresholds use the RAM Android reports, which is always below the marketed size because of
 * firmware carve-outs (a "6 GB" phone reports roughly 5.4–5.7 GiB). They are starting
 * heuristics; Phase 9 calibrates them against measured load and low-memory-killer behaviour.
 */
enum class DeviceTier(
    /** Largest recommended model, in billions of parameters, at 4-bit quantisation. */
    val maxModelBillions: Float,
    /** Whether the vision projector can stay loaded alongside the language model. */
    val visionResident: Boolean,
) {
    /** 32-bit only, flagged low-RAM, or under ~4 GB: no local language model. */
    Unsupported(maxModelBillions = 0f, visionResident = false),

    /** ~4 GB phones: compact (~1B) models; vision loads on demand. */
    Lightweight(maxModelBillions = 1f, visionResident = false),

    /** ~6 GB phones: up to ~2B models; one model in memory at a time. */
    Standard(maxModelBillions = 2.5f, visionResident = false),

    /** ~8 GB phones: ~2B models with vision kept ready. */
    Performance(maxModelBillions = 2.5f, visionResident = true),

    /** 12 GB and above: up to ~4B models with vision kept ready. */
    Flagship(maxModelBillions = 5f, visionResident = true);

    companion object {
        private const val GIB = 1024L * 1024L * 1024L

        internal const val LIGHTWEIGHT_MIN_BYTES = 3L * GIB + GIB / 4 // 3.25 GiB
        internal const val STANDARD_MIN_BYTES = 5L * GIB // 5.0 GiB
        internal const val PERFORMANCE_MIN_BYTES = 7L * GIB // 7.0 GiB
        internal const val FLAGSHIP_MIN_BYTES = 10L * GIB + GIB / 2 // 10.5 GiB

        fun classify(totalRamBytes: Long, is64Bit: Boolean, isLowRamDevice: Boolean): DeviceTier = when {
            !is64Bit || isLowRamDevice || totalRamBytes < LIGHTWEIGHT_MIN_BYTES -> Unsupported
            totalRamBytes < STANDARD_MIN_BYTES -> Lightweight
            totalRamBytes < PERFORMANCE_MIN_BYTES -> Standard
            totalRamBytes < FLAGSHIP_MIN_BYTES -> Performance
            else -> Flagship
        }
    }
}
