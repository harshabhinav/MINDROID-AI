# MINDROID AI: Architecture

*Your Android. Your Intelligence.* An offline-first Android assistant that sees the screen,
understands instructions, plans tasks and acts through permitted Android APIs, with all
inference on the phone.

This document records the architecture and the reasoning behind each major decision.
Status of each phase lives in [PROGRESS.md](PROGRESS.md).

---

## 1. Principles

1. **On-device by default.** Inference, speech, vision and memory run locally. Networking is
   limited to explicit model downloads, and the user can verify that.
2. **Honest capability.** The UI never shows a capability that does not exist. Missing engines
   are reported as missing (e.g. "No model installed"). There are no mock responses and no fake typing.
3. **Restricted agency.** The model never executes code. It emits a constrained JSON plan whose
   steps must exist in a fixed action registry. Sensitive actions require confirmation.
4. **Phase by phase.** A module exists only once it has real code.
5. **Premium, but GPU-honest.** Motion is rich where it carries meaning and stops when nothing
   on screen needs it.

## 2. Modules

```
                 ┌──────────────────────── :app ────────────────────────┐
                 │ Activity, navigation, screens, ViewModels, AppContainer │
                 └───────┬───────────────────────────┬──────────────────┘
                         │                           │
                  :design-system                   :core
        theme · motion · components · orb    device profiling · shared domain types
```

| Module | Status | Responsibility |
|---|---|---|
| `:app` | Phase 1 | Entry point, navigation, feature screens, ViewModels, manual DI (`AppContainer`) |
| `:core` | Phase 1 | Platform-light shared code: `DeviceProfiler`, `DeviceTier`, `LocalAiStatus` |
| `:design-system` | Phase 1 | Tokens, motion system, glass components, icons, the AI orb |
| `:local-storage` | Phase 2 | Room (conversations, activity log), DataStore (settings) |
| `:voice-engine` | Phase 3 ✅ | Vosk offline STT (streaming partials, live mic level), Android TTS preferring offline voices |
| `:llm-engine` | Phase 4 ✅ | llama.cpp b12870 via JNI (NDK r30, CMake), runtime CPU-variant selection, prompt checkpoints for hybrid models, grammar-constrained decoding, `LocalLanguageEngine` (load/idle/trim lifecycle); multimodal (libmtmd) in Phase 5 |
| `:model-manager` | Phase 3 ✅ (speech) · Phase 4 (LLMs) | Resumable HTTPS downloads, pinned SHA-256, zip-slip-safe install via staging; used for speech models now, GGUF models in Phase 4 |
| `:agent-engine` | Phase 4 ✅ (planning, 9 intent-based actions) · Phase 7 ✅ (multi-step `TaskRunner`, `SafetyPolicy`, per-screen task grammar) | Command gate → grammar-constrained JSON plan → validated against `ActionRegistry` → `AndroidActionExecutor`; interfaces (`CommandAgent`) live in `:core` |
| `:accessibility-engine` | Phase 5 ✅ (read: outline, screenshots, accessibility button) · Phase 6 ✅ (tap, type, scroll, back/home, verified by re-reading) | One `AccessibilityService` for reading and, later, acting. Screen captures are in-memory `ScreenContext`s; VLM orchestration lives in `:llm-engine` (mtmd), so no separate `:vision-engine` module |
| `:overlay-engine` | Phase 8 ✅ (in `:app/overlay` + `:accessibility-engine`) | Floating orb as an accessibility overlay hosted by the screen-reading service: no `SYSTEM_ALERT_WINDOW`, no foreground service; panel reuses `ConversationViewModel` |

**Dependency rules.** `:design-system` knows nothing about the domain. Engines never depend on
`:app`. `:agent-engine` talks to device control and vision through interfaces, so it is
testable on the JVM. Shared Android build configuration moves into a `build-logic` convention
plugin once there are more than three modules.

## 3. Runtime architecture (target)

```
 voice ─► STT ─┐
               ├─► Planner (local LLM, JSON constrained by a grammar generated from the
 text ─────────┘    action registry) ─► Plan validator + safety policy ─► Executor
                                                                          │
           ┌──────────────────────────────────────────────────────────────┤
           ▼                                                              ▼
  Intents & system APIs (preferred:                           Accessibility actions
  launch app, web/YouTube search, alarms)                     (click / type / scroll)
           │                                                              │
           └──────────────► Verifier (re-reads the screen) ◄──────────────┘
                                   │
                  Activity log (every step, user-visible) · orb state
```

- **Planning reliability on small models.** Output is constrained with a llama.cpp GBNF
  grammar derived from the action registry, so a 1–2B model always produces parseable,
  valid plans. Deterministic skills (intents) handle common tasks; UI automation is the fallback
  for apps without intents.
