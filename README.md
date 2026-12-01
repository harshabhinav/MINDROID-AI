# MINDROID AI

**Your Android. Your Intelligence.**

MINDROID is a private AI assistant for Android that runs entirely on the phone. It chats, listens, understands what's on your screen and carries out tasks across apps, with a local language model and no cloud.

> Status: **1.0.0-rc1**, a release candidate. Every feature is built and unit-tested on the development PC; the device test pass ([docs/TEST_PLAN.md](docs/TEST_PLAN.md)) comes before the signed 1.0.0 release. See [docs/PROGRESS.md](docs/PROGRESS.md) for exactly what is verified and what still needs a phone.

## Features
- **Offline AI chat** with Qwen3.5 (0.8B / 2B / 4B, Apache 2.0) through llama.cpp, streaming on the phone's CPU. The fastest CPU variant is picked at runtime.
- **Voice:** offline speech recognition (Vosk: English US, English India, Hindi) and spoken replies.
- **Phone commands:** open apps, camera, flashlight, alarms, timers, settings pages, web search, dialer, volume. Planned by the model as grammar-constrained JSON from a fixed action registry.
- **Screen understanding:** press the accessibility button in any app and ask about the screen. MINDROID uses the accessibility tree, plus a screenshot for the vision model on Android 11+.
- **Acting on screen:** tap, type, scroll and go back, one confirmed step at a time, each verified by reading the screen again.
- **Multi-step tasks** ("open YouTube and search lofi music"). Sensitive steps always ask first, there is a 10-step limit, and Stop works at any time.
- **Floating orb** over every app, drawn as an accessibility overlay: no extra permission.
- **Activity log** of everything MINDROID did, a **Privacy dashboard**, and an **on-phone speed test**.

## Privacy
Nothing leaves the phone except model downloads you start. These are HTTPS-only, from Hugging Face and alphacephei.com, and every file is pinned by SHA-256.

This is enforced by a test that fails the build if networking code appears outside the downloader, and checked in the native libraries.

See [docs/SECURITY.md](docs/SECURITY.md).

## Install on your phone
1. On your phone, open this repository's **Releases** page and download the latest `MINDROID-AI-<version>.apk`.
2. Open the downloaded file and tap **Install**. If Android asks, allow your browser or file manager to install apps.
3. **Android 13 and newer:** apps installed outside an app store can't use accessibility features until you allow it. Before switching on screen reading, go to **Settings → Apps → MINDROID → ⋮ (top-right menu) → Allow restricted settings**.
4. Open MINDROID, go to **Models** and download a model. Then see the [user guide](docs/USER_GUIDE.md).

Only install APKs from this repository's Releases page. Every release is signed with the same key, so updates install over the previous version and keep your data.

## Requirements
- Android 9 (API 28) or newer, 64-bit ARM (`arm64-v8a`).
- At least 4 GB RAM for Qwen3.5 0.8B; 6 GB or more for 2B.
- About 0.6 GB of free storage for 0.8B plus a voice model.

## Building
The project lives in OneDrive, which breaks Gradle builds, so builds run from a local mirror (see [docs/PROGRESS.md](docs/PROGRESS.md), "OneDrive blocks Gradle builds").

```powershell
$env:JAVA_HOME = "$env:USERPROFILE\.jdks\jdk-21.0.13.1+2"
.\gradlew.bat assembleDebug testDebugUnitTest   # debug build and all unit tests
.\gradlew.bat assembleBeta                      # shrunk test build, debug-signed (about 13 MB)
.\gradlew.bat lintDebug                         # Android Lint on every module
```

Toolchain:
- JDK 21, Android SDK platform 37.2;
- NDK 30.0.16248370, CMake 4.1.2;
- Gradle 9.9.3, AGP 9.5.3, Kotlin 2.4.21.

llama.cpp (b12870) is vendored in `llm-engine/src/main/cpp/llama.cpp`, with only the parts needed.

## Signed release (after the device test pass)
1. Create your signing key once, on your own PC:
   ```powershell
   powershell -ExecutionPolicy Bypass -File scripts\create-release-key.ps1
   ```
   The key and its passwords go to `%USERPROFILE%\.mindroid-keys`, outside the project and outside OneDrive. **Back up that folder privately.** Without it, future updates can't be installed over the release.
2. Build: `.\gradlew.bat assembleRelease`. Gradle signs it automatically when the key exists.
3. The APK is `app/build/outputs/apk/release/app-release.apk`.

## Project layout
| Module | What it does |
|---|---|
| `:app` | Screens, navigation, view models, floating orb, dependency wiring |
| `:core` | Shared contracts: chat, screen, tasks, settings, activity log, models |
| `:design-system` | Theme (Obsidian × Titanium × Arctic Cyan), motion, components, the 3D orb |
| `:local-storage` | Room (conversations, activity log) and DataStore (settings) |
| `:model-manager` | Pinned, resumable, verified downloads behind a host policy |
| `:voice-engine` | Vosk speech recognition, Android text-to-speech |
| `:llm-engine` | llama.cpp + mtmd through JNI, prompt checkpoints, the speed test |
| `:agent-engine` | Action registry, grammars, planners, task runner, safety policy |
| `:accessibility-engine` | Screen reading, actions and the overlay host |

More: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) · [docs/USER_GUIDE.md](docs/USER_GUIDE.md) · [docs/SECURITY.md](docs/SECURITY.md) · [docs/TEST_PLAN.md](docs/TEST_PLAN.md)

## Licence
MINDROID AI is licensed under the **Apache License 2.0**. See [LICENSE](LICENSE) and [NOTICE](NOTICE).

Third-party parts keep their own licences:
- **llama.cpp:** MIT.
- **Vosk:** Apache 2.0.
- **Qwen3.5 models**, downloaded at your request: Apache 2.0.
- **Sora and Manrope fonts:** SIL OFL 1.1.

The licence texts also ship inside the app.
