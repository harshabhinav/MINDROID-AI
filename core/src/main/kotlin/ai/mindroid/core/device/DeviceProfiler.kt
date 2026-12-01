package ai.mindroid.core.device

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.StatFs

/** Reads the current [DeviceProfile]. Performs light I/O; call off the main thread. */
class DeviceProfiler(context: Context) {

    private val appContext = context.applicationContext

    fun profile(): DeviceProfile {
        val activityManager = appContext.getSystemService(ActivityManager::class.java)
        val memory = ActivityManager.MemoryInfo().also(activityManager::getMemoryInfo)
        val storage = StatFs(appContext.filesDir.absolutePath)

        return DeviceProfile(
            manufacturer = Build.MANUFACTURER.replaceFirstChar { it.titlecase() },
            model = Build.MODEL,
            socModel = socModel(),
            androidRelease = Build.VERSION.RELEASE,
            sdkInt = Build.VERSION.SDK_INT,
            totalRamBytes = memory.totalMem,
            availableRamBytes = memory.availMem,
            isLowRamDevice = activityManager.isLowRamDevice,
            cpuCores = Runtime.getRuntime().availableProcessors(),
            supportedAbis = Build.SUPPORTED_ABIS.toList(),
            freeStorageBytes = storage.availableBytes,
            totalStorageBytes = storage.totalBytes,
        )
    }

    private fun socModel(): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        return Build.SOC_MODEL.takeUnless { it.isBlank() || it == Build.UNKNOWN }
    }
}
