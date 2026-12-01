// JNI bridge between MINDROID and llama.cpp.
//
// One Session holds a loaded model and its context. All calls except nativeCancel come from a
// single Kotlin thread. Text crosses the boundary as UTF-8 bytes in both directions: JNI's
// "modified UTF-8" strings cannot carry emoji, and a token may end in the middle of a character,
// so Kotlin decodes the byte stream incrementally.
//
// Hybrid models such as Qwen3.5 keep recurrent state that cannot be partially rewound. Instead of
// trimming the cache, each prompt is split into a stable head (everything up to the user's latest
// message) and a tail (the assistant prefix). After the head is processed its sequence state is
// saved in a slot; the next call whose head extends that one restores the state and processes only
// the new tokens. Separate slots keep chat and planning from evicting each other.
//
// Images go through mtmd (llama.cpp's multimodal library) with the model's vision projector,
// loaded on first use. An image prompt is evaluated from scratch; chat checkpoints are copies,
// so they survive it.

#include <jni.h>
#include <android/log.h>

#include <algorithm>
#include <atomic>
#include <cstdint>
#include <string>
#include <vector>

#include "ggml-backend.h"
#include "llama.h"
#include "mtmd.h"
#include "mtmd-helper.h"

namespace {

constexpr const char *kTag = "MindroidLLM";
constexpr int kSlotCount = 2;

// Must match LlamaStatus in Kotlin.
enum Status : jint {
    kDone = 0,
    kMaxTokens = 1,
    kCancelled = 2,
    kContextFull = 3,
    kTokenizeError = -1,
    kDecodeError = -2,
    kGrammarError = -3,
    kVisionUnavailable = -4,
};

struct Checkpoint {
    std::vector<llama_token> tokens;
    std::vector<uint8_t> state;
};

struct Session {
    llama_model *model = nullptr;
    llama_context *ctx = nullptr;
    const llama_vocab *vocab = nullptr;
    llama_batch_ext *batch = nullptr;
    int n_batch = 0;
    int n_ctx = 0;
    std::atomic<bool> cancel{false};
    Checkpoint slots[kSlotCount];
    mtmd_context *vision = nullptr;
};

void log_to_logcat(ggml_log_level level, const char *text, void * /*user*/) {
    int priority;
    switch (level) {
        case GGML_LOG_LEVEL_ERROR: priority = ANDROID_LOG_ERROR; break;
        case GGML_LOG_LEVEL_WARN: priority = ANDROID_LOG_WARN; break;
        case GGML_LOG_LEVEL_INFO:
        case GGML_LOG_LEVEL_CONT: priority = ANDROID_LOG_INFO; break;
        default: return;  // debug output is too chatty for logcat
    }
    __android_log_write(priority, kTag, text);
}

bool should_abort(void *data) {
    return static_cast<Session *>(data)->cancel.load(std::memory_order_relaxed);
}

std::string bytes_to_string(JNIEnv *env, jbyteArray array) {
    if (array == nullptr) return {};
    const jsize length = env->GetArrayLength(array);
    std::string out(static_cast<size_t>(length), '\0');
    if (length > 0) env->GetByteArrayRegion(array, 0, length, reinterpret_cast<jbyte *>(out.data()));
    return out;
}

bool tokenize(const llama_vocab *vocab, const std::string &text, bool add_special, std::vector<llama_token> &out) {
    out.clear();
    if (text.empty()) return true;
    const auto length = static_cast<int32_t>(text.size());
    int32_t n = llama_tokenize(vocab, text.data(), length, nullptr, 0, add_special, true);
    if (n == 0) return true;
    if (n > 0 || n == INT32_MIN) return false;
    out.resize(static_cast<size_t>(-n));
    n = llama_tokenize(vocab, text.data(), length, out.data(), static_cast<int32_t>(out.size()), add_special, true);
    if (n < 0) return false;
    out.resize(static_cast<size_t>(n));
    return true;
}

// Processes tokens at positions pos0.. in chunks of n_batch. Returns llama_process's code.
int32_t process(Session &s, const llama_token *tokens, size_t count, llama_pos pos0, bool logits_for_last) {
    for (size_t start = 0; start < count; start += static_cast<size_t>(s.n_batch)) {
        const size_t length = std::min(static_cast<size_t>(s.n_batch), count - start);
        llama_batch_ext_clear(s.batch);
        for (size_t i = 0; i < length; ++i) {
            const int32_t idx = llama_batch_ext_add_token(s.batch, 0, tokens[start + i]);
            const llama_pos pos = pos0 + static_cast<llama_pos>(start + i);
            llama_batch_ext_set_pos(s.batch, idx, &pos);
        }
        if (logits_for_last && start + length == count) {
            llama_batch_ext_set_output_logits(s.batch, static_cast<int32_t>(length - 1), true);
        }
        const int32_t rc = llama_process(s.ctx, LLAMA_PROCESS_TYPE_DECODE, s.batch);
        if (rc != 0) return rc;
    }
    return 0;
}

jint failure_for(int32_t rc) {
    if (rc == 2) return kCancelled;
    if (rc == 1) return kContextFull;
    return kDecodeError;
}

llama_sampler *make_sampler(const llama_vocab *vocab, const std::string &grammar, float temperature, uint32_t seed) {
    auto params = llama_sampler_chain_default_params();
    params.no_perf = true;
    llama_sampler *chain = llama_sampler_chain_init(params);
    if (!grammar.empty()) {
        llama_sampler *constrained = llama_sampler_init_grammar(vocab, grammar.c_str(), "root");
        if (constrained == nullptr) {
            llama_sampler_free(chain);
            return nullptr;
        }
        llama_sampler_chain_add(chain, constrained);
    }
    if (temperature <= 0.0f) {
        llama_sampler_chain_add(chain, llama_sampler_init_greedy());
    } else {
        // Qwen's recommended non-thinking settings, with a presence penalty against loops.
        llama_sampler_chain_add(chain, llama_sampler_init_top_k(20));
        llama_sampler_chain_add(chain, llama_sampler_init_penalties(llama_vocab_n_tokens(vocab), 64, 1.0f, 0.0f, 1.5f));
        llama_sampler_chain_add(chain, llama_sampler_init_top_p(0.8f, 1));
        llama_sampler_chain_add(chain, llama_sampler_init_temp(temperature));
        llama_sampler_chain_add(chain, llama_sampler_init_dist(seed));
    }
    return chain;
}

// Samples up to max_tokens after the prompt, streaming each piece to sink.onToken(byte[]).
jint generate_tokens(JNIEnv *env, Session &s, llama_pos n_cur, llama_sampler *sampler, int max_tokens, jobject sink) {
    jclass sink_class = env->GetObjectClass(sink);
    jmethodID on_token = env->GetMethodID(sink_class, "onToken", "([B)Z");
    env->DeleteLocalRef(sink_class);

    jint status = kMaxTokens;
    std::vector<char> piece(256);
    for (int i = 0; i < max_tokens; ++i) {
        if (s.cancel.load(std::memory_order_relaxed)) { status = kCancelled; break; }
        const llama_token token = llama_sampler_sample(sampler, s.ctx, -1);
        if (llama_vocab_is_eog(s.vocab, token)) { status = kDone; break; }

        int32_t n = llama_token_to_piece(s.vocab, token, piece.data(), static_cast<int32_t>(piece.size()), 0, false);
        if (n < 0) {
            piece.resize(static_cast<size_t>(-n));
            n = llama_token_to_piece(s.vocab, token, piece.data(), static_cast<int32_t>(piece.size()), 0, false);
        }
        if (n > 0) {
            jbyteArray bytes = env->NewByteArray(n);
            env->SetByteArrayRegion(bytes, 0, n, reinterpret_cast<const jbyte *>(piece.data()));
            const jboolean keep_going = env->CallBooleanMethod(sink, on_token, bytes);
            env->DeleteLocalRef(bytes);
            if (env->ExceptionCheck() || !keep_going) { status = kCancelled; break; }
        }

        if (n_cur + 1 >= s.n_ctx) { status = kContextFull; break; }
        const int32_t rc = process(s, &token, 1, n_cur, true);
        if (rc != 0) { status = failure_for(rc); break; }
        ++n_cur;
    }
    return status;
}

}  // namespace

