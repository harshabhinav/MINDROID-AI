package ai.mindroid.models

import ai.mindroid.core.models.ModelAsset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

enum class DownloadPhase { Downloading, Verifying, Installing }

enum class DownloadFailure {
    /** Connection lost or server error. Partial data is kept and the download resumes. */
    Network,

    /** The file was not exactly the pinned one. It is deleted, never installed. */
    Checksum,

    /** Not enough free space on the phone. */
    Storage,
}

sealed interface DownloadState {
    data class Running(val phase: DownloadPhase, val downloadedBytes: Long, val totalBytes: Long) : DownloadState

    data class Failed(val reason: DownloadFailure) : DownloadState
}

/**
 * Downloads, verifies, installs and removes model assets under [modelsDirectory].
 *
 * An asset counts as installed only after its checksum matched and its files were moved into
 * place, signalled by a marker file. Half-finished downloads never look installed.
 */
class ModelManager(
    private val modelsDirectory: File,
    private val scope: CoroutineScope,
    private val downloader: AssetDownloader = AssetDownloader(),
) {
    private val installedIds = MutableStateFlow(scanInstalled())
    val installed: StateFlow<Set<String>> = installedIds.asStateFlow()

    private val downloadStates = MutableStateFlow<Map<String, DownloadState>>(emptyMap())
    val downloads: StateFlow<Map<String, DownloadState>> = downloadStates.asStateFlow()

    private val jobs = ConcurrentHashMap<String, Job>()

    fun isInstalled(asset: ModelAsset): Boolean = asset.id in installedIds.value

    /** Directory holding an installed asset's files, or null if it is not installed. */
    fun directoryOf(asset: ModelAsset): File? =
        File(modelsDirectory, asset.id).takeIf { File(it, COMPLETE_MARKER).exists() }

    fun download(asset: ModelAsset) {
        if (isInstalled(asset) || jobs[asset.id]?.isActive == true) return
        jobs[asset.id] = scope.launch(Dispatchers.IO) {
            val part = File(modelsDirectory, "$PARTIAL_DIR/${asset.id}.part")
            try {
                val needed = asset.sizeBytes * if (asset.archive) 3 else 1
                modelsDirectory.mkdirs()
                if (modelsDirectory.usableSpace in 1 until needed) {
                    fail(asset, DownloadFailure.Storage)
                    return@launch
                }
                running(asset, DownloadPhase.Downloading, if (part.exists()) part.length() else 0L)
                downloader.download(asset.url, part, asset.sizeBytes) { bytes ->
                    running(asset, DownloadPhase.Downloading, bytes)
                }

                running(asset, DownloadPhase.Verifying, asset.sizeBytes)
                if (part.sha256() != asset.sha256) {
                    part.delete()
                    fail(asset, DownloadFailure.Checksum)
                    return@launch
                }

                running(asset, DownloadPhase.Installing, asset.sizeBytes)
                try {
                    install(asset, part)
                } catch (error: IOException) {
                    // The download itself was good; writing it out failed (usually a full disk).
                    fail(asset, DownloadFailure.Storage)
                    return@launch
                }
                part.delete()
                downloadStates.update { it - asset.id }
                installedIds.update { it + asset.id }
            } catch (cancelled: CancellationException) {
                // The partial file stays, so a later download resumes where this one stopped.
                downloadStates.update { it - asset.id }
                throw cancelled
            } catch (error: IOException) {
                fail(asset, DownloadFailure.Network)
            }
        }
    }

    fun cancel(asset: ModelAsset) {
        jobs.remove(asset.id)?.cancel()
    }

    suspend fun delete(asset: ModelAsset) {
        cancel(asset)
        withContext(Dispatchers.IO) {
            File(modelsDirectory, asset.id).deleteRecursively()
            File(modelsDirectory, "$PARTIAL_DIR/${asset.id}.part").delete()
        }
        installedIds.update { it - asset.id }
        downloadStates.update { it - asset.id }
    }

    private fun install(asset: ModelAsset, part: File) {
        val staging = File(modelsDirectory, "$STAGING_DIR/${asset.id}")
        staging.deleteRecursively()
        if (asset.archive) {
            ArchiveExtractor.extract(part, staging, stripTopLevel = true)
        } else {
            staging.mkdirs()
            // Move rather than copy: a multi-gigabyte model must not need twice its size on disk.
            val target = File(staging, asset.fileName)
            if (!part.renameTo(target)) part.copyTo(target, overwrite = true)
        }
        File(staging, COMPLETE_MARKER).writeText(asset.sha256)
        val target = File(modelsDirectory, asset.id)
        target.deleteRecursively()
        if (!staging.renameTo(target)) {
            staging.copyRecursively(target, overwrite = true)
            staging.deleteRecursively()
        }
    }

    private fun running(asset: ModelAsset, phase: DownloadPhase, bytes: Long) {
        downloadStates.update { it + (asset.id to DownloadState.Running(phase, bytes, asset.sizeBytes)) }
    }

    private fun fail(asset: ModelAsset, reason: DownloadFailure) {
        downloadStates.update { it + (asset.id to DownloadState.Failed(reason)) }
    }

    private fun scanInstalled(): Set<String> =
        modelsDirectory.listFiles()
            ?.filter { it.isDirectory && File(it, COMPLETE_MARKER).exists() }
            ?.map { it.name }
            ?.toSet()
            .orEmpty()

    private companion object {
        const val COMPLETE_MARKER = ".installed"
        const val PARTIAL_DIR = ".partial"
        const val STAGING_DIR = ".staging"
    }
}
