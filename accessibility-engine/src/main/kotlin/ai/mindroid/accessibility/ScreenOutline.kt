package ai.mindroid.accessibility

/** What an on-screen element is, as far as the reader needs to know. */
enum class UiRole(val label: String?) {
    Text(null),
    Button("button"),
    Field("field"),
    Checkbox("checkbox"),
    Switch("switch"),
    Radio("radio"),
    Image("image"),
    Slider("slider"),
    Container(null),
}

/** A plain copy of one accessibility node, so formatting can be tested without Android. */
data class UiNode(
    val role: UiRole,
    val text: String? = null,
    val description: String? = null,
    val hint: String? = null,
    val checked: Boolean? = null,
    val password: Boolean = false,
    val children: List<UiNode> = emptyList(),
    /** Number of an element MINDROID can act on ("#7"), or null. */
    val id: Int? = null,
)

/**
 * Formats a screen as a short indented list the model can read:
 *
 *     - "Trending"
 *     - #3 [button] "Search"
 *     - #4 [switch, on] "Wi-Fi"
 *     - #5 [field, empty] "Search YouTube"
 *
 * Only elements that carry text or state produce a line; layout containers are skipped and their
 * children keep the parent's depth. Elements that can be acted on carry their number. Password
 * fields never include their contents.
 */
object ScreenOutline {
    const val MAX_LINES = 250
    const val MAX_TEXT = 160

    fun format(root: UiNode, maxLines: Int = MAX_LINES): String {
        val lines = mutableListOf<String>()
        var truncated = false

        fun visit(node: UiNode, depth: Int) {
            if (truncated) return
            val line = describe(node)
            val childDepth = if (line != null) depth + 1 else depth
            if (line != null) {
                if (lines.size >= maxLines) {
                    truncated = true
                    return
                }
                lines += "  ".repeat(depth) + "- " + line
            }
            node.children.forEach { visit(it, childDepth) }
        }
        visit(root, 0)
        if (truncated) lines += "… (more on screen)"
        return lines.joinToString("\n")
    }

    internal fun describe(node: UiNode): String? = describeContent(node)?.let { line -> node.id?.let { "#$it $line" } ?: line }

    private fun describeContent(node: UiNode): String? {
        val tags = mutableListOf<String>()
        node.role.label?.let { tags += it }
        if (node.password) {
            return "[password field]"
        }
        node.checked?.let { tags += if (it) "on" else "off" }

        val text = clean(node.text)
        val description = clean(node.description)?.takeIf { it != text }
        val hint = clean(node.hint)?.takeIf { it != text && it != description }
        if (node.role == UiRole.Field && text == null) tags += "empty"

        // The hint ("Search YouTube") only matters when there is nothing else to name the element.
        val words = listOfNotNull(text, description).ifEmpty { listOfNotNull(hint) }
        if (words.isEmpty() && (node.role == UiRole.Container || node.role == UiRole.Text || node.role == UiRole.Image)) return null
        if (words.isEmpty() && tags.isEmpty()) return null

        val label = words.joinToString(" · ") { "\"$it\"" }
        return listOfNotNull(tags.takeIf { it.isNotEmpty() }?.joinToString(", ", "[", "]"), label.ifEmpty { null }).joinToString(" ")
    }

    private fun clean(value: String?): String? =
        value?.replace(Regex("\\s+"), " ")?.trim()?.takeIf { it.isNotEmpty() }
            ?.let { if (it.length > MAX_TEXT) it.take(MAX_TEXT - 1) + "…" else it }
}
