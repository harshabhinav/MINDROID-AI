package ai.mindroid.app

import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

/**
 * MINDROID's offline promise, checked on every build: only :model-manager (pinned model
 * downloads, behind HostPolicy) may use networking APIs. Conversations, screens, voice and
 * actions have no code path to the internet.
 */
class NetworkIsolationTest {

    private val projectRoot = generateSequence(File("").absoluteFile) { it.parentFile }
        .first { File(it, "settings.gradle.kts").isFile }

    private val networkApis = listOf(
        Regex("""^\s*import\s+java\.net\."""),
        Regex("""^\s*import\s+javax\.net\."""),
        Regex("""^\s*import\s+okhttp3\."""),
        Regex("""^\s*import\s+retrofit2\."""),
        Regex("""^\s*import\s+io\.ktor\."""),
        Regex("""^\s*import\s+android\.webkit\."""),
        Regex("""^\s*import\s+android\.net\.http\."""),
        Regex("""\bURLConnection\b|\bDatagramSocket\b|\bjava\.net\.Socket\b"""),
    )

    @Test
    fun `only the model downloader can reach the network`() {
        val sources = projectRoot.listFiles().orEmpty()
            .filter { File(it, "build.gradle.kts").isFile && it.name != "model-manager" }
            .flatMap { module -> File(module, "src/main").walkTopDown().filter { it.extension == "kt" }.toList() }
        assertTrue("Expected to scan the app's sources", sources.size > 50)

        val offenders = sources.flatMap { file ->
            file.readLines().mapIndexedNotNull { index, line ->
                if (networkApis.any { it.containsMatchIn(line) }) "${file.relativeTo(projectRoot)}:${index + 1}: ${line.trim()}" else null
            }
        }
        if (offenders.isNotEmpty()) fail("Network code outside :model-manager:\n" + offenders.joinToString("\n"))
    }

    @Test
    fun `the model downloader goes through the host policy`() {
        val downloader = File(projectRoot, "model-manager/src/main/kotlin/ai/mindroid/models/AssetDownloader.kt").readText()
        assertTrue(downloader.contains("hostPolicy.check(url)"))
        assertTrue(downloader.contains("instanceFollowRedirects = false"))
    }
}