extern "C" {

JNIEXPORT jint JNICALL
Java_ai_mindroid_llm_LlamaNative_nativeInit(JNIEnv *env, jclass, jstring native_lib_dir) {
    llama_log_set(log_to_logcat, nullptr);
    const char *dir = env->GetStringUTFChars(native_lib_dir, nullptr);
    ggml_backend_load_all_from_path(dir);
    env->ReleaseStringUTFChars(native_lib_dir, dir);
    llama_backend_init();
    return static_cast<jint>(ggml_backend_dev_count());
}

JNIEXPORT jlong JNICALL
Java_ai_mindroid_llm_LlamaNative_nativeLoad(JNIEnv *env, jclass, jstring path, jint context_size, jint threads) {
    const char *file = env->GetStringUTFChars(path, nullptr);
    llama_model_params model_params = llama_model_default_params();
    llama_model *model = llama_model_load_from_file(file, model_params);
    env->ReleaseStringUTFChars(path, file);
    if (model == nullptr) return 0;

    llama_context_params ctx_params = llama_context_default_params();
    ctx_params.n_ctx = static_cast<uint32_t>(context_size);
    ctx_params.n_batch = 512;
    ctx_params.n_ubatch = 512;
    ctx_params.n_threads = threads;
    ctx_params.n_threads_batch = threads;
    ctx_params.no_perf = true;
    llama_context *ctx = llama_init_from_model(model, ctx_params);
    if (ctx == nullptr) {
        llama_model_free(model);
        return 0;
    }

    auto *session = new Session();
    session->model = model;
    session->ctx = ctx;
    session->vocab = llama_model_get_vocab(model);
    session->batch = llama_batch_ext_init(ctx);
    session->n_batch = static_cast<int>(ctx_params.n_batch);
    session->n_ctx = static_cast<int>(llama_n_ctx(ctx));
    llama_set_abort_callback(ctx, should_abort, session);
    return reinterpret_cast<jlong>(session);
}

JNIEXPORT void JNICALL
Java_ai_mindroid_llm_LlamaNative_nativeFree(JNIEnv *, jclass, jlong handle) {
    auto *s = reinterpret_cast<Session *>(handle);
    if (s == nullptr) return;
    if (s->vision != nullptr) mtmd_free(s->vision);
    if (s->batch != nullptr) llama_batch_ext_free(s->batch);
    if (s->ctx != nullptr) llama_free(s->ctx);
    if (s->model != nullptr) llama_model_free(s->model);
    delete s;
}

JNIEXPORT jstring JNICALL
Java_ai_mindroid_llm_LlamaNative_nativeDescribe(JNIEnv *env, jclass, jlong handle) {
    auto *s = reinterpret_cast<Session *>(handle);
    char desc[256] = {0};
    llama_model_desc(s->model, desc, sizeof(desc));
    std::string out = std::string(desc) + " | ctx " + std::to_string(s->n_ctx) +
                      " | params " + std::to_string(llama_model_n_params(s->model));
    return env->NewStringUTF(out.c_str());
}

JNIEXPORT jint JNICALL
Java_ai_mindroid_llm_LlamaNative_nativeCountTokens(JNIEnv *env, jclass, jlong handle, jbyteArray text) {
    auto *s = reinterpret_cast<Session *>(handle);
    std::vector<llama_token> tokens;
    if (!tokenize(s->vocab, bytes_to_string(env, text), false, tokens)) return -1;
    return static_cast<jint>(tokens.size());
}

JNIEXPORT void JNICALL
Java_ai_mindroid_llm_LlamaNative_nativeCancel(JNIEnv *, jclass, jlong handle) {
    auto *s = reinterpret_cast<Session *>(handle);
    if (s != nullptr) s->cancel.store(true, std::memory_order_relaxed);
}

JNIEXPORT jint JNICALL
Java_ai_mindroid_llm_LlamaNative_nativeGenerate(
        JNIEnv *env, jclass, jlong handle, jint slot, jbyteArray head_bytes, jbyteArray tail_bytes,
        jbyteArray grammar_bytes, jint max_tokens, jfloat temperature, jint seed, jobject sink) {
    auto &s = *reinterpret_cast<Session *>(handle);
    s.cancel.store(false, std::memory_order_relaxed);
    if (slot < 0 || slot >= kSlotCount) return kDecodeError;

    std::vector<llama_token> head;
    std::vector<llama_token> tail;
    if (!tokenize(s.vocab, bytes_to_string(env, head_bytes), true, head) ||
        !tokenize(s.vocab, bytes_to_string(env, tail_bytes), false, tail) || tail.empty()) {
        return kTokenizeError;
    }
    if (head.size() + tail.size() + 1 >= static_cast<size_t>(s.n_ctx)) return kContextFull;

    // Resume from this slot's checkpoint when the new head extends it; otherwise start over.
    Checkpoint &checkpoint = s.slots[slot];
    llama_memory_t memory = llama_get_memory(s.ctx);
    llama_memory_clear(memory, true);
    size_t n_past = 0;
    if (!checkpoint.tokens.empty() && checkpoint.tokens.size() <= head.size() &&
        std::equal(checkpoint.tokens.begin(), checkpoint.tokens.end(), head.begin())) {
        if (llama_state_seq_set_data(s.ctx, checkpoint.state.data(), checkpoint.state.size(), 0) > 0) {
            n_past = checkpoint.tokens.size();
        } else {
            llama_memory_clear(memory, true);
        }
    }

    if (n_past < head.size()) {
        const int32_t rc = process(s, head.data() + n_past, head.size() - n_past, static_cast<llama_pos>(n_past), false);
        if (rc != 0) {
            checkpoint.tokens.clear();
            checkpoint.state.clear();
            return failure_for(rc);
        }
        const size_t size = llama_state_seq_get_size(s.ctx, 0);
        checkpoint.state.resize(size);
        if (llama_state_seq_get_data(s.ctx, checkpoint.state.data(), size, 0) == size) {
            checkpoint.tokens = head;
        } else {
            checkpoint.tokens.clear();
            checkpoint.state.clear();
        }
    }

    llama_pos n_cur = static_cast<llama_pos>(head.size());
    int32_t rc = process(s, tail.data(), tail.size(), n_cur, true);
    if (rc != 0) return failure_for(rc);
    n_cur += static_cast<llama_pos>(tail.size());

    llama_sampler *sampler = make_sampler(s.vocab, bytes_to_string(env, grammar_bytes), temperature, static_cast<uint32_t>(seed));
    if (sampler == nullptr) return kGrammarError;
    const jint status = generate_tokens(env, s, n_cur, sampler, max_tokens, sink);
    llama_sampler_free(sampler);
    return status;
}

JNIEXPORT jboolean JNICALL
Java_ai_mindroid_llm_LlamaNative_nativeLoadVision(JNIEnv *env, jclass, jlong handle, jstring path, jint threads, jint max_image_tokens) {
    auto &s = *reinterpret_cast<Session *>(handle);
    if (s.vision != nullptr) return JNI_TRUE;
    mtmd_context_params params = mtmd_context_params_default();
    params.use_gpu = false;
    params.n_threads = threads;
    params.print_timings = false;
    params.warmup = false;
    // Image tokens bound the CPU time spent encoding a screenshot.
    params.image_max_tokens = max_image_tokens;
    const char *file = env->GetStringUTFChars(path, nullptr);
    s.vision = mtmd_init_from_file(file, s.model, params);
    env->ReleaseStringUTFChars(path, file);
    return s.vision != nullptr && mtmd_support_vision(s.vision) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jint JNICALL
Java_ai_mindroid_llm_LlamaNative_nativeGenerateVision(
        JNIEnv *env, jclass, jlong handle, jbyteArray prompt_bytes, jbyteArray rgb, jint width, jint height,
        jint max_tokens, jfloat temperature, jint seed, jobject sink) {
    auto &s = *reinterpret_cast<Session *>(handle);
    s.cancel.store(false, std::memory_order_relaxed);
    if (s.vision == nullptr) return kVisionUnavailable;

    const std::string prompt = bytes_to_string(env, prompt_bytes);
    const std::string pixels = bytes_to_string(env, rgb);
    if (width <= 0 || height <= 0 || pixels.size() != static_cast<size_t>(width) * static_cast<size_t>(height) * 3) {
        return kTokenizeError;
    }
    mtmd_bitmap *bitmap = mtmd_bitmap_init(static_cast<uint32_t>(width), static_cast<uint32_t>(height),
                                           reinterpret_cast<const unsigned char *>(pixels.data()));
    mtmd_input_text text{prompt.c_str(), prompt.size(), true, true};
    mtmd_input_chunks *chunks = mtmd_input_chunks_init();
    const mtmd_bitmap *bitmaps[] = {bitmap};
    int32_t rc = mtmd_tokenize(s.vision, chunks, &text, bitmaps, 1);
    mtmd_bitmap_free(bitmap);
    if (rc != 0) {
        mtmd_input_chunks_free(chunks);
        return kTokenizeError;
    }
    if (mtmd_helper_get_n_pos(chunks) + 1 >= s.n_ctx) {
        mtmd_input_chunks_free(chunks);
        return kContextFull;
    }

    llama_memory_clear(llama_get_memory(s.ctx), true);
    llama_pos n_past = 0;
    rc = mtmd_helper_eval_chunks(s.vision, s.ctx, chunks, 0, 0, s.n_batch, true, &n_past);
    mtmd_input_chunks_free(chunks);
    if (rc != 0) return s.cancel.load() ? kCancelled : kDecodeError;

    llama_sampler *sampler = make_sampler(s.vocab, std::string(), temperature, static_cast<uint32_t>(seed));
    const jint status = generate_tokens(env, s, n_past, sampler, max_tokens, sink);
    llama_sampler_free(sampler);
    return status;
}

JNIEXPORT void JNICALL
Java_ai_mindroid_llm_LlamaNative_nativeSetThreads(JNIEnv *, jclass, jlong handle, jint threads) {
    auto *s = reinterpret_cast<Session *>(handle);
    llama_set_n_threads(s->ctx, threads, threads);
}

}  // extern "C"
