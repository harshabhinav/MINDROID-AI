package ai.mindroid.llm

import ai.mindroid.core.ai.ScreenImage
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LlamaException(val status: Int) : Exception("llama.cpp generation failed with status $status")

/** One generation. [slot] 0 is for chat, 1 for planning; each keeps its own prompt checkpoint. */
data class GenerationRequest(
    val prompt: Prompt,
    val slot: Int = 0,
    val maxTokens: Int = 768,
    /** 0 picks the most likely token every time (used with grammars). */
    val temperature: Float = 0.7f,
    /** GBNF grammar the output must match, or null for free text. */
    val grammar: String? = null,
    val seed: Int = -1,
)

/**
 * A loaded model and its context. Every native call runs on [thread], one at a time; only
 * cancellation crosses threads.
 */
class LlamaModel internal constructor(
    private val handle: Long,
    val contextSize: Int,
    private val thread: CoroutineDispatcher,
    threads: Int,
) {
    /** CPU threads currently in use. */
    var threads: Int = threads
        private set

    @Volatile
    private var freed = false

    /** True once the vision projector is loaded. */
    var hasVision: Boolean = false
        private set

    /** Adjusts the CPU threads, e.g. fewer when the phone is warm. */
    suspend fun setThreads(count: Int) = withContext(thread) {
        if (!freed && count != threads) {
            LlamaNative.nativeSetThreads(handle, count)
            threads = count
        }
    }

    suspend fun description(): String = withContext(thread) { LlamaNative.nativeDescribe(handle) }

    suspend fun countTokens(text: String): Int =
        withContext(thread) { LlamaNative.nativeCountTokens(handle, text.encodeToByteArray()) }

    /** Loads the vision projector once; later calls return the cached result. */
    suspend fun loadVision(path: String, threads: Int, maxImageTokens: Int): Boolean = withContext(thread) {
        check(!freed) { "Model already released" }
        if (!hasVision) hasVision = LlamaNative.nativeLoadVision(handle, path, threads, maxImageTokens)
        hasVision
    }

    /** Streams generated text. Cancelling the collector stops generation, even mid-prompt. */
    fun generate(request: GenerationRequest): Flow<String> = stream { sink ->
        LlamaNative.nativeGenerate(
            handle = handle,
            slot = request.slot,
            head = request.prompt.head.encodeToByteArray(),
            tail = request.prompt.tail.encodeToByteArray(),
            grammar = request.grammar?.encodeToByteArray(),
            maxTokens = request.maxTokens,
            temperature = request.temperature,
            seed = request.seed,
            sink = sink,
        )
    }

    /** Streams a reply to [prompt], which contains the image marker where [image] belongs. */
    fun generateWithImage(prompt: String, image: ScreenImage, maxTokens: Int, temperature: Float = 0.7f): Flow<String> =
        stream { sink ->
            LlamaNative.nativeGenerateVision(
                handle, prompt.encodeToByteArray(), image.rgb, image.width, image.height, maxTokens, temperature, -1, sink,
            )
        }

    private fun stream(call: (TokenSink) -> Int): Flow<String> = channelFlow {
        val decoder = Utf8Stream()
        val status = coroutineScope {
            // Prompt and image processing can take seconds and produce no tokens to refuse, so
            // cancellation is also signalled to the native abort flag directly.
            val watcher = launch {
                try {
                    awaitCancellation()
                } finally {
                    LlamaNative.nativeCancel(handle)
                }
            }
            val result = withContext(thread) {
                check(!freed) { "Model already released" }
                call(sinkFor(decoder))
            }
            watcher.cancel()
            result
        }
        val rest = decoder.finish()
        if (rest.isNotEmpty()) send(rest)
        if (status < 0) throw LlamaException(status)
    }

    private fun ProducerScope<String>.sinkFor(decoder: Utf8Stream) = TokenSink { bytes ->
        val text = decoder.push(bytes)
        if (text.isNotEmpty()) trySendBlocking(text)
        isActive
    }

    /** Frees native memory. Waits for any generation in progress to end. */
    suspend fun release() = withContext(thread) {
        if (!freed) {
            freed = true
            hasVision = false
            LlamaNative.nativeFree(handle)
        }
    }
}
