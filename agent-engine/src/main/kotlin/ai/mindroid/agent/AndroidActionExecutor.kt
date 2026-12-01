package ai.mindroid.agent

import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.text.format.DateFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar

/**
 * Runs registry actions through Android's own apps and system services. Nothing here needs screen
 * control; each action is visible to the user and easy to undo.
 */
class AndroidActionExecutor(context: Context) : ActionExecutor {

    private val context = context.applicationContext

    override suspend fun execute(action: PlannedAction): ActionResult = when (action.spec) {
        ActionRegistry.OpenApp -> openApp(action.text("name"))
        ActionRegistry.OpenCamera -> launch(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), R.string.agent_opened_camera)
        ActionRegistry.Flashlight -> flashlight(action.bool("on"))
        ActionRegistry.SetAlarm -> setAlarm(action.int("hour"), action.int("minute"))
        ActionRegistry.SetTimer -> setTimer(action.int("minutes") * 60 + action.int("seconds"))
        ActionRegistry.OpenSettings -> openSettings(action.text("page"))
        ActionRegistry.WebSearch -> webSearch(action.text("query"))
        ActionRegistry.Dial -> launch(
            Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(action.text("number")))),
            R.string.agent_dialer,
            action.text("number"),
        )
        ActionRegistry.SetVolume -> setVolume(action.int("level"))
        else -> failure(R.string.agent_no_app_for)
    }

    private suspend fun openApp(name: String): ActionResult {
        val apps = withContext(Dispatchers.IO) {
            val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            @Suppress("DEPRECATION") // The flags overload needs API 33.
            context.packageManager.queryIntentActivities(launcher, PackageManager.MATCH_ALL)
                .filter { it.activityInfo.packageName != context.packageName }
                .map { it.activityInfo.packageName to it.loadLabel(context.packageManager).toString() }
        }
        val index = AppMatcher.best(name, apps.map { it.second }) ?: return failure(R.string.agent_app_not_found, name)
        val (packageName, label) = apps[index]
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return failure(R.string.agent_app_not_found, name)
        return launch(intent, R.string.agent_opened_app, label)
    }

    private fun flashlight(on: Boolean): ActionResult {
        val cameras = context.getSystemService(CameraManager::class.java) ?: return failure(R.string.agent_no_flashlight)
        return try {
            val id = cameras.cameraIdList.firstOrNull {
                cameras.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return failure(R.string.agent_no_flashlight)
            cameras.setTorchMode(id, on)
            success(if (on) R.string.agent_flashlight_on else R.string.agent_flashlight_off)
        } catch (busy: CameraAccessException) {
            failure(R.string.agent_flashlight_busy)
        }
    }

    private fun setAlarm(hour: Int, minute: Int): ActionResult {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, hour)
            .putExtra(AlarmClock.EXTRA_MINUTES, minute)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        val time = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
        }
        return launch(intent, R.string.agent_alarm_set, DateFormat.getTimeFormat(context).format(time.time))
    }

    private fun setTimer(totalSeconds: Int): ActionResult {
        if (totalSeconds <= 0) return failure(R.string.agent_timer_zero)
        val intent = Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, totalSeconds)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        val length = listOfNotNull(
            minutes.takeIf { it > 0 }?.let { context.getString(R.string.agent_duration_minutes, it) },
            seconds.takeIf { it > 0 }?.let { context.getString(R.string.agent_duration_seconds, it) },
        ).joinToString(" ")
        return launch(intent, R.string.agent_timer_set, length)
    }

    private fun openSettings(page: String): ActionResult {
        val (action, label) = when (page) {
            "wifi" -> Settings.ACTION_WIFI_SETTINGS to R.string.agent_page_wifi
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS to R.string.agent_page_bluetooth
            "display" -> Settings.ACTION_DISPLAY_SETTINGS to R.string.agent_page_display
            "sound" -> Settings.ACTION_SOUND_SETTINGS to R.string.agent_page_sound
            "battery" -> Intent.ACTION_POWER_USAGE_SUMMARY to R.string.agent_page_battery
            "location" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS to R.string.agent_page_location
            "apps" -> Settings.ACTION_APPLICATION_SETTINGS to R.string.agent_page_apps
            else -> Settings.ACTION_SETTINGS to R.string.agent_page_main
        }
        return launch(Intent(action), R.string.agent_settings_opened, context.getString(label))
    }

    private fun webSearch(query: String): ActionResult {
        val search = Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, query)
        val result = launch(search, R.string.agent_searching, query)
        if (result.succeeded) return result
        val browser = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(query)))
        return launch(browser, R.string.agent_searching, query)
    }

    private fun setVolume(level: Int): ActionResult {
        val audio = context.getSystemService(AudioManager::class.java) ?: return failure(R.string.agent_no_app_for)
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        return try {
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, (level * max + 50) / 100, AudioManager.FLAG_SHOW_UI)
            success(R.string.agent_volume_set, level)
        } catch (blocked: SecurityException) {
            // Do Not Disturb can block volume changes.
            failure(R.string.agent_volume_blocked)
        }
    }

    private fun launch(intent: Intent, message: Int, vararg args: Any): ActionResult = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        success(message, *args)
    } catch (missing: ActivityNotFoundException) {
        failure(R.string.agent_no_app_for)
    } catch (denied: SecurityException) {
        failure(R.string.agent_no_app_for)
    }

    private fun success(message: Int, vararg args: Any) = ActionResult(true, context.getString(message, *args))

    private fun failure(message: Int, vararg args: Any) = ActionResult(false, context.getString(message, *args))
}
