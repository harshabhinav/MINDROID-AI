package ai.mindroid.core.device

/** A snapshot of the hardware MINDROID is running on. */
data class DeviceProfile(
    val manufacturer: String,
    val model: String,
    /** Chipset identifier (e.g. "MT6833"). Only reported on Android 12+. */
    val socModel: String?,
    val androidRelease: String,
    val sdkInt: Int,
    val totalRamBytes: Long,
    val availableRamBytes: Long,
    val isLowRamDevice: Boolean,
    val cpuCores: Int,
    val supportedAbis: List<String>,
    val freeStorageBytes: Long,
    val totalStorageBytes: Long,
) {
    /** llama.cpp-class inference needs a 64-bit ABI to be usable. */
    val is64Bit: Boolean get() = supportedAbis.any { it == "arm64-v8a" || it == "x86_64" }

    val tier: DeviceTier get() = DeviceTier.classify(totalRamBytes, is64Bit, isLowRamDevice)

    /** AGSL runtime shaders (used by the orb) require Android 13. */
    val supportsRuntimeShaders: Boolean get() = sdkInt >= 33
}
