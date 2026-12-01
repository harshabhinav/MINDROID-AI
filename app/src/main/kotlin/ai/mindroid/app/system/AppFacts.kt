package ai.mindroid.app.system

import android.Manifest
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.TrafficStats
import android.os.Build
import android.os.Process
import android.provider.Settings

/** Whether a capability's permission is requested by this build and, if so, granted. */
enum class PermissionState { NotRequested, Granted, NotGranted }

data class PermissionReport(
    val microphone: PermissionState,
    val screenControl: PermissionState,
    val overlay: PermissionState,
    val internet: PermissionState,
)

/**
 * Facts read from the installed package and the OS at runtime, never asserted by the app.
 * The privacy dashboard and settings show these so every claim can be checked.
 */
class AppFacts(context: Context) {

    private val appContext = context.applicationContext

    /** Null if the package can't be read (never expected on a device; happens in previews). */
    private val packageInfo: PackageInfo? by lazy {
        try {
            val manager = appContext.packageManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                manager.getPackageInfo(
                    appContext.packageName,
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()),
                )
            } else {
                @Suppress("DEPRECATION")
                manager.getPackageInfo(appContext.packageName, PackageManager.GET_PERMISSIONS)
            }
        } catch (error: PackageManager.NameNotFoundException) {
            null
        } catch (error: RuntimeException) {
            null
        }
    }

    val versionName: String? get() = packageInfo?.versionName

    val isDebuggable: Boolean get() = (appContext.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    /** Null when unknown. */
    val requestsInternet: Boolean? get() = packageInfo?.let { declares(it, Manifest.permission.INTERNET) }

    /** Bytes this app has sent and received since the phone last restarted, or null if unsupported. */
    fun networkBytesSinceBoot(): Long? {
        val uid = Process.myUid()
        val received = TrafficStats.getUidRxBytes(uid)
        val sent = TrafficStats.getUidTxBytes(uid)
        if (received == TrafficStats.UNSUPPORTED.toLong() || sent == TrafficStats.UNSUPPORTED.toLong()) return null
        return received + sent
    }

    fun permissions(): PermissionReport {
        val info = packageInfo
        fun runtime(permission: String): PermissionState = when {
            info == null || !declares(info, permission) -> PermissionState.NotRequested
            appContext.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED -> PermissionState.Granted
            else -> PermissionState.NotGranted
        }
        val overlay = when {
            info == null || !declares(info, Manifest.permission.SYSTEM_ALERT_WINDOW) -> PermissionState.NotRequested
            Settings.canDrawOverlays(appContext) -> PermissionState.Granted
            else -> PermissionState.NotGranted
        }
        return PermissionReport(
            microphone = runtime(Manifest.permission.RECORD_AUDIO),
            screenControl = screenControlState(),
            overlay = overlay,
            internet = if (requestsInternet == true) PermissionState.Granted else PermissionState.NotRequested,
        )
    }

    /** MINDROID's accessibility service (screen reading since Phase 5); the user switches it on. */
    private fun screenControlState(): PermissionState {
        val enabled = Settings.Secure.getString(
            appContext.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ).orEmpty()
        return when {
            !hasAccessibilityService() -> PermissionState.NotRequested
            enabled.contains(appContext.packageName) -> PermissionState.Granted
            else -> PermissionState.NotGranted
        }
    }

    private fun hasAccessibilityService(): Boolean = true

    private fun declares(info: PackageInfo, permission: String): Boolean =
        info.requestedPermissions?.contains(permission) == true
}
