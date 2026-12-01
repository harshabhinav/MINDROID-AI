package ai.mindroid.llm

/** Receives each generated token as raw UTF-8 bytes. Return false to stop generating. */
fun interface TokenSink {
    fun onToken(bytes: ByteArray): Boolean
}

/** Result codes of [LlamaNative.nativeGenerate]; they mirror the Status enum in mindroid_llm.cpp. */
internal object LlamaStatus {
    const val DONE = 0
    const val MAX_TOKENS = 1
    const val CANCELLED = 2
    const val CONTEXT_FULL = 3
    const val TOKENIZE_ERROR = -1
    const val DECODE_ERROR = -2
    const val GRAMMAR_ERROR = -3
    const val VISION_UNAVAILABLE = -4
}

/** JNI entry points of libmindroid_llm.so. Only [nativeCancel] may be called off the model thread. */
internal object LlamaNative {
    init {
        System.loadLibrary("mindroid_llm")
    }

    /** Loads ggml's CPU backend variants from [nativeLibDir]. Returns the number of compute devices. */
    @JvmStatic external fun nativeInit(nativeLibDir: String): Int

    /** Returns a session handle, or 0 if the model or its context could not be created. */
    @JvmStatic external fun nativeLoad(path: String, contextSize: Int, threads: Int): Long

    @JvmStatic external fun nativeFree(handle: Long)

    @JvmStatic external fun nativeDescribe(handle: Long): String

    /** Number of tokens in [text] (UTF-8), or -1 if it cannot be tokenized. */
    @JvmStatic external fun nativeCountTokens(handle: Long, text: ByteArray): Int

    @JvmStatic external fun nativeCancel(handle: Long)

    /** Changes the CPU threads used from the next call on. */
    @JvmStatic external fun nativeSetThreads(handle: Long, threads: Int)

    /** Loads the vision projector (mmproj) for this model. */
    @JvmStatic external fun nativeLoadVision(handle: Long, path: String, threads: Int, maxImageTokens: Int): Boolean

    /** Generates from a full prompt containing the image marker, with one RGB image. */
    @JvmStatic external fun nativeGenerateVision(
        handle: Long,
        prompt: ByteArray,
        rgb: ByteArray,
        width: Int,
        height: Int,
        maxTokens: Int,
        temperature: Float,
        seed: Int,
        sink: TokenSink,
    ): Int

    @JvmStatic external fun nativeGenerate(
        handle: Long,
        slot: Int,
        head: ByteArray,
        tail: ByteArray,
        grammar: ByteArray?,
        maxTokens: Int,
        temperature: Float,
        seed: Int,
        sink: TokenSink,
    ): Int
}
