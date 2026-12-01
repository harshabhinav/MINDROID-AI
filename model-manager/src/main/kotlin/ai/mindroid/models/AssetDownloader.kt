package ai.mindroid.models

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

/**
 * Downloads one file over HTTPS into [target], resuming a partial file with an HTTP Range
 * request. Pure java.net/java.io, so it is unit-tested on the JVM against a local server.
 */
class AssetDownloader(
    private val connectTimeoutMillis: Int = 15_000,
    private val readTimeoutMillis: Int = 30_000,
    private val hostPolicy: HostPolicy = HostPolicy.Default,
) {
    /**
     * @param onProgress bytes on disk so far, reported about every 512 KB.
     * @throws IOException on network errors or when the finished file is not [expectedSize] bytes.
     */
    suspend fun download(url: String, target: File, expectedSize: Long, onProgress: (Long) -> Unit) =
        withContext(Dispatchers.IO) {
            target.parentFile?.mkdirs()
            var existing = if (target.exists()) target.length() else 0L
            if (existing > expectedSize) {
                target.delete()
                existing = 0L
            }
            if (existing == expectedSize) {
                onProgress(existing)
                return@withContext
            }
            val connection = open(URL(url), existing)
            try {
                val code = connection.responseCode
                if (code != HttpURLConnection.HTTP_OK && code != HttpURLConnection.HTTP_PARTIAL) {
                    throw IOException("Server answered HTTP $code")
                }
                // A server that ignores Range sends the whole file again: start over.
                val append = code == HttpURLConnection.HTTP_PARTIAL
                var total = if (append) existing else 0L
                FileOutputStream(target, append).use { output ->
                    connection.inputStream.use { input ->
                        val buffer = ByteArray(BUFFER_BYTES)
                        var reported = total
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            total += read
                            if (total - reported >= REPORT_EVERY_BYTES) {
                                onProgress(total)
                                reported = total
                            }
                        }
                    }
                }
                onProgress(total)
                if (target.length() != expectedSize) {
                    throw IOException("Incomplete download: ${target.length()} of $expectedSize bytes")
                }
            } finally {
                connection.disconnect()
            }
        }

    /**
     * Connects to [start], following redirects by hand so that every hop is checked against the
     * host policy before anything is sent to it.
     */
    private fun open(start: URL, existing: Long): HttpURLConnection {
        var url = start
        repeat(MAX_REDIRECTS + 1) {
            hostPolicy.check(url)
            val connection = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = connectTimeoutMillis
                readTimeout = readTimeoutMillis
                instanceFollowRedirects = false
                // A generic client name: no device or user details leave the phone.
                setRequestProperty("User-Agent", "MINDROID-AI")
                if (existing > 0) setRequestProperty("Range", "bytes=$existing-")
            }
            val code = connection.responseCode
            if (code !in REDIRECTS) return connection
            val location = connection.getHeaderField("Location")
            connection.disconnect()
            url = URL(url, location ?: throw IOException("Redirect without a location"))
        }
        throw IOException("Too many redirects")
    }

    private companion object {
        const val MAX_REDIRECTS = 5
        val REDIRECTS = setOf(301, 302, 303, 307, 308)
        const val BUFFER_BYTES = 256 * 1024
        const val REPORT_EVERY_BYTES = 512L * 1024L
    }
}

/** Lower-case hex SHA-256 of the file's contents. */
fun File.sha256(): String {
    val digest = MessageDigest.getInstance("SHA-256")
    FileInputStream(this).use { input ->
        val buffer = ByteArray(256 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}
