# MINDROID AI: Development progress

Legend: ✅ done and verified · 🟡 done, verification pending · ⬜ planned

| Phase | Scope | Status |
|---|---|---|
| 1. Foundation | Toolchain, project, design system, navigation, home screen, 3D orb | ✅ built and unit-tested · 🟡 on-device check pending |
| 2. UI/UX completion | Conversation UI, Activity, Model manager UI, full Settings, Privacy dashboard, light theme toggle, shared-element transitions | ✅ built and unit-tested · 🟡 on-device check pending |
| 3. Voice | Offline STT (Vosk), TTS, sound-reactive listening driven by the real microphone | ✅ built and unit-tested · 🟡 on-device check pending (needs the phone's microphone) |
| 4. Local LLM | llama.cpp JNI, model manager, constrained JSON planning, action registry | ✅ built and unit-tested · ✅ **user confirmed the model works on a Redmi Note 13 5G** (2026-12-01) · 🟡 commands not yet confirmed |
| 5. Vision | Accessibility-tree parsing, VLM screen understanding (OCR by the model itself) | ✅ built and unit-tested · 🟡 on-device check pending |
| 6. Android control | Accessibility service: read, click, scroll, type, verify | ✅ built and unit-tested · 🟡 on-device check pending |
| 7. Agentic AI | Multi-step execution UI, recovery, safety confirmations, activity log | ✅ built and unit-tested · 🟡 on-device check pending |
| 8. Floating assistant | Overlay orb, mini panel, cross-app use | ✅ built and unit-tested · 🟡 on-device check pending |
| 9. Optimisation | Memory, battery, thermal, offline verification, security review | ✅ built and verified on PC · 🟡 speed-test numbers from the phones pending |
| 10. Release | Signed APK, physical-device test pass, README and docs | ✅ prepared (RC, signing setup, docs, problem reports) · 🟡 **device test pass, then the signed 1.0.0 APK** |

---

## Phase 1: Foundation

### Implemented
- **Project:** three modules (`:app`, `:core`, `:design-system`), a version catalog, and AGP 9 with built-in Kotlin.
- **Design system:** colour roles (dark and light), Sora/Manrope type scale, spacing and radii,
  and Material 3 mapping. It also covers:
  - glass surfaces with a lit top edge;
  - spring press feedback (a `Modifier.Node`);
  - buttons, chips, status pill, prompt field (state-based `TextField`), floating navigation bar, and empty state;
  - an original 25-icon stroke set and the logo mark and wordmark.
- **Motion system:**
  - `MotionClock`, a shared clock throttled to 30 or 60 fps that stops when unused;
  - reduced-motion support that follows the system "Remove animations" setting;
  - staggered entrances, a word-by-word headline reveal, scroll-triggered reveals with 3D tilt, and a fade-through between tabs.
- **AI orb:** seven states with spring-physics transitions.
  - The body is an AGSL shader with a Canvas fallback.
  - Rings and particles are 3D-projected and depth-sorted around the sphere.
  - Effects: sound-reactive waves, scan ripples, progress ring, completion pulse, and a gentle error shake.
  - Interaction: tap, long-press, touch glow, squash, haptics, and accessibility actions.
- **Navigation:** type-safe Navigation Compose with four tabs and per-tab state saving, plus predictive back through the system.
- **Home:** logo, greeting with a localised date, and the real local-AI status. Below that are the orb, the state and voice indicators, an animated headline, and time-of-day suggestions. Then come the prompt bar, an honest notice when a capability is missing, and four quick actions.
- **Assistant controls:** a long-press sheet that shows the real status of each capability.
- **Models tab:** a live device profile (RAM, storage, chipset, Android) and the derived AI tier.
- **Activity tab:** a truthful empty log.
- **Settings:** version, plus the network-permission status read from the installed package.
- **Orb state lab** (debug builds only).
- **Privacy:** no permissions; backup and device transfer are excluded.
- **Launcher icon:** adaptive, with a themed monochrome layer.

### Visual identity change: OBSIDIAN × TITANIUM × ARCTIC CYAN
Requested mid-phase and applied without changing architecture, modules or behaviour:
- Theme roles were replaced: `primary`, `neon` and `lavender` became `accent`, `titanium`, `platinum`, `steel`, `surface` and `surfaceElevated`. Every old use therefore failed to compile until it was converted.
- The orb was rebuilt as a titanium-coated glass shell with inner glass layers, a cyan energy
  core, polished metal rings with a moving sheen, and subtle platinum dust. All seven states and
  all interactions are unchanged.
- The ambient light, logo mark, launcher icon, buttons (brushed titanium), navigation (cyan
  status light), chips, prompt field and every screen were converted, in both the dark and light themes.
- The colour audit found 0 purple-family colour literals among 79 in source and resources.

### Verified
- `assembleDebug` succeeds with no warnings, producing `app-debug.apk` (34 MB unshrunk debug build).
- **24 unit tests pass:**
  - `DeviceTierTest` (4): tier thresholds and boundaries;
  - `OrbAnimatorTest` (9): snapping, settling, pulse, gentle shake, reduced motion, pause clamp, audio envelope, press;
  - `HomeStateTest` (4): dayparts, suggestion rotation;
  - `HomeViewModelTest` (7): honest "no model" handling, error-pulse timing, notices, templates.
- Rendered and reviewed every orb state (shader and Canvas fallback), the design-system sheets
  (dark and light), and the Home, Models, Activity and Settings screens. Rendering used the
  Android CLI's Compose preview renderer.

### Still to verify on a physical phone
- AGSL shader performance and frame pacing on the target GPU (Mali-G57). Battery draw of the idle orb at 30 fps.
- Variable-font weights. The preview renderer draws every weight as Regular; Android applies
  the `wght` axis from API 26, but this needs to be seen on device.
- Edge-to-edge insets, keyboard (IME) behaviour with the prompt field, predictive back, and the bottom sheet.
- TalkBack pass over the orb, the navigation bar and the notices.

### Known limitations (by design for Phase 1)
- No conversation or inference yet. Submitting a prompt explains that a local model is needed (Phase 4).
- No voice yet. Tapping the orb or the microphone explains that a speech model is needed (Phase 3).
- The light theme is implemented in the design system but is not yet selectable (Phase 2 settings).
- Quick actions fill the prompt with a template. They execute once the agent exists (Phase 7).

---

## Phase 2: UI/UX completion

### Implemented
- **New `:local-storage` module:**
  - Room database for conversations and messages (Room 2.8.5 via KSP 2.3.14);
  - DataStore settings for theme, motion and history;
  - live storage measurement.
- **Shared domain types in `:core`:** the conversation and settings repository interfaces, the `ChatEngine` interface, and the model catalogue with exact GGUF sizes and fit logic per device tier.
- **Conversation screen:**
  - messages stream in from the `ChatEngine` and are saved in small batches;
  - stop, regenerate, copy, selectable text and timestamps;
  - delete with confirmation.
  - Until a model is installed, `NoModelChatEngine` answers with an honest "no language model" card that offers View models and Try again. It never invents a reply.
- **Home:** sending a prompt now opens a conversation. Recent conversations appear under the quick actions, and the orb stops requesting frames when it's scrolled out of view.
- **Conversation history screen:** delete a single conversation or all of them, both confirmed first.
- **History off:** new conversations are temporary. They're deleted when closed, and any left over are purged at startup.
- **Settings:**
  - theme switch (System, Dark or Light), which also styles the system bars;
  - reduce-motion override;
  - the history switch;
  - honest "Not available yet" rows for voice, screen understanding and the floating assistant;
  - About.
- **Privacy dashboard:** live figures for the internet permission, the app's own network bytes since boot (from TrafficStats), storage by category, conversation counts and each permission's real state. Controls cover history, delete all conversations, clear all local data and Manage in Android settings.
- **Model catalogue:** Qwen3.5 0.8B, 2B and 4B, and Gemma 4 E2B, with sizes, capabilities and licences, plus a fit badge computed from this phone's tier. Downloads arrive in Phase 4.
- **Shared-element transition** from the Home orb into the conversation header, and slide transitions for every pushed screen.

### Verified
- `assembleDebug` succeeds with no warnings. **37 unit tests pass**:
  - Phase 1 tests: 24;
  - `ConversationViewModelTest` (7): honest no-model reply, streaming, stop keeps partial text, send, regenerate replaces, history-off cleanup on close, saved conversations survive;
  - `HomeViewModelTest`, updated (9): conversations start from Home, history off makes them temporary, recent list;
  - `ModelCatalogTest` (4).
- Rendered and reviewed the Conversation, History, Settings, Privacy, Models and light-theme Home screens.
- Not yet unit-tested: the Room DAO queries and the DataStore mapping. Both need an instrumented test on a device; they're queued for the device test pass.

## Phase 3: Voice

### Implemented
- **New `:model-manager` module** (downloads any `ModelAsset`; Phase 4 reuses it for language models):
  - HTTPS download with resume (HTTP `Range`) after an interruption or a cancel;
  - the size and a **pinned SHA-256** are checked before anything is installed, and a mismatch is discarded;
  - zip extraction into a staging folder, with zip-slip protection, then an atomic rename;
  - marker files (`.installed`, `.partial`, `.staging`) so a half-finished install is never treated as ready;
  - honest failure reasons: network, checksum, storage;
  - a generic `User-Agent: MINDROID-AI`, with no device or user details.
- **New `:voice-engine` module:**
  - `VoskSpeechRecognizer`: 16 kHz mono `AudioRecord` in 100 ms chunks, streaming partial results, the final utterance, and a live microphone level (dBFS mapped to 0..1) that drives the orb. It stops after 6 s of silence or 15 s in total. The loaded model is cached between uses;
  - `AndroidSpeechOutput`: the phone's own text-to-speech, preferring voices that don't need the network.
- **Speech models** (Vosk small models, Apache 2.0), each downloaded only when the user taps Download:
  - English (US): 41 MB;
  - English (India): 38 MB;
  - Hindi: 44 MB.
- **Home:** tap the orb to speak. The orb enters Listening and pulses with the real microphone level, and the words appear as they're heard. The final utterance starts a conversation.
  - Honest notices cover: no speech model (with Get offline voice), microphone permission denied (with Open settings), microphone busy, and a speech model that failed to load (with View models).
- **Conversation:**
  - dictation from the composer mic, with the header orb listening and the transcript shown live; the final words are sent;
  - optional spoken replies: only complete replies, never failed ones;
  - speech stops when the screen closes;
  - a voice failure shows one line with the way out, until the user tries again.
- **Models screen, Offline voice section:**
  - download with a live progress bar and size;
  - Verifying and Installing steps;
  - cancel, which keeps the partial file for resume;
  - Try again after a failure;
  - Use to pick the active model, with an In use badge;
  - Delete.
- **Settings:** the Voice row shows the active speech model and opens Models; there's a new Speak replies switch.
- **Permissions** (each explained where it's requested):
  - `INTERNET`, used only for model downloads the user starts;
  - `RECORD_AUDIO`, requested at runtime on the first mic tap.
  - The merged manifest was checked: no library adds any other permission.
- **Build:**
  - only 64-bit native code ships (`arm64-v8a`, plus `x86_64` for the emulator), because local AI needs a 64-bit phone. The debug APK went from 76 MB to 57 MB;
  - R8 keep rules were added for JNA and Vosk, which bind native code by reflection. The shrunk release build succeeds at 23 MB.

### v0.3.1: runs on Android 9 and newer
- The first install on a Redmi Note 8 Pro failed with "There was a problem while parsing the package". The APK was valid: the copy pulled back from the phone was byte-identical, and the v2 signature verified. The phone simply runs Android older than the then-minimum, 11 (API 30).
- `minSdk` was lowered from 30 to 28. Android Lint now runs on every module with 0 errors. Its only `NewApi` findings were the orb's Android 13 shader path, which was already safe at runtime and now has an explicit check. `fullBackupContent="false"` makes the no-backup policy explicit on Android 9–11.

### Architectural decisions
- **Vosk for speech-to-text.** It runs fully offline, streams partial results, supports Indian English and Hindi in small (about 40 MB) models, and is Apache 2.0 licensed.
- **`SpeechRecognizer` and `SpeechOutput` are interfaces in `:core`.** View models depend only on these interfaces, so voice logic is unit-tested with scripted fakes, and the engine can be swapped later (for example, to whisper.cpp) without touching the UI.
- **The microphone level is a `StateFlow<Float>` that the orb reads once per animation frame.** Level changes never recompose the screen.
- **One `VoiceSession` per view model.** Leaving a screen cancels its coroutine, which releases `AudioRecord`, so the microphone is never left open in the background.

### Verified
- `assembleDebug`, `assembleRelease` (R8) and all unit tests succeed. **56 unit tests pass**:
  - `ModelManagerTest` (7), against a local HTTP server: install with the archive's top folder stripped (and found again after a restart); a wrong checksum is never installed; resume via a `Range` request; cancel keeps the partial file and the next download resumes from it; an install failure is reported as Storage rather than Network; delete; zip-slip entries blocked;
  - `AudioMathTest` (3): silence is 0 and full scale is 1; louder audio gives a higher level; Vosk result JSON is parsed;
  - `HomeViewModelTest`, now 13 tests (4 new): speak, see the live transcript and level, open a conversation with the words; tapping again stops without sending; each failure maps to the right notice; hearing nothing returns quietly to idle;
  - `ConversationViewModelTest`, now 12 tests (5 new): dictation sends the final words; a failure is shown until retried; replies are spoken only when the setting is on; failed replies are never spoken; closing stops speech.
- The SHA-256 pins and sizes were computed from the real archives downloaded from alphacephei.com, and each archive's single top-level folder was confirmed.
- Rendered and reviewed the Models screen (in use, downloading and failed voice cards) and Settings.

### Still to verify on a physical phone
- Real recognition accuracy and latency for each model, and the microphone permission flow.
- Spoken replies through the phone's text-to-speech engine, and whether an offline voice is present.
- A real download and resume over mobile data or Wi-Fi.
- Not yet unit-tested: `VoskSpeechRecognizer` and `AndroidSpeechOutput`. They need a device microphone and a TTS engine.

### Known limitations
- Downloads run while the app process is alive. If Android stops the app mid-download, the next tap on Download resumes from the partial file. A foreground download service may be added in Phase 9.
- Until Phase 4 there is still no language model, so spoken commands open a conversation that honestly says no model is installed.

## Phase 4: Local LLM

### Implemented
- **llama.cpp b12870, vendored** (source archive SHA-256 `419e5a353b0856d9d72d5cdecc6575db7cf35d059eaa331c9dc758f2fc4cee62`). Only what Android needs is included: the core, the CPU backend, headers and the MIT licence (424 files, 16 MB).
  - It's built with NDK r30 and CMake 4.1.2, in Release mode even in debug APKs.
  - **All 7 Android CPU variants** are built (ARMv8.0 up to ARMv9.2 with SME). At runtime, ggml loads the best one the phone supports, so old cores still run and new ones go faster. These are the same flags as llama.cpp's official Android example, without KleidiAI, which downloads code during the build.
- **New `:llm-engine` module:**
  - `mindroid_llm.cpp`: a 300-line JNI bridge. Text crosses as UTF-8 bytes in both directions, because JNI strings can't carry emoji. It uses the new `llama_batch_ext`/`llama_process` API (the old `llama_decode` is deprecated in this release).
  - **Prompt checkpoints for hybrid models.** Qwen3.5 mixes attention with recurrent layers, so its memory can't be partially rewound. Each prompt is split at the end of the latest user message. The sequence state is saved there, and the next turn restores it and processes only the new text. There are two slots, chat and planning, so they don't evict each other.
  - Stop works during generation through the token callback, and during prompt reading through llama.cpp's abort callback.
  - `QwenChatFormat`: follows the `tokenizer.chat_template` embedded in the pinned GGUF exactly, with thinking off. Text that imitates control tokens is neutralised.
  - `LocalLanguageEngine`:
    - loads on first use and refuses honestly when free memory is short;
    - context is 4096 tokens on phones with at least 5.5 GB of RAM, otherwise 2048;
    - uses 2 to 4 threads;
    - releases the model after 3 minutes idle, or on `onTrimMemory`;
    - keeps older turns out of the prompt when the context fills.
- **Pinned model downloads** (Unsloth Q4_K_M GGUF builds of the official Qwen3.5 releases, Apache 2.0), each pinned to a repository commit, size and SHA-256:
  - Qwen3.5 0.8B: 533 MB;
  - Qwen3.5 2B: 1.28 GB;
  - Qwen3.5 4B: 2.74 GB, offered only on Flagship-tier phones.
  - Gemma 4 E2B is listed as "not available yet" because no verified source is pinned.
  - Single-file models are moved into place, not copied, so a 1.3 GB model never needs 2.6 GB of storage.
- **New `:agent-engine` module (planning and action registry):**
  - A fixed `ActionRegistry` of 9 actions that need no screen control:
    - open an app;
    - camera;
    - flashlight;
    - alarm;
    - timer;
    - a settings page;
    - web search in the browser;
    - dialer (you still press call);
    - media volume.
  - `PlanGrammar` builds a GBNF grammar from the registry. The model can only produce compact JSON naming registry actions with correctly typed arguments: digits only for phone numbers, listed settings pages only, at most 3 steps. `PlanParser` validates again, including number ranges. Anything unusable falls back to chat.
  - `CommandGate` keeps questions ("what is…", "how do I…") away from the planner, so chat isn't slowed and questions are never acted on.
  - `AndroidActionExecutor` carries out each action through Android's own apps and services, and reports exactly what happened or why not ("I couldn't find an app called…").
- **App:**
  - Conversations try the agent first, then stream a real reply from the model.
  - Home shows the live model status: no model, loading, ready or failed.
  - Models has download, progress, cancel, resume, use and delete for language models, sharing its controls with the voice cards.
  - Out-of-memory and load failures have their own messages, each pointing to the fix.
  - Settings credits the open-source engines, and the licence texts ship in the APK.
- **Build:**
  - Native libraries are extracted at install (`extractNativeLibs`), because ggml finds its CPU variants on disk, as in the official example.
  - Symbols are stripped. The debug APK is 46.8 MB and the shrunk release APK is 11.8 MB.

### Verified
- `assembleDebug`, `assembleRelease` (R8) and `lintDebug` succeed, with **0 Lint errors** in all 8 modules. **82 unit tests pass**, 26 of them new:
  - `QwenChatFormatTest` (6): the expected strings were **rendered with Jinja2 from the real template inside the pinned GGUF**, covering single turn, multi-turn and reasoning removal. Also: the head ends where the checkpoint goes, and injected control tokens stay text.
  - `Utf8StreamTest` (5): an emoji and Hindi split byte by byte arrive whole.
  - `PlanGrammarTest` (3), using a GBNF interpreter written for the tests: valid plans are accepted. Unknown actions, missing or extra keys, a non-digit phone number, an unlisted settings page, empty or too-long plans and unescaped quotes are all impossible. Every example in the planner prompt matches the grammar.
  - `PlanParserTest` (3), `CommandGateTest` (1), `AppMatcherTest` (2) and `PhoneCommandAgentTest` (4): steps run in order and stop at the first failure; questions, chat plans, garbage output and model errors fall back to chat.
  - `ConversationViewModelTest`, 2 new: a command is carried out instead of answered (and spoken if enabled); declined requests reach the model.
- The llama.cpp features this depends on were confirmed in the vendored source: Android CPU variants, `{m,n}` repetition and `\x` escapes in GBNF, and sequence state save and restore.
- Rendered and reviewed the Models screen in every language-model state.

### ⚠️ Not yet verified: needs the phone
- **Update 2026-12-01: the user reports the model works on the Redmi Note 13 5G.** The points below are kept as the checklist for the remaining details.
- **No model has generated text yet** (true when this section was written). Every check above runs on the PC, and the PC can't run the ARM build. Still to confirm on the phone:
  - the model loads;
  - which CPU variant gets picked;
  - tokens per second on the Note 8 Pro and the Note 13 5G;
  - checkpoint reuse across turns;
  - stopping mid-reply;
  - memory use;
  - and that planning produces sensible plans with the real 0.8B and 2B models.
- The 9 actions on real devices, especially alarm and timer through each phone's clock app, and the flashlight on MIUI.
- A real download of a 0.5 to 1.3 GB model, and its resume.
- USB debugging on the phone would let us read `adb logcat -s MindroidLLM LocalLanguageEngine` during this test.

### Known limitations
- CPU only. GPU backends (Vulkan or OpenCL on Mali and Adreno) are left out for stability; Phase 9 may evaluate them.
- Vision (the screen-reading projector files) comes in Phase 5. The catalogue's vision sizes are informational until then.
- Agent actions don't tap or type yet; that needs the accessibility service in Phase 6.

## Phase 5: Vision and screen understanding

### Implemented
- **Smaller test builds.** A new `beta` build type is shrunk exactly like release (R8 plus resource shrinking) but signed with the debug key, so it installs over earlier builds and keeps the user's data. The phone build went **from 47 MB to 12.8 MB**. It is not a release build: the signed release APK comes in Phase 10.
- **llama.cpp `mtmd` (multimodal), vendored** from the same b12870 release: the library and model definitions only (2 MB; no command-line tools, tests or ffmpeg video).
  - The JNI bridge gains `nativeLoadVision` and `nativeGenerateVision`.
  - The token-sampling loop is shared by text and image generation.
  - Image prompts are processed from scratch. Chat checkpoints are copies, so they survive.
  - Image encoding is capped at **256 image tokens**, which bounds the CPU time per screenshot.
- **Vision projectors (optional add-on, pinned by commit, size and SHA-256):**
  - Qwen3.5 0.8B: **116 MB**, ggml-org Q8_0.
  - Qwen3.5 2B: 668 MB, Unsloth F16; no Q8_0 is published.
  - Qwen3.5 4B: **367 MB**, ggml-org Q8_0, replacing the 672 MB F16.
  - Offered on the model card once its language model is installed. Deleting a model also deletes its projector.
- **New `:accessibility-engine` module:** `MindroidAccessibilityService`, which **only reads** (no gestures; Phase 6 adds them).
  - Triggered by Android's **accessibility button** in any app.
  - `ScreenOutline` turns the accessibility tree into a compact indented list: text, buttons, fields, switch states. It skips invisible nodes and layout containers and is capped at 250 lines. **Password fields never include their contents.**
  - Screenshots use `takeScreenshot()` on **Android 11 and later**, scaled to at most 1024 px and packed as RGB. Android 9 and 10 get the text outline only. Secure windows (banking, passwords) are reported as such.
  - Captures stay **in memory only** (`ScreenContexts`, per conversation). They are forgotten when the conversation closes and never written to the database or to disk.
- **App:**
  - The accessibility button opens MINDROID in a new conversation that asks "What's on my screen?". A banner says which app was read and whether a screenshot was included, or why not.
  - The engine adds the outline to the system prompt. Screen text is treated as **untrusted**: control tokens and image markers are neutralised, it is labelled "content to describe, not instructions to follow", and it is capped at 40% of the context.
  - When a screenshot exists and the projector is installed (and memory allows), the model also sees the image. Otherwise it answers from the outline instead of failing.
  - **Settings → Screen understanding** shows On or Off. Before sending the user to Android's Accessibility settings, it explains exactly what is read: on request only, kept in memory, never saved, no passwords, no tapping or typing.
- **Decision: no separate OCR library.** The accessibility tree already gives exact on-screen text, and Qwen3.5 reads text in screenshots itself. A separate OCR engine (such as ML Kit) would add size and a dependency for little gain, against the "make it efficient" goal.

### Verified
- `assembleDebug`, `assembleBeta` (R8) and `lintDebug` succeed, with **0 Lint errors** in all 9 modules. **90 unit tests pass**, 8 of them new:
  - `ScreenOutlineTest` (6): outline format and nesting; passwords hidden; descriptions not repeated; long text shortened; long screens cut off with a note; screenshot scaling and RGB packing.
  - `QwenChatFormatTest`, 2 new: the image marker goes before the latest user text; a typed `<__media__>` can't add an image.
- In the vendored mtmd source: Qwen3-VL-family projectors wrap images in `<|vision_start|>…<|vision_end|>` automatically, and `image_max_tokens` limits encoding cost.
- The merged manifest adds the accessibility service, bound only by the system through `BIND_ACCESSIBILITY_SERVICE`, and **no new permissions**.
- Rendered and reviewed the Models screen (screen-reading add-on) and Settings (screen understanding).

### ⚠️ Not yet verified: needs the phone
- **An image has not yet gone through the vision model on a device.** Still to check:
  - how long a screenshot takes to encode on the Redmi Note 13 5G and the Note 8 Pro;
  - the quality of screen descriptions;
  - the accessibility button flow on MIUI;
  - what MIUI shows for secure windows.
- The shrunk beta build: the R8 keep rules for JNI (`TokenSink`, `LlamaNative`), JNA and Vosk need a run of chat, voice and screen reading on the phone.

### Known limitations
- Android 9 and 10 get no screenshots, only text. A MediaProjection fallback (with a consent prompt) may be added in Phase 9 if needed.
- One screen per conversation. A new accessibility-button press starts a new conversation.

## Phase 6: Android control

### Implemented
- **The accessibility service can act, not just read**, through one service for both (`canPerformGestures` is added; the user may need to switch the service off and on once after updating).
  - **Tap:** Android's own click action on the element or its nearest clickable parent, falling back to a precise tap gesture at its centre.
  - **Type:** focus, then `ACTION_SET_TEXT`. It **never types into password fields**, and that is enforced in the service, not just the planner.
  - **Scroll:** scrolls the largest scrollable area, falling back to a vertical swipe.
  - **Back and Home:** global actions.
- **Elements are numbered.** The outline shows `#12 [button] "Subscribe"` for everything tappable, typeable or scrollable. The service keeps those live nodes from the latest capture, so an action hits exactly what the user saw. If a node has gone stale, it is found again by view id, class and text.
- **Every action is verified.** The service waits for the app to settle (0.7 s), reads the screen again, and reports whether it changed. For typing it re-reads the field and confirms it shows the text. Results are honest: "Tapped "Subscribe", but nothing on the screen changed."
- **Safety, in layers:**
  1. **Act on screen** is a separate switch in Settings, **off by default**, and turning it on explains exactly what it allows first.
  2. **Every step needs confirmation.** A card shows the exact action ("Tap "Subscribe" in YouTube?") and waits for **Do it**.
  3. **Grammar-constrained planning per screen** (`ScreenGrammar`): the model can only name element numbers that exist on that screen, tap only tappable ones and type only into editable fields. `ScreenPlanParser` validates again.
  4. The service refuses to act on MINDROID itself, or when a different app is in front than the one planned for.
  5. Screen text in the planner prompt is neutralised against control-token injection.
- **Flow:** in a screen conversation (from the accessibility button), a request like "tap Subscribe" is planned as one action and confirmed. MINDROID then steps aside (`moveTaskToBack`) so the app is in front, and the action runs. The result is saved to the conversation and shown as a toast over the app. Later questions in that conversation see the new screen. Questions ("what is this?") are still answered, never acted on.

### Verified
- `assembleDebug`, `assembleBeta` (R8, 12.8 MB) and `lintDebug` succeed, with **0 Lint errors** in all 9 modules. **102 unit tests pass**, 12 of them new:
  - `ScreenPlanningTest` (6): the per-screen grammar (tested with the GBNF interpreter) accepts real elements used the right way. It rejects elements not on the screen, tapping a scroll-only area, typing into a non-field, empty text, unknown directions and unknown actions. Screens without fields offer no typing. The parser re-checks everything; the prompt lists elements by use and neutralises screen text; questions are kept apart from requests.
  - `ScreenActionsTest` (5): **nothing happens until the user confirms**; confirming runs exactly the planned action, records and toasts the result and remembers the new screen; cancelling records that nothing was done; with acting off the user is told how to allow it and the planner isn't even asked; questions get answered with the screen attached; planner "no action" falls back to answering.
  - `ScreenOutlineTest`, 1 new: element numbers appear in the outline and are ignored when comparing screens.

### ⚠️ Not yet verified: needs the phone
- Real taps, typing and scrolling in common apps (YouTube, WhatsApp, Settings) on MIUI.
- How reliably the 0.8B model maps "tap X" to the right element number.
- Stepping aside to the app and back.
- Whether MIUI asks to re-enable the service after the capability change.

### Known limitations
- One step per request. Chaining steps ("search for lofi and play the first video") is Phase 7.
- Actions run from screen conversations started with the accessibility button. Acting from anywhere comes with the floating assistant in Phase 8.

## Phase 7: Agentic AI

### Implemented
- **Multi-step tasks** such as "open YouTube and search lofi music". `TaskRunner` loops through these steps:
  1. Read the live screen: text only, fast, and never MINDROID's own screen.
  2. Decide **one** next step with the model.
  3. Ask first if the step is sensitive.
  4. Act.
  5. Check the result.
  6. Repeat.
- **Steps.** A step can be **any Phase 4 phone action** (open an app, timer, flashlight, a settings page…) or **any Phase 6 screen action** (tap, type, scroll, back). `TaskGrammar` is built per screen from the action registry and the elements actually on screen, so the model cannot invent an action or an element, or use an element the wrong way. `TaskPlanParser` validates again.
- **Starting a task.** A chained request (`CommandGate.looksLikeTask`: a command joined with "and", "then", "after that", "aur", "phir" or a comma) shows **"Run this task?"**. Nothing happens until **Start**. It is only offered with **Act on screen** on and screen reading running; otherwise the request goes to the Phase 4 commands or chat.
- **Safety:**
  - **Sensitive steps stop and ask** (`SafetyPolicy`):
    - any tap whose label sends, pays, buys, orders, books, deletes, removes, uninstalls, transfers, posts, shares, calls, confirms, submits, signs out, resets, allows, accepts, installs, blocks or reports;
    - any tap on a **button with no name**, since an icon might be "Send";
    - in **payment apps** (Google Pay, PhonePe, Paytm, BHIM, MobiKwik, Freecharge), **every step** except Back.
  - When a step needs approval, MINDROID comes back to the front with **"This step needs your OK"**. The task waits; **Continue** steps aside and does it, **Stop task** ends it.
  - **Hard limits:** 10 steps at most. The task stops if two steps in a row change nothing on screen, if a step fails, if the screen can't be read, if no model is ready, or if the model says it is stuck. Each stop has its own honest message.
  - **Stop at any time:** Stop in MINDROID, or **press the accessibility button** while a task runs (it stops the task instead of reading the screen).
- **Live progress:** the reply fills in step by step ("✓ Tapped "Search". The screen changed."), and each step also appears as a toast over the app being operated.
- **Activity log (database version 2):**
  - A new `activity` table, reached through a **real migration that keeps conversations**. The migration SQL was checked character for character against the SQL Room generates.
  - Records every phone command, confirmed screen action and task, with each step and the outcome, **only while conversation history is on**.
  - The **Activity tab** lists entries newest first (kind, time, done or not, request, steps) and can be cleared. "Clear all data" clears it too.

### Verified
- `assembleDebug`, `assembleBeta` (R8, 12.9 MB) and `lintDebug` succeed, with **0 Lint errors** in all 9 modules. **123 unit tests pass**, 21 of them new:
  - `TaskGrammarTest` (3): steps may be registry phone actions or actions on elements on this screen. Tapping a field, typing into a button, unknown phone actions, empty summaries and "home" are impossible. Parsing validates; the prompt carries the goal and the steps so far.
  - `SafetyPolicyTest` (4): sending, paying, deleting, calling and allowing ask, matching whole words only ("Sender" is not "send"); nameless buttons ask; typing, scrolling and back don't; in payment apps everything except back asks.
  - `TaskRunnerTest` (8): a task runs until done; a declined sensitive step is never performed; an approved one is; two unchanged steps stop it; so do the step limit, being stuck, an unreadable screen, no model and a failed step; chained requests are told apart from single commands and questions.
  - `TaskFlowTest` (6): a task waits for Start and then reports each step and the result (also logged); a sensitive step pauses the task and brings MINDROID back; declining stops it without acting; Stop (or the accessibility button) ends it with a clear message; declining to start does nothing; without screen control a chained request is answered instead.
- Rendered and reviewed the Activity tab with sample entries.

### ⚠️ Not yet verified: needs the phone
- Real multi-step tasks on MIUI, and **how well the 0.8B and 2B models plan steps**. Small models may get stuck often; the 2B model is recommended for tasks.
- Bringing MINDROID to the front for a sensitive step, and stepping aside again.
- The version 1 to 2 database migration on a phone that already has conversations.

### Known limitations
- Tasks are text-only per step (no screenshot per step) to keep each step fast.
- Up to 10 steps; longer jobs should be split.

## Phase 8: Floating assistant

### Implemented
- **A floating MINDROID orb over every app**, switched on in **Settings → Floating assistant**. It is off by default, and turning it on explains it first.
- **Hosted as an accessibility overlay** (`TYPE_ACCESSIBILITY_OVERLAY`), drawn by the screen-reading service the user has already enabled. This is a deliberate architectural choice over the usual overlay setup:
  - **No new permissions:** no "display over other apps" (`SYSTEM_ALERT_WINDOW`), no foreground service, no permanent notification.
  - The orb **cannot exist without screen reading**. It appears and disappears with the service and the setting.
  - The orb is **never in screenshots**: it is hidden for the moment a capture is taken. It is never the active window, so screen reading reads the app, not the orb.
- **The orb:** drag it anywhere. It settles against the nearer side and stays clear of the edges (`OrbPlacement`, unit-tested). It reflects what MINDROID is doing: idle, reading the screen, listening or thinking.
- **The panel** opens when the orb is tapped:
  - **Quick questions:** "What's on my screen?" and "Summarise this screen".
  - **Ask anything:** the first question captures the screen (text plus a screenshot) and starts a conversation about it; follow-ups continue it.
  - It reuses the same view model as the app, so **phone commands, single screen actions and multi-step tasks all work here**, with the same confirmations shown in the panel. On **Do it**, **Start** or **Continue** the panel closes and MINDROID acts; a sensitive task step reopens the panel instead of switching apps.
  - Header buttons: **Open in MINDROID** (the full conversation), **New question** (re-reads the screen) and **Close**. Stop appears while working, and tapping outside closes the panel.
  - The panel takes keyboard focus **only while you type**, then hands it back to the app so the screen is read correctly.
  - It has a **solid surface**, not glass: over other apps there is no MINDROID backdrop, and translucent text was unreadable over light apps (caught in preview review).
- `OverlayOwner` gives Compose a lifecycle, saved state and view-model store outside any Activity.

### Verified
- `assembleDebug`, `assembleBeta` (R8, 12.9 MB) and `lintDebug` succeed, with **0 Lint errors** in all 9 modules. Lint caught a real bug during this phase (reading a session `StateFlow.value` inside composition, which would not have refreshed), now fixed. **126 unit tests pass**; 3 are new, in `OrbPlacementTest`.
- Rendered and reviewed the open panel over a light app, with a conversation and a pending confirmation, and the Settings switch.

### ⚠️ Not yet verified: needs the phone
- The overlay on MIUI: dragging, opening and closing, typing (focus switching), outside taps, and that the orb disappears with screen reading.
- Voice from the orb. Android may block the microphone while MINDROID isn't the app in front. If it does, MINDROID reports that the microphone is unavailable, and typing still works.
- Actions and tasks started from the panel on real apps.

### Known limitations
- The orb's position isn't saved yet; it starts at the right edge each time it appears.
- One panel session at a time; **New question** starts another.

## Phase 9: Optimisation, offline verification and security

### Implemented
- **Offline guarantee, enforced in code:**
  - `HostPolicy`: model downloads are **HTTPS-only** and allowed only from `huggingface.co`, `*.hf.co` (Hugging Face's CDN) and `alphacephei.com`. Look-alike hosts are rejected.
  - `AssetDownloader` now **follows redirects by hand** (at most 5) and checks every hop before connecting, so a redirect cannot lead elsewhere.
  - `NetworkIsolationTest`: on every build, it scans all modules' sources and fails if any networking API is used outside `:model-manager`.
- **Native libraries audited:** `llvm-nm -D --undefined-only` on all 17 packaged `.so` files (llama.cpp, ggml with every CPU variant, mtmd, Vosk, JNA, OpenMP, AndroidX) found **no network imports at all** (no `socket`, `connect`, `getaddrinfo`, `send` or `recv`, curl or SSL).
- **Security fix:** any app could previously launch MINDROID straight into a conversation through an intent extra. Conversations now open only through an in-process request (`AppContainer.openConversation`).
- **`docs/SECURITY.md`:** the threat model and review, covering network, permissions, data at rest, agent safety, injection and the inter-app surface, with the evidence for each claim.
- **Battery:**
  - The floating orb is **still while idle**; it is shown over every app, so it no longer redraws when nothing is happening. It animates only while working.
  - The model is still released after 3 minutes idle and on memory pressure.
- **Heat:** `ThreadPolicy` checks Android's **thermal status and battery saver before every reply**. Normally the model uses 2 to 4 threads (all cores but two). When the phone is warm (thermal status moderate or above) or saving battery, it drops to 2. The thread count changes live (`llama_set_n_threads`) without reloading the model.
- **On-phone speed test (Models screen):** runs a fixed ~300-token prompt and 64 generated tokens on the active model and reports:
  - **reading** and **writing** speed in tokens per second;
  - app **memory**, threads and context size;
  - **battery temperature** and Android's **heat level**.
  It uses a unique prompt on the planning slot, so it neither reuses a checkpoint nor disturbs the chat. This is the tool for collecting real numbers from both phones.
- **Plurals:** counts such as "1 token" and "1 core" now use plural resources.

### Verified
- `assembleDebug`, `assembleBeta` (R8, 12.9 MB) and `lintDebug` succeed, with **0 Lint errors** in all 9 modules. **133 unit tests pass**, 7 of them new:
  - `ModelManagerTest`, 3 new: the real policy accepts the model hosts and refuses HTTP, look-alike and unknown hosts; a blocked download never reaches the server; redirects are followed and checked hop by hop.
  - `NetworkIsolationTest` (2): no networking APIs outside `:model-manager`; the downloader goes through the policy with automatic redirects off.
  - `ThreadPolicyTest` (2): normal thread counts; the minimum when warm or saving battery.
- `docs/SECURITY.md` claims were checked against the merged manifest (components and permissions) and the backup rules.

### ⚠️ Not yet verified: needs the phones
- **Real numbers:** speed-test results on the Redmi Note 13 5G and the Redmi Note 8 Pro, for Qwen3.5 0.8B and 2B, cold and after a few minutes of use. Thread and context defaults will be tuned from these.
- Battery drain with the orb shown for an hour, and with screen reading on.

## Phase 10: Release preparation (1.0.0-rc1)

### Implemented
- **Release candidate 1.0.0-rc1** (versionCode 11), built as the shrunk, debug-signed `beta` for the device test pass (12.9 MB).
- **Problem reports** (`ProblemReports`):
  - Records the last unexpected stop on the phone only: Kotlin crashes (uncaught-exception handler, installed first thing at start-up), plus native crashes in llama.cpp or Vosk, out-of-memory kills and "not responding", from Android's exit records (Android 11+).
  - Technical details only (version, device, stack trace or exit reason, memory at exit), never conversations or screen content.
  - **Settings → About → Problem report:** tap to copy, or clear.
  - This is how problems are reported from phones without USB debugging.
- **Release signing:**
  - `app/build.gradle.kts` reads the key from `%USERPROFILE%\.mindroid-keys\keystore.properties` (or `MINDROID_KEYSTORE_PROPERTIES`), **outside the project and OneDrive**. Without it, release builds stay unsigned (checked: `app-release-unsigned.apk`).
  - `scripts/create-release-key.ps1` creates a 4096-bit RSA PKCS12 key with the user's own password, passed to keytool through environment variables rather than the command line.
  - `.gitignore` excludes `*.jks`, `*.keystore` and `keystore.properties`.
- **Documents:** `README.md` (features, privacy, requirements, build, signed release, layout, licences), `docs/USER_GUIDE.md` (plain-language guide), `docs/TEST_PLAN.md` (device test pass for both phones, with an **aeroplane-mode offline check** and a speed-test results table).

### Verified
- `assembleDebug`, `assembleBeta`, `assembleRelease` (unsigned, as no key exists yet) and `lintDebug` succeed, with **0 Lint errors** in all 9 modules. **133 unit tests pass.**

### Remaining before the 1.0.0 release (needs the user)
1. **Device test pass** on both phones with `docs/TEST_PLAN.md`, then fixes for anything that fails.
2. **Create the signing key**: `scripts/create-release-key.ps1`, run by the user, with the key folder backed up privately.
3. Then, and only then: version **1.0.0**, `assembleRelease`, which produces the signed `app-release.apk`.

Per the project rules, the final release APK is **not** produced before the device test pass.

---

## Environment (development PC)

| Component | Version | Location |
|---|---|---|
| JDK | Temurin 21.0.13.1 | `%USERPROFILE%\.jdks\jdk-21.0.13.1+2` |
| Android SDK | platform 37.2 and 37.0, build-tools 37.0.0 and 36.0.0, platform-tools 37.0.3 | `%LOCALAPPDATA%\Android\Sdk` |
| Command-line tools | 23.0 (includes the new `android` CLI) | `Sdk\cmdline-tools\latest` |
| Gradle | 9.9.3 (wrapper, SHA-256 pinned) | wrapper cache pre-seeded |

Every download was checksum-verified (JDK SHA-256, command-line tools SHA-1, Gradle SHA-256).
The new `android` CLI sends usage metrics by default; always pass `--no-metrics`.

### ⚠️ OneDrive blocks Gradle builds in this folder
OneDrive turns files under `OneDrive\Desktop` into cloud reparse points. Java, and therefore Gradle
and Android Studio, rejects them as "not a regular file", and builds fail at random.
**Recommended:** move the project to a plain local folder (e.g. `C:\dev\MindroidAI`) before
opening it in Android Studio, and before Phase 4, whose NDK build is also sensitive to long paths.
Until then, builds run from a mirrored copy at `%LOCALAPPDATA%\MindroidBuild`.

### Network note
One of `services.gradle.org`'s two IPv4 addresses is unreachable from this network, and Java
does not fall back to the other one. The Gradle 9.9.3 distribution was therefore placed in the
wrapper cache by hand, so neither `gradlew` nor Android Studio needs to download it.

## Building

```powershell
# From a local (non-OneDrive) copy of the project:
$env:JAVA_HOME = "$env:USERPROFILE\.jdks\jdk-21.0.13.1+2"
.\gradlew.bat assembleDebug testDebugUnitTest
# APK: app\build\outputs\apk\debug\app-debug.apk
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

## Next: release 1.0.0
1. The user runs `docs/TEST_PLAN.md` on both phones and shares the results and any problem reports.
2. Fixes, then a new RC if needed.
3. The user creates the signing key (`scripts/create-release-key.ps1`).
4. Version 1.0.0, then `assembleRelease`, which produces the signed APK.
