package ai.mindroid.designsystem.icon

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * MINDROID's own line icon set: 24 dp grid, 1.7 px rounded strokes, drawn to match Sora's
 * geometry. Original artwork (no third-party icon dependency); tinted by the caller.
 */
object MindroidIcons {
    val Home: ImageVector by lazy {
        strokeIcon(
            "Home",
            "M3.5 10.2L12 3.6L20.5 10.2",
            "M5.6 8.6V18.4A2 2 0 0 0 7.6 20.4H16.4A2 2 0 0 0 18.4 18.4V8.6",
            "M10 20.4V15.6A2 2 0 0 1 14 15.6V20.4",
        )
    }

    val Activity: ImageVector by lazy { strokeIcon("Activity", "M3 12.5H7L9.5 6L14.5 18L17 12.5H21") }

    val Models: ImageVector by lazy {
        strokeIcon(
            "Models",
            "M12 3L19.5 7.25V16.75L12 21L4.5 16.75V7.25Z",
            "M4.5 7.25L12 11.5L19.5 7.25",
            "M12 11.5V21",
        )
    }

    val Settings: ImageVector by lazy {
        strokeIcon(
            "Settings",
            "M4 7.5H12.5",
            "M17 7.5H20",
            "M4 16.5H6.75",
            "M11.25 16.5H20",
            "M17 7.5A2.25 2.25 0 1 1 12.5 7.5A2.25 2.25 0 1 1 17 7.5Z",
            "M11.25 16.5A2.25 2.25 0 1 1 6.75 16.5A2.25 2.25 0 1 1 11.25 16.5Z",
        )
    }

    val Mic: ImageVector by lazy {
        strokeIcon(
            "Mic",
            "M12 3.5A3 3 0 0 1 15 6.5V11.5A3 3 0 0 1 9 11.5V6.5A3 3 0 0 1 12 3.5Z",
            "M5.5 11A6.5 6.5 0 0 0 18.5 11",
            "M12 17.5V20.5",
        )
    }

    val Send: ImageVector by lazy { strokeIcon("Send", "M12 19V5.5", "M6.5 11L12 5.5L17.5 11") }

    val OpenApp: ImageVector by lazy {
        strokeIcon(
            "OpenApp",
            "M14 4H20V10",
            "M20 4L11.5 12.5",
            "M18.5 14V18A2 2 0 0 1 16.5 20H6A2 2 0 0 1 4 18V7.5A2 2 0 0 1 6 5.5H10",
        )
    }

    val ScanScreen: ImageVector by lazy {
        strokeIcon(
            "ScanScreen",
            "M4 8.5V6A2 2 0 0 1 6 4H8.5",
            "M15.5 4H18A2 2 0 0 1 20 6V8.5",
            "M20 15.5V18A2 2 0 0 1 18 20H15.5",
            "M8.5 20H6A2 2 0 0 1 4 18V15.5",
            "M7 12C8.4 9.7 10.1 8.6 12 8.6C13.9 8.6 15.6 9.7 17 12C15.6 14.3 13.9 15.4 12 15.4C10.1 15.4 8.4 14.3 7 12Z",
            "M13.5 12A1.5 1.5 0 1 1 10.5 12A1.5 1.5 0 1 1 13.5 12Z",
        )
    }

    val Search: ImageVector by lazy {
        strokeIcon("Search", "M16.5 10.5A6 6 0 1 1 4.5 10.5A6 6 0 1 1 16.5 10.5Z", "M15 15L20 20")
    }

    val Bolt: ImageVector by lazy { strokeIcon("Bolt", "M13 3L5.5 13.5H11.5L10.5 21L18.5 10H12.5L13 3Z") }

    val Sparkle: ImageVector by lazy {
        strokeIcon(
            "Sparkle",
            "M12 3C12.6 7.6 14.4 9.4 19 10C14.4 10.6 12.6 12.4 12 17C11.4 12.4 9.6 10.6 5 10C9.6 9.4 11.4 7.6 12 3Z",
            "M18.5 15.5C18.7 16.8 19.2 17.3 20.5 17.5C19.2 17.7 18.7 18.2 18.5 19.5C18.3 18.2 17.8 17.7 16.5 17.5C17.8 17.3 18.3 16.8 18.5 15.5Z",
        )
    }

    val Close: ImageVector by lazy { strokeIcon("Close", "M6.5 6.5L17.5 17.5", "M17.5 6.5L6.5 17.5") }

    val ChevronRight: ImageVector by lazy { strokeIcon("ChevronRight", "M9.5 5.5L16 12L9.5 18.5") }

    val ArrowBack: ImageVector by lazy { strokeIcon("ArrowBack", "M14.5 5.5L8 12L14.5 18.5") }

    val Shield: ImageVector by lazy {
        strokeIcon(
            "Shield",
            "M12 3.5L19 6.4V11.4C19 15.7 16.1 19 12 20.5C7.9 19 5 15.7 5 11.4V6.4Z",
            "M9 12L11.2 14.2L15.2 10.2",
        )
    }

    val Chip: ImageVector by lazy {
        strokeIcon(
            "Chip",
            "M7.5 5.5H16.5A2 2 0 0 1 18.5 7.5V16.5A2 2 0 0 1 16.5 18.5H7.5A2 2 0 0 1 5.5 16.5V7.5A2 2 0 0 1 7.5 5.5Z",
            "M9.75 9.75H14.25V14.25H9.75Z",
            "M9.5 2.75V5.5", "M14.5 2.75V5.5", "M9.5 18.5V21.25", "M14.5 18.5V21.25",
            "M2.75 9.5H5.5", "M2.75 14.5H5.5", "M18.5 9.5H21.25", "M18.5 14.5H21.25",
        )
    }

