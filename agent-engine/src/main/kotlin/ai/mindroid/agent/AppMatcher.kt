package ai.mindroid.agent

/** Finds the installed app a spoken or typed name refers to. */
object AppMatcher {

    /** Index of the best match for [query] among [labels], or null if none is close enough. */
    fun best(query: String, labels: List<String>): Int? {
        val wanted = normalize(query)
        if (wanted.isEmpty()) return null
        val names = labels.map(::normalize)
        names.indexOfFirst { it == wanted }.takeIf { it >= 0 }?.let { return it }
        names.indexOfFirst { it.isNotEmpty() && it.startsWith(wanted) }.takeIf { it >= 0 }?.let { return it }
        names.indexOfFirst { it.isNotEmpty() && wanted.length >= 3 && it.contains(wanted) }.takeIf { it >= 0 }?.let { return it }
        // Small spelling slips ("whatsap", "spotfy"), only for names long enough to be distinctive.
        if (wanted.length < 4) return null
        val maxDistance = if (wanted.length >= 8) 2 else 1
        return names.withIndex()
            .map { (index, name) -> index to distance(wanted, name) }
            .filter { it.second <= maxDistance }
            .minByOrNull { it.second }
            ?.first
    }

    internal fun normalize(text: String): String = text.lowercase().filter { it.isLetterOrDigit() }

    private fun distance(a: String, b: String): Int {
        var previous = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val current = IntArray(b.length + 1)
            current[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                current[j] = minOf(previous[j] + 1, current[j - 1] + 1, previous[j - 1] + cost)
            }
            previous = current
        }
        return previous[b.length]
    }
}
