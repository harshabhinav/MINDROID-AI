package ai.mindroid.models

import java.io.IOException
import java.net.URL

/**
 * Where MINDROID may download from. This is the app's only network path, so it is also the
 * guarantee that nothing else goes online: HTTPS only, and only the hosts that serve the pinned
 * models. Every redirect is checked too.
 */
class HostPolicy(
    private val allowedDomains: Set<String>,
    private val allowPlainHttpLoopback: Boolean = false,
) {
    /** @throws IOException if [url] may not be fetched. */
    fun check(url: URL) {
        val host = url.host.lowercase()
        if (allowPlainHttpLoopback && url.protocol == "http" && host in LOOPBACK) return
        if (url.protocol != "https") throw BlockedHostException("Only HTTPS downloads are allowed: $url")
        if (allowedDomains.none { host == it || host.endsWith(".$it") }) {
            throw BlockedHostException("Downloads from $host are not allowed")
        }
    }

    companion object {
        /** Hugging Face (models; hf.co is its download CDN) and alphacephei.com (Vosk speech). */
        val Default = HostPolicy(setOf("huggingface.co", "hf.co", "alphacephei.com"))

        /** For tests against a local server. */
        val LoopbackForTests = HostPolicy(emptySet(), allowPlainHttpLoopback = true)

        private val LOOPBACK = setOf("127.0.0.1", "localhost")
    }
}

class BlockedHostException(message: String) : IOException(message)