    val Memory: ImageVector by lazy {
        strokeIcon(
            "Memory",
            "M3.5 7.5H20.5V15.5H3.5Z",
            "M7 15.5V18.5", "M12 15.5V18.5", "M17 15.5V18.5",
            "M7.5 10.5V12.5", "M10.5 10.5V12.5", "M13.5 10.5V12.5", "M16.5 10.5V12.5",
        )
    }

    val Storage: ImageVector by lazy {
        strokeIcon(
            "Storage",
            "M5 6.5C5 5.1 8.1 4 12 4C15.9 4 19 5.1 19 6.5C19 7.9 15.9 9 12 9C8.1 9 5 7.9 5 6.5Z",
            "M5 6.5V17.5C5 18.9 8.1 20 12 20C15.9 20 19 18.9 19 17.5V6.5",
            "M5 12C5 13.4 8.1 14.5 12 14.5C15.9 14.5 19 13.4 19 12",
        )
    }

    val Phone: ImageVector by lazy {
        strokeIcon(
            "Phone",
            "M8 3H16A2 2 0 0 1 18 5V19A2 2 0 0 1 16 21H8A2 2 0 0 1 6 19V5A2 2 0 0 1 8 3Z",
            "M11 18H13",
        )
    }

    val Info: ImageVector by lazy {
        strokeIcon("Info", "M21 12A9 9 0 1 1 3 12A9 9 0 1 1 21 12Z", "M12 11V16.5", "M12 7.75V7.8")
    }

    val Download: ImageVector by lazy { strokeIcon("Download", "M12 4V15", "M7 10.5L12 15.5L17 10.5", "M5 19.5H19") }

    val Flask: ImageVector by lazy {
        strokeIcon(
            "Flask",
            "M9.5 3.5H14.5",
            "M10.5 3.5V9L5.6 17.8A1.8 1.8 0 0 0 7.2 20.5H16.8A1.8 1.8 0 0 0 18.4 17.8L13.5 9V3.5",
            "M7.8 14.5H16.2",
        )
    }

    val Waveform: ImageVector by lazy {
        strokeIcon("Waveform", "M4 10V14", "M8 7V17", "M12 4.5V19.5", "M16 7V17", "M20 10V14")
    }

    val Layers: ImageVector by lazy {
        strokeIcon(
            "Layers",
            "M12 4L20.5 8.5L12 13L3.5 8.5Z",
            "M3.5 12.5L12 17L20.5 12.5",
            "M3.5 16.5L12 21L20.5 16.5",
        )
    }

    val Check: ImageVector by lazy { strokeIcon("Check", "M5.5 12.5L10 17L18.5 7.5") }

    val History: ImageVector by lazy {
        strokeIcon("History", "M20.5 12A8.5 8.5 0 1 1 3.5 12A8.5 8.5 0 1 1 20.5 12Z", "M12 7.5V12L15 14")
    }

    val Trash: ImageVector by lazy {
        strokeIcon(
            "Trash",
            "M4.5 7H19.5",
            "M9.5 7V5A1 1 0 0 1 10.5 4H13.5A1 1 0 0 1 14.5 5V7",
            "M6.5 7L7.4 19A1.6 1.6 0 0 0 9 20.5H15A1.6 1.6 0 0 0 16.6 19L17.5 7",
            "M10 11V16.5",
            "M14 11V16.5",
        )
    }

    val Copy: ImageVector by lazy {
        strokeIcon(
            "Copy",
            "M9.5 9.5H18A1.5 1.5 0 0 1 19.5 11V18.5A1.5 1.5 0 0 1 18 20H11A1.5 1.5 0 0 1 9.5 18.5Z",
            "M14.5 9.5V6A1.5 1.5 0 0 0 13 4.5H6A1.5 1.5 0 0 0 4.5 6V13A1.5 1.5 0 0 0 6 14.5H9.5",
        )
    }

    val Refresh: ImageVector by lazy {
        strokeIcon("Refresh", "M19.5 12A7.5 7.5 0 1 1 17 6.4", "M17.5 3.5V7H14")
    }

    val Stop: ImageVector by lazy {
        strokeIcon("Stop", "M8 7H16A1 1 0 0 1 17 8V16A1 1 0 0 1 16 17H8A1 1 0 0 1 7 16V8A1 1 0 0 1 8 7Z")
    }

    val Chat: ImageVector by lazy {
        strokeIcon("Chat", "M5 6.5A2 2 0 0 1 7 4.5H17A2 2 0 0 1 19 6.5V14A2 2 0 0 1 17 16H11L7 19.5V16A2 2 0 0 1 5 14Z")
    }

    val Lock: ImageVector by lazy {
        strokeIcon(
            "Lock",
            "M7 10.5H17A1.5 1.5 0 0 1 18.5 12V18.5A1.5 1.5 0 0 1 17 20H7A1.5 1.5 0 0 1 5.5 18.5V12A1.5 1.5 0 0 1 7 10.5Z",
            "M8.5 10.5V8A3.5 3.5 0 0 1 15.5 8V10.5",
        )
    }
}

private fun strokeIcon(name: String, vararg paths: String): ImageVector =
    ImageVector.Builder(
        name = "Mindroid.$name",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        paths.forEach { data ->
            addPath(
                pathData = addPathNodes(data),
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.7f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()
