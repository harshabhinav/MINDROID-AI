package ai.mindroid.accessibility

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenOutlineTest {

    private val settingsScreen = UiNode(
        role = UiRole.Container,
        children = listOf(
            UiNode(UiRole.Text, text = "Network & internet"),
            UiNode(
                UiRole.Button,
                children = listOf(UiNode(UiRole.Text, text = "Wi-Fi"), UiNode(UiRole.Text, text = "HomeNet")),
            ),
            UiNode(UiRole.Switch, text = "Aeroplane mode", checked = false),
            UiNode(UiRole.Field, hint = "Search settings"),
            UiNode(UiRole.Container, children = listOf(UiNode(UiRole.Image))),
        ),
    )

    @Test
    fun `a screen becomes an indented outline of what can be read`() {
        assertEquals(
            listOf(
                "- \"Network & internet\"",
                "- [button]",
                "  - \"Wi-Fi\"",
                "  - \"HomeNet\"",
                "- [switch, off] \"Aeroplane mode\"",
                "- [field, empty] \"Search settings\"",
            ).joinToString("\n"),
            ScreenOutline.format(settingsScreen),
        )
    }

    @Test
    fun `password fields never reveal their contents`() {
        val login = UiNode(UiRole.Container, children = listOf(UiNode(UiRole.Field, text = "hunter2", password = true)))
        val outline = ScreenOutline.format(login)
        assertEquals("- [password field]", outline)
        assertFalse(outline.contains("hunter2"))
    }

    @Test
    fun `descriptions add to text without repeating it`() {
        assertEquals("[button] \"Play\"", ScreenOutline.describe(UiNode(UiRole.Button, text = "Play", description = "Play")))
        assertEquals("[image] \"Profile photo\"", ScreenOutline.describe(UiNode(UiRole.Image, description = "Profile photo")))
        assertEquals("\"Inbox\" · \"3 unread\"", ScreenOutline.describe(UiNode(UiRole.Text, text = "Inbox", description = "3 unread")))
    }

    @Test
    fun `long text is shortened and whitespace collapsed`() {
        val line = ScreenOutline.describe(UiNode(UiRole.Text, text = "a  b\n\nc " + "x".repeat(500)))!!
        assertTrue(line.startsWith("\"a b c "))
        assertTrue(line.length <= ScreenOutline.MAX_TEXT + 2)
    }

    @Test
    fun `very long screens are cut off and say so`() {
        val list = UiNode(UiRole.Container, children = List(400) { UiNode(UiRole.Text, text = "Item $it") })
        val lines = ScreenOutline.format(list, maxLines = 50).lines()
        assertEquals(51, lines.size)
        assertEquals("… (more on screen)", lines.last())
    }

    @Test
    fun `actionable elements carry their number`() {
        val screen = UiNode(
            UiRole.Container,
            children = listOf(
                UiNode(UiRole.Button, text = "Subscribe", id = 12),
                UiNode(UiRole.Field, hint = "Search", id = 4),
                UiNode(UiRole.Text, text = "Not actionable"),
            ),
        )
        assertEquals(
            listOf("- #12 [button] \"Subscribe\"", "- #4 [field, empty] \"Search\"", "- \"Not actionable\"").joinToString("\n"),
            ScreenOutline.format(screen),
        )
        assertEquals("- \"Subscribed\"", stripIds("- #3 \"Subscribed\""))
    }

    @Test
    fun `screenshots are scaled to fit and packed as RGB`() {
        assertEquals(1024 to 473, ImageReducer.targetSize(2400, 1108))
        assertEquals(500 to 300, ImageReducer.targetSize(500, 300))
        val rgb = ImageReducer.toRgb(intArrayOf(0xFF112233.toInt(), 0x80FFFFFF.toInt()))
        assertEquals(listOf(0x11, 0x22, 0x33, 0xFF, 0xFF, 0xFF), rgb.map { it.toInt() and 0xFF })
    }
}
