package ai.mindroid.models

import ai.mindroid.core.models.AssetKind
import ai.mindroid.core.models.ModelAsset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.file.Files
import java.security.MessageDigest
import java.util.Collections
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.concurrent.thread

class ModelManagerTest {

    private val workDir: File = Files.createTempDirectory("models").toFile()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** The test server is plain HTTP on localhost, which the real policy refuses. */
    private val localDownloader = AssetDownloader(hostPolicy = HostPolicy.LoopbackForTests)

    @After
    fun tearDown() {
        scope.cancel()
        workDir.deleteRecursively()
    }

    private fun zipOf(vararg files: Pair<String, String>): ByteArray {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            files.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray())
                zip.closeEntry()
            }
        }
        return bytes.toByteArray()
    }

    private fun ByteArray.sha256(): String =
        MessageDigest.getInstance("SHA-256").digest(this).joinToString("") { "%02x".format(it) }

    private fun asset(server: TinyHttpServer, body: ByteArray, sha: String = body.sha256(), archive: Boolean = true) =
        ModelAsset("test-model", "Test", AssetKind.Speech, server.url, body.size.toLong(), sha, archive, "Apache 2.0")

    @Test
    fun `downloads, verifies and installs an archive without its top folder`() = runBlocking {
        val body = zipOf("vosk-model/am/final.mdl" to "acoustic", "vosk-model/conf/model.conf" to "config")
        TinyHttpServer(body).use { server ->
            val manager = ModelManager(workDir, scope, localDownloader)
            val asset = asset(server, body)
            manager.download(asset)
            withTimeout(10_000) { manager.installed.first { asset.id in it } }

            val dir = manager.directoryOf(asset)!!
            assertEquals("acoustic", File(dir, "am/final.mdl").readText())
            assertEquals("config", File(dir, "conf/model.conf").readText())
            assertFalse(File(dir, "vosk-model").exists())
            // A fresh manager finds it after a restart.
            assertTrue(ModelManager(workDir, scope, localDownloader).isInstalled(asset))
        }
    }

    @Test
    fun `a file with the wrong checksum is rejected and never installed`() = runBlocking {
        val body = zipOf("m/file" to "data")
        TinyHttpServer(body).use { server ->
            val manager = ModelManager(workDir, scope, localDownloader)
            val asset = asset(server, body, sha = "0".repeat(64))
            manager.download(asset)
            val state = withTimeout(10_000) { manager.downloads.first { it[asset.id] is DownloadState.Failed }[asset.id] }

            assertEquals(DownloadState.Failed(DownloadFailure.Checksum), state)
            assertNull(manager.directoryOf(asset))
            assertFalse(manager.isInstalled(asset))
        }
    }

    @Test
    fun `an interrupted download resumes with a range request`() = runBlocking {
        val body = ByteArray(300_000) { (it % 251).toByte() }
        TinyHttpServer(body).use { server ->
            val asset = asset(server, body, archive = false)
            File(workDir, ".partial").mkdirs()
            File(workDir, ".partial/${asset.id}.part").writeBytes(body.copyOfRange(0, 120_000))

            val manager = ModelManager(workDir, scope, localDownloader)
            manager.download(asset)
            withTimeout(10_000) { manager.installed.first { asset.id in it } }

            assertEquals(listOf<String?>("bytes=120000-"), server.rangeHeaders)
            val installed = File(manager.directoryOf(asset), "model.bin")
            assertTrue(installed.readBytes().contentEquals(body))
        }
    }

    @Test
    fun `deleting removes the files and the installed state`() = runBlocking {
        val body = zipOf("m/a" to "1")
        TinyHttpServer(body).use { server ->
            val manager = ModelManager(workDir, scope, localDownloader)
            val asset = asset(server, body)
            manager.download(asset)
            withTimeout(10_000) { manager.installed.first { asset.id in it } }
            manager.delete(asset)

            assertFalse(manager.isInstalled(asset))
            assertFalse(File(workDir, asset.id).exists())
        }
    }

    @Test
    fun `cancelling keeps the partial file and the next download resumes from it`() = runBlocking {
        val body = ByteArray(2_000_000) { (it % 241).toByte() }
        TinyHttpServer(body, chunkDelayMillis = 15).use { server ->
            val manager = ModelManager(workDir, scope, localDownloader)
            val asset = asset(server, body, archive = false)
            manager.download(asset)
            withTimeout(10_000) {
                manager.downloads.first { (it[asset.id] as? DownloadState.Running)?.downloadedBytes ?: 0L > 0L }
            }
            manager.cancel(asset)
            withTimeout(10_000) { manager.downloads.first { asset.id !in it } }

            val part = File(workDir, ".partial/${asset.id}.part")
            assertTrue(part.length() in 1 until body.size)
            assertFalse(manager.isInstalled(asset))

            manager.download(asset)
            withTimeout(20_000) { manager.installed.first { asset.id in it } }
            assertTrue(server.rangeHeaders.last()!!.removePrefix("bytes=").substringBefore('-').toLong() > 0L)
            assertTrue(File(manager.directoryOf(asset), "model.bin").readBytes().contentEquals(body))
        }
    }

    @Test
    fun `a failure while installing is reported as storage, not network`() = runBlocking {
        val body = ByteArray(10_000) { it.toByte() }
        TinyHttpServer(body).use { server ->
            // A plain file where the staging folder belongs makes every write under it fail.
            File(workDir, ".staging").apply { parentFile!!.mkdirs(); writeText("in the way") }
            val manager = ModelManager(workDir, scope, localDownloader)
            val asset = asset(server, body, archive = false)
            manager.download(asset)
            val state = withTimeout(10_000) { manager.downloads.first { it[asset.id] is DownloadState.Failed }[asset.id] }

            assertEquals(DownloadState.Failed(DownloadFailure.Storage), state)
            assertFalse(manager.isInstalled(asset))
        }
    }

    @Test
    fun `the real policy refuses anything but HTTPS from the model hosts`() {
        val policy = HostPolicy.Default
        listOf(
            "https://huggingface.co/unsloth/x/resolve/abc/model.gguf",
            "https://cas-bridge.xethub.hf.co/xet-bridge-us/file",
            "https://cdn-lfs.hf.co/repos/x",
            "https://alphacephei.com/vosk/models/m.zip",
        ).forEach { policy.check(java.net.URL(it)) }
        listOf(
            "http://huggingface.co/model.gguf",
            "https://huggingface.co.evil.example/model.gguf",
            "https://evilhuggingface.co/model.gguf",
            "https://example.com/model.gguf",
            "http://127.0.0.1/model.bin",
        ).forEach { url ->
            try {
                policy.check(java.net.URL(url))
                throw AssertionError("Should have refused $url")
            } catch (expected: BlockedHostException) {
                // refused, as it should be
            }
        }
    }

    @Test
    fun `a blocked download never reaches the server`() = runBlocking {
        val body = zipOf("m/a" to "1")
        TinyHttpServer(body).use { server ->
            // The default policy: plain HTTP to localhost is not a model host.
            val manager = ModelManager(workDir, scope)
            val asset = asset(server, body)
            manager.download(asset)
            val state = withTimeout(10_000) { manager.downloads.first { it[asset.id] is DownloadState.Failed }[asset.id] }
            assertEquals(DownloadState.Failed(DownloadFailure.Network), state)
            assertTrue(server.rangeHeaders.isEmpty())
        }
    }

    @Test
    fun `redirects are followed and checked hop by hop`() = runBlocking {
        val body = ByteArray(5_000) { it.toByte() }
        TinyHttpServer(body, redirectFirst = true).use { server ->
            val manager = ModelManager(workDir, scope, localDownloader)
            val asset = asset(server, body, archive = false)
            manager.download(asset)
            withTimeout(10_000) { manager.installed.first { asset.id in it } }
            assertEquals(2, server.rangeHeaders.size)
        }
    }

    @Test(expected = IOException::class)
    fun `archive entries that escape the destination are blocked`() {
        val zip = File(workDir, "evil.zip").apply { writeBytes(zipOf("root/../../evil.txt" to "x")) }
        ArchiveExtractor.extract(zip, File(workDir, "out"), stripTopLevel = true)
    }
}