- **Screen understanding, cheapest first:** accessibility node tree → OCR → VLM. Screenshots
  are held in memory only and discarded after analysis.
- **Memory arbiter:** decides what may be resident from the `DeviceTier`; unloads after idle;
  reacts to `onTrimMemory`, thermal status and battery saver.

## 4. Key decisions

### Toolchain: AGP 9.5.3, Gradle 9.9.3, Kotlin 2.4.21, Compose BOM 2026.11.01
Current stable releases, matching Google's own samples. AGP 9 compiles Kotlin itself
("built-in Kotlin"), so modules apply no `kotlin-android` plugin. Versions live in
`gradle/libs.versions.toml`.

### SDK levels: compile 37.2, target 36, min 30
- **compileSdk 37.2.** Compose UI 1.13 requires API ≥ 37.1.
- **targetSdk 36.** Android 16 behaviour is well understood. Android 17 behaviour changes get
  adopted deliberately, not by accident.
- **minSdk 28 (Android 9).** This was originally 30. It was lowered in v0.3.1 because a real test phone
  (Redmi Note 8 Pro, 6–8 GB RAM) runs pre-11 Android, which disproves the assumption that older phones lack
  the memory for a local LLM. The cost is one fallback path: `AccessibilityService.takeScreenshot()` is
  API 30, so on Android 9–10 Phase 5 reads the screen from the accessibility tree and uses
  MediaProjection, with the user's consent, when pixels are needed. Lint (`NewApi`) runs on every module to keep
  newer APIs behind version checks.

### Manual dependency injection
`AppContainer` wires a small graph by hand: no annotation processing, faster builds, explicit
wiring. Hilt is the planned upgrade if the graph grows past what stays readable.

### The orb: AGSL shader + Canvas, not OpenGL or Filament
- The body is an **AGSL fragment shader** (Android 13+) running inside the normal UI renderer.
  It reconstructs the sphere's normal per pixel and builds three materials:
  - a titanium-coated glass shell that reflects a procedural studio (softbox, strip light,
    horizon) through Schlick fresnel, with a polished rim and a machined band that turns with it;
  - two transparent inner glass layers;
  - an electric cyan core whose filaments are sampled on a *rotating inner sphere* (a genuine 3D
    lookup, not a flat texture).

  It also draws a crisp specular highlight, the scan band and touch energy.
- **Rings and particles are real 3D geometry** (rotation matrices, precession, perspective
  projection) drawn on Canvas, split into far and near halves around the sphere so they pass
  behind and in front of it.
- **Android 9–12** get a layered-gradient Canvas body with the same rings and particles.
- **Why not OpenGL ES or Filament:** a separate GL surface inside Compose complicates
  transparency, layering with glass and lifecycle. Filament adds native libraries, asset and
  material pipelines, and IBL maps for one object. AGSL gives the same visual class at a
  fraction of the cost.
- Shader cost is kept low for mid-range GPUs (e.g. Mali-G57 MC2): per-frame rotations are
  computed on the CPU, there is an early exit outside the sphere, and it uses sine fields rather than noise textures.
- State changes are **spring-integrated** (`OrbAnimator`, plain Kotlin, unit-tested), so state
  transitions never snap.

### One shared motion clock
`MotionClock` drives every continuous animation from a single, throttled frame source:
**30 fps** for ambient motion, **60 fps** while the orb is active or settling, and **no frame
requests at all** when nothing on screen subscribes. Independent infinite transitions would
each run at the display's full rate (120 Hz on many phones). Time is read only in draw and layer
lambdas, so ticks never recompose. `LocalReducedMotion` follows Android's "Remove animations"
setting.

### Typography and icons are bundled
Sora (display) and Manrope (text) ship as variable fonts (SIL OFL 1.1; licences in
`design-system/src/main/assets/licenses`). Downloadable Google Fonts would need Play Services
and a network connection, which conflicts with offline-first. Icons are an original stroke set drawn
for MINDROID, with no icon-library dependency.

### Privacy defaults
- Phase 1 requests **no permissions**. Settings verifies the absence of the internet permission
  at runtime from the installed package.
- `allowBackup="false"` plus data-extraction rules exclude everything from cloud backup and
  device-to-device transfer: conversations and models stay on the phone.

## 5. Local AI model strategy

The key finding: **Qwen3.5-0.8B and Qwen3.5-2B (Apache-2.0, released Feb 2026) are natively
multimodal.** One model can plan *and* read screenshots, by loading its small vision projector only when needed.
That removes the "LLM and VLM resident together" problem on 6–8 GB phones.

