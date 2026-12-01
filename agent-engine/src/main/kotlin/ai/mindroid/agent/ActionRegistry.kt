package ai.mindroid.agent

/** A typed action parameter. Types drive both the output grammar and validation. */
sealed interface Param {
    val name: String

    data class Text(
        override val name: String,
        val maxLength: Int,
        /** GBNF character class allowed in the value. */
        val charClass: String = ANY_TEXT,
        val minLength: Int = 1,
    ) : Param

    data class Integer(override val name: String, val min: Int, val max: Int) : Param

    data class Bool(override val name: String) : Param

    data class Choice(override val name: String, val options: List<String>) : Param

    companion object {
        /** Any character except a quote, a backslash or a control character. */
        const val ANY_TEXT = """[^"\\\x00-\x1F]"""
    }
}

/** An action the agent may take. Nothing outside [ActionRegistry] can ever run. */
data class ActionSpec(
    val name: String,
    val description: String,
    val params: List<Param>,
)

/**
 * The actions available without screen control (Phase 6 adds tapping and typing). Each is
 * reversible and goes through Android's own apps and settings, which show what happened.
 */
object ActionRegistry {
    val OpenApp = ActionSpec("open_app", "open an installed app by its name", listOf(Param.Text("name", 40)))
    val OpenCamera = ActionSpec("open_camera", "open the camera to take a photo", emptyList())
    val Flashlight = ActionSpec("flashlight", "turn the flashlight on (true) or off (false)", listOf(Param.Bool("on")))
    val SetAlarm = ActionSpec(
        "set_alarm",
        "set an alarm; hour uses the 24-hour clock",
        listOf(Param.Integer("hour", 0, 23), Param.Integer("minute", 0, 59)),
    )
    val SetTimer = ActionSpec(
        "set_timer",
        "start a countdown timer",
        listOf(Param.Integer("minutes", 0, 1439), Param.Integer("seconds", 0, 59)),
    )
    val OpenSettings = ActionSpec(
        "open_settings",
        "open a settings page",
        listOf(Param.Choice("page", listOf("wifi", "bluetooth", "display", "sound", "battery", "location", "apps", "main"))),
    )
    val WebSearch = ActionSpec("web_search", "search the web in the browser", listOf(Param.Text("query", 100)))
    val Dial = ActionSpec(
        "dial",
        "open the phone dialer with a number (the user still presses call)",
        listOf(Param.Text("number", 16, charClass = "[0-9+]", minLength = 3)),
    )
    val SetVolume = ActionSpec("set_volume", "set the media volume in percent", listOf(Param.Integer("level", 0, 100)))

    val all: List<ActionSpec> = listOf(OpenApp, OpenCamera, Flashlight, SetAlarm, SetTimer, OpenSettings, WebSearch, Dial, SetVolume)

    fun byName(name: String): ActionSpec? = all.firstOrNull { it.name == name }
}

/** A validated action from a plan, with typed arguments. */
data class PlannedAction(val spec: ActionSpec, val args: Map<String, Any>) {
    fun text(name: String): String = args.getValue(name) as String
    fun int(name: String): Int = args.getValue(name) as Int
    fun bool(name: String): Boolean = args.getValue(name) as Boolean
}

sealed interface Plan {
    /** Not a phone command: answer it in conversation. */
    data object Chat : Plan

    data class Actions(val steps: List<PlannedAction>) : Plan
}
