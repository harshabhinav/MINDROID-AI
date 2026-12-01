package ai.mindroid.app.feature.home

import ai.mindroid.app.R
import ai.mindroid.core.ai.LocalAiStatus
import ai.mindroid.core.conversation.Conversation
import ai.mindroid.designsystem.orb.OrbState
import androidx.annotation.StringRes
import java.time.LocalDate

data class HomeUiState(
    val daypart: Daypart,
    val date: LocalDate,
    val aiStatus: LocalAiStatus,
    val voiceAvailable: Boolean,
    val orbState: OrbState,
    val suggestions: List<Suggestion>,
    val notice: HomeNotice?,
    val recentConversations: List<Conversation> = emptyList(),
    /** Words heard so far while listening; null when the microphone is closed. */
    val transcript: String? = null,
)

/** Something that stops a request, explained honestly. */
enum class HomeNotice {
    /** No offline speech model is installed. */
    VoiceRequired,

    MicrophoneDenied,

    MicrophoneUnavailable,

    /** A speech model is installed but could not be loaded. */
    VoiceModelFailed,
}

enum class Daypart {
    Morning, Afternoon, Evening, Night;

    companion object {
        fun at(hour: Int): Daypart = when (hour) {
            in 5..11 -> Morning
            in 12..16 -> Afternoon
            in 17..21 -> Evening
            else -> Night
        }
    }
}

/** Prompt suggestions. Tapping one fills the prompt; it never auto-submits. */
enum class Suggestion(@StringRes val label: Int) {
    OpenYouTube(R.string.suggestion_open_youtube),
    WhatsOnScreen(R.string.suggestion_whats_on_screen),
    LatestDownload(R.string.suggestion_latest_download),
    YouTubeCpp(R.string.suggestion_youtube_cpp),
    ChromeMlCourses(R.string.suggestion_chrome_ml),
    OpenInstagram(R.string.suggestion_open_instagram),
    SetAlarm(R.string.suggestion_alarm),
    OpenCalendar(R.string.suggestion_open_calendar),
    ReadScreenAloud(R.string.suggestion_read_screen),
    OpenCamera(R.string.suggestion_open_camera),
}

/**
 * Picks suggestions that fit the time of day, rotating daily so the home screen stays fresh.
 * Deterministic for a given day, so it never reshuffles while the user is looking at it.
 */
object SuggestionCatalog {
    const val VISIBLE_COUNT = 4

    private val candidates: Map<Daypart, List<Suggestion>> = mapOf(
        Daypart.Morning to listOf(
            Suggestion.OpenCalendar, Suggestion.WhatsOnScreen, Suggestion.ChromeMlCourses,
            Suggestion.OpenYouTube, Suggestion.LatestDownload, Suggestion.OpenCamera,
        ),
        Daypart.Afternoon to listOf(
            Suggestion.LatestDownload, Suggestion.YouTubeCpp, Suggestion.WhatsOnScreen,
            Suggestion.ChromeMlCourses, Suggestion.OpenInstagram, Suggestion.OpenCalendar,
        ),
        Daypart.Evening to listOf(
            Suggestion.OpenInstagram, Suggestion.YouTubeCpp, Suggestion.ReadScreenAloud,
            Suggestion.OpenYouTube, Suggestion.SetAlarm, Suggestion.OpenCamera,
        ),
        Daypart.Night to listOf(
            Suggestion.SetAlarm, Suggestion.ReadScreenAloud, Suggestion.WhatsOnScreen,
            Suggestion.OpenYouTube, Suggestion.LatestDownload, Suggestion.OpenInstagram,
        ),
    )

    fun forDay(daypart: Daypart, dayOfYear: Int): List<Suggestion> {
        val pool = candidates.getValue(daypart)
        val shift = Math.floorMod(dayOfYear, pool.size)
        return (pool.drop(shift) + pool.take(shift)).take(VISIBLE_COUNT)
    }
}