| Tier (reported RAM) | Primary model (GGUF, 4-bit) | Approx. size | Vision |
|---|---|---|---|
| Lightweight (~4 GB) | Qwen3.5-0.8B Q4_K_M | 0.51 GB + 0.11 GB projector (Q8) | on demand |
| Standard (~6 GB) | Qwen3.5-2B Q4_K_M | 1.2 GB + 0.64 GB projector | on demand |
| Performance (~8 GB) | Qwen3.5-2B Q4_K_M | 1.2 GB + 0.64 GB projector | kept resident |
| Flagship (12 GB+) | Qwen3.5-4B or Gemma 4 E2B (Apache-2.0) | ~2.7–3.7 GB | kept resident |

Alternatives evaluated: Qwen3-VL-2B (strong GUI grounding, separate VLM), LFM2.5-1.2B
(fast, but under a revenue-restricted licence), SmolVLM2-500M (tiny VLM). Final choices, checksums and licence
texts are fixed in Phase 4 after on-device benchmarks.

**Runtime:** llama.cpp (MIT), built from a pinned release with the NDK for `arm64-v8a` with
dot-product kernels. Inference runs on the CPU: Mali GPUs gain little from llama.cpp's GPU backends.

**Speech:** Vosk small models (Apache-2.0, streaming, ~40 MB; includes Indian English and Hindi)
as the default. whisper.cpp as an accuracy option on stronger phones. Android `TextToSpeech` first, with a
fully offline neural voice evaluated in Phase 3.

**OCR:** only when the accessibility tree is insufficient. On-device ML Kit (bundled) versus
PaddleOCR via ONNX Runtime is decided in Phase 5, including its privacy implications.

## 6. Hardware considerations

**Likely target phone: Redmi Note 13 5G** (seen paired with the development PC; to be confirmed).
MediaTek Dimensity 6080 (2× Cortex-A76 + 6× Cortex-A55), Mali-G57 MC2, 6/8/12 GB LPDDR4X.
- Decode speed is bounded by memory bandwidth: expect roughly 10–15 tokens/s for 0.8B and
  5–8 tokens/s for 2B at 4-bit. Phase 4 measures this.
- Encoding a screenshot through a vision projector on these CPUs takes seconds, which is why
  the accessibility tree comes first.
- Sustained inference will thermally throttle; Phase 9 adds thermal-aware thread scaling.
- MIUI/HyperOS restricts background work and overlays ("Display pop-up windows while running
  in the background", Autostart). Phases 6 and 8 guide the user through these.

**Development PC:** i7-13620H, 16 GB RAM (often under 3 GB free with other apps open), RTX 4060.
Gradle daemons are capped at 3 GB + 2 GB. A physical phone is preferred over the emulator for testing.

## 7. Design system: OBSIDIAN × TITANIUM × ARCTIC CYAN

The official visual identity, adopted during Phase 1. The identity excludes the purple family
(purple, violet, lavender, magenta) in every screen, component, icon, background and
animation. A colour audit script checks this before each phase closes.

| Official colour | Hex | Role |
|---|---|---|
| Obsidian Black | `#090B0E` | Screen background (dark) |
| Deep Graphite | `#15191E` | Opaque surfaces: sheets, dialogs |
| Elevated Graphite | `#20252B` | Selected and raised controls |
| Titanium Silver | `#BFC7CE` | Metal: icons, rings, rims, labels |
| Platinum White | `#F2F4F5` | Primary text, brightest metal highlight, light background |
| Arctic Cyan | `#53DDF2` | AI energy, focus, active states (used with restraint) |
| Muted Steel | `#68737E` | Tertiary text, quiet details |

- **Material hierarchy:** obsidian and graphite are the ground, titanium and platinum are the
  materials, and cyan is reserved for the AI and for focus. Primary buttons are brushed
  titanium; only the hand-off-to-AI action (send) is cyan.
- **Status colours** stay semantic and outside the purple family: success `#4FE0B6`, warning
  (muted amber) `#E9B062`, error (soft coral) `#EF7A7A`.
- **Light theme:** platinum background, white glass, obsidian text, Arctic Cyan deepened to
  `#0B8CA3` for contrast, neutral graphite shadows.
- **Type:** Sora for display, headline and title; Manrope for body and labels. Expressive
  headings, quiet supporting text.
- **Motion:** springs for anything touched; emphasized-decelerate easing for entrances; quick,
  quiet exits; staggered entrances; scroll-triggered reveals with a slight 3D tilt; fade-through
  between tabs.
- **Orb:**
  - A titanium-coated glass shell reflecting a procedural studio, with two transparent inner glass layers.
  - An electric cyan energy core.
  - Polished titanium rings whose specular sheen moves as they rotate.
  - Subtle platinum dust particles.
  - Seven states: Idle, Listening, Thinking, Observing, Executing, Completed, Error. Each has
    its own energy, ring activity, overlay effect and core colour (Error warms to a muted amber).