/**
 * Minimal HTTP/1.1 file server on localhost that honours "Range: bytes=N-". With [chunkDelayMillis]
 * it sends 64 KB at a time with a pause between, so a download can be caught mid-way.
 */
private class TinyHttpServer(
    private val body: ByteArray,
    private val chunkDelayMillis: Long = 0,
    /** Answers the first request with a redirect to the same file. */
    private val redirectFirst: Boolean = false,
) : Closeable {
    private val server = ServerSocket(0, 50, InetAddress.getLoopbackAddress())
    val url = "http://127.0.0.1:${server.localPort}/model.bin"
    val rangeHeaders: MutableList<String?> = Collections.synchronizedList(mutableListOf())

    init {
        thread(isDaemon = true) {
            while (!server.isClosed) {
                val socket = try {
                    server.accept()
                } catch (closed: IOException) {
                    break
                }
                socket.use { client ->
                    val reader = client.getInputStream().bufferedReader()
                    reader.readLine() ?: return@use
                    var range: String? = null
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                        if (line.startsWith("Range:", ignoreCase = true)) range = line.substringAfter(':').trim()
                    }
                    rangeHeaders += range
                    if (redirectFirst && rangeHeaders.size == 1) {
                        client.getOutputStream().apply {
                            write("HTTP/1.1 302 Found\r\nLocation: /moved/model.bin\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                            flush()
                        }
                        return@use
                    }
                    val start = range?.removePrefix("bytes=")?.substringBefore('-')?.toInt() ?: 0
                    val slice = body.copyOfRange(start, body.size)
                    val status = if (start > 0) "206 Partial Content" else "200 OK"
                    try {
                        client.getOutputStream().apply {
                            write("HTTP/1.1 $status\r\nContent-Length: ${slice.size}\r\nConnection: close\r\n\r\n".toByteArray())
                            if (chunkDelayMillis == 0L) {
                                write(slice)
                            } else {
                                for (offset in slice.indices step CHUNK_BYTES) {
                                    write(slice, offset, minOf(CHUNK_BYTES, slice.size - offset))
                                    flush()
                                    Thread.sleep(chunkDelayMillis)
                                }
                            }
                            flush()
                        }
                    } catch (hungUp: IOException) {
                        // The client cancelled mid-transfer; keep serving the next request.
                    }
                }
            }
        }
    }

    override fun close() = server.close()

    private companion object {
        const val CHUNK_BYTES = 64 * 1024
    }
}
