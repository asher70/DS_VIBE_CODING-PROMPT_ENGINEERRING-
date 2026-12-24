# How I Built VOX – Offline TTS (A Vibe-Coding Case Study)

![Kotlin](https://img.shields.io/badge/Kotlin-1.9.24-7F52FF?style=flat-square&logo=kotlin&logoColor=white) ![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white) ![Sherpa-ONNX](https://img.shields.io/badge/Sherpa--ONNX-v1.13.8-22D3EE?style=flat-square) ![Offline First](https://img.shields.io/badge/100%25%20Offline-Zero%20API%20Keys-10B981?style=flat-square) ![Android](https://img.shields.io/badge/Android-8.0%E2%80%9316%20\(16%20KB%20aligned\)-3DDC84?style=flat-square&logo=android&logoColor=white)

> **No cloud APIs. No subscriptions. No character limits.**  
> This repo documents how I vibe-coded **VOX – Offline TTS** — a real, installable Android Text-to-Speech studio powered by on-device neural voice models (Piper VITS via Sherpa-ONNX) — including every real bug we hit on the way to `v1.1.0`.

---

## Download the APK (v1.1.0)

- **Android Release APK (293.2 MB, `arm64-v8a` \+ `armeabi-v7a`, 16 KB page-aligned):**  
  [Download `VOX-Offline-TTS-v1.1.0-release.apk` from Google Drive](https://drive.google.com/file/d/1jeU0BTs8l7-1-b50sbLVALhvySyjFqaD/view?usp=drivesdk)

### Quick Phone Install

1. Download `VOX-Offline-TTS-v1.1.0-release.apk` on your Android phone (Android 8.0+).  
2. Tap the file and allow **Install unknown apps** when prompted.  
3. Open **VOX – Offline TTS**, turn on **Airplane Mode**, and generate speech across **14 built-in languages** immediately.

---

## Architecture Diagram

![VOX Offline TTS Architecture](diagrams/vox-architecture.svg)

```mermaid
flowchart TD
    A["User Script (Home / Share Intent / Room Project)"] --> B["TextChunker<br/>(multi-script sentence & punctuation splitter)"]
    B --> C{"Selected Voice Engine"}
    C -->|"Bundled / Downloaded Neural"| D["Sherpa-ONNX v1.13.8<br/>(Piper VITS ONNX + espeak-ng-data)"]
    C -->|"Android System Local"| E["Android TextToSpeech API<br/>(offline device voices only)"]
    D --> F["Per-Chunk WAV Files<br/>(failure isolated + Retry Failed)"]
    E --> F
    F --> G["WavCodec.concatenate<br/>(+180 ms natural pauses)"]
    G --> H{"Pitch != 1.0x?"}
    H -->|Yes| I["PitchShifter<br/>(Hann overlap-add DSP)"]
    H -->|No| J{"Export Format"}
    I --> J
    J -->|WAV| K["Internal Audio + Room History"]
    J -->|MP3| L["Mp3Encoder<br/>(pure-Java jump3r / LAME 3.98.4)"]
    L --> K
    K --> M["Media3 ExoPlayer<br/>(play, pause, stop, replay, seek)"]
    K --> N["MediaStore Export / FileProvider Share"]
```

&nbsp;

---

## The Vibe-Coding Journey (From Prompt to v1.1.0)

![Vibe-Coding Journey Timeline](diagrams/vibe-coding-journey.svg)

Most "vibe-coded" AI demos stop at a pretty UI mockup. My goal was an app that **actually runs offline on a real Android phone** — so every phase included real builds, real JVM tests, real binary inspections, and real-device feedback.

| Step | What Happened | Real Problem Caught | How We Fixed It |
| :---- | :---- | :---- | :---- |
| **1\. Engine Selection** | Evaluated Piper vs forks for Android | `rhasspy/piper` was archived Oct 2025; `OHF-Voice/piper1-gpl` is GPL-3.0 with no Android AAR | Picked **`k2-fsa/sherpa-onnx`** (Apache-2.0, official 16 KB page-aligned Android AAR, runs Piper VITS models) |
| **2\. Dependency Resolution** | Set up Gradle 8.8 \+ AGP 8.5.2 \+ Kotlin 1.9.24 | `repo1.maven.org` returned **HTTP 429** rate limits | Switched Maven Central URL to Google's official mirror (`maven-central.storage-download.googleapis.com/maven2/`) |
| **3\. Offline MP3 Export** | Added pure-Java LAME (`de.sciss:jump3r`) | `LameEncoder` imports **`javax.sound.sampled.AudioFormat`** (doesn't exist on Android\!) \+ `gfc.tag_spec` NPE | Wired core `de.sciss.jump3r.mp3.Lame` classes directly \+ called `id3.id3tag_init(gfp)` before `lame_init_params` |
| **4\. Indic Voice Support** | Checked Telugu, Tamil, Kannada, Bengali, Marathi, Gujarati | Raw HuggingFace Piper `.onnx` files lack Sherpa-ONNX's embedded protobuf metadata | Built streaming `OnnxMetadataWriter.kt` (\<1 KB RAM) \+ `PiperTokenGenerator.kt` — live-tested Telugu (**4.82s in 0.9s\!**) |
| **5\. Real-Phone Boss Fight (`v1.0.0`)** | Installed APK on phone, downloaded **Joe (Medium)** | **`"Neural engine returned empty audio samples."`** on all 10 chunks | Inspected `libsherpa-onnx-jni.so` with `strings` and found **v2.0.4 removed `espeak-ng`\!** Downgraded to **`v1.13.8`** (full `espeak-ng`, 16 KB aligned) and live-tested the exact failing script (**12.85s in 6.0s\!**) |
| **6\. YouTube Copyright Audit** | Asked *"are all voices copyright-free for YT?"* | Auditing all 51 HuggingFace `MODEL_CARD`s caught mislabeled **`CC BY-NC-SA` Non-Commercial** voices (`hfc_female`/`hfc_male`, `ryan`, `pratham`, `alan`) | Fixed all 51 license entries, added **`YT Safe` / `Credit Needed` / `Non-Commercial` / `Verify License`** badges \+ **`YT Safe (No Credit)` filter** \+ **`Copy Credit`** button |
| **7\. Zero-Wait Multi-Language (`v1.1.0`)** | Wanted all major languages offline out of the box | Bundling 16 models raw \+ extracting on startup would slow launch; bundling fp32 Indic models would exceed 800 MB | Compressed **16 int8 voices (14 languages)** with **lazy on-demand extraction**, switched default to **Joe (CC0)**, and added 1-tap **`Install All`** for the remaining 9 languages |

> Full technical postmortem & RTF benchmark numbers: [docs/BUILD\_JOURNAL.md](http://docs/BUILD_JOURNAL.md)

---

## Real Live Synthesis Benchmarks (`sherpa-onnx v1.13.8`, 1 CPU Thread)

| Voice | Language | License | Audio Generated | Wall Time | Real-Time Factor (RTF) |
| :---- | :---- | :---- | :---: | :---: | :---: |
| `en_US-joe-medium-int8` | English (US, M) | CC0 | 12.85 s @ 22 kHz | 6.04 s | **0.47×** (2.1× faster than real-time) |
| `en_US-kristin-medium-int8` | English (US, F) | Public Domain | 3.82 s @ 22 kHz | 2.11 s | **0.55×** |
| `hi_IN-rohan-medium-int8` | Hindi (M) | IndicTTS PDF | 2.71 s @ 22 kHz | 1.68 s | **0.62×** |
| `ml_IN-arjun-medium-int8` | Malayalam (M) | IndicTTS | 2.79 s @ 22 kHz | 1.48 s | **0.53×** |
| `te_IN-padmavathi-medium` *(HF patched)* | Telugu (F) | CC BY 4.0 | 4.82 s @ 22 kHz | 0.94 s | **0.19×** (5.2× faster than real-time) |

---

## Monetized YouTube Safe Voices (No Credit Required)

These voices are strictly **CC0 / Public Domain / Unlicense** — verified against their upstream HuggingFace `MODEL_CARD` files:

- **Built Into v1.1.0 APK (Offline Immediately):**  
  `Joe (Medium)` (en\_US, M, CC0) · `Kristin (Medium)` (en\_US, F, Public Domain) · `Cori (High)` (en\_GB, F, Public Domain) · `Thorsten (Medium)` (de\_DE, M, CC0) · `DaveFX (Medium)` (es\_ES, M, CC0) · `Faber (Medium)` (pt\_BR, M, CC0) · `Paola (Medium)` (it\_IT, F, CC0) · `Chaowen (Medium)` (zh\_CN, M, CC0) · `Dmitri (Medium)` (ru\_RU, M, CC0) · `Gosia (Medium)` (pl\_PL, F, CC0) · `Chitwan (Medium)` (ne\_NP, CC0)  
- **Downloadable in Voice Library:**  
  `Kerstin (Low)` (de\_DE, F, CC0) · `Ald (Medium)` (es\_MX, M, Unlicense)  
- *(Also commercial-friendly under MIT / Apache-2.0: `ur_PK-fasih`, `ur_PK-aegis_female`, `es_MX-claude`.)*

See the complete audited table of all **51 voices**: [docs/YOUTUBE\_VOICE\_LICENSE\_AUDIT.md](http://docs/YOUTUBE_VOICE_LICENSE_AUDIT.md)

---

## 6 Vibe-Coding Lessons From Building This

1. **Always inspect the actual binary, not just the README.** Running `strings` on `libsherpa-onnx-jni.so` found the exact `espeak-ng` removal message in 5 seconds.  
2. **Test third-party Java libraries against Android's missing JDK classes.** Checking `jump3r.jar` for `javax/sound` saved an instant runtime crash.  
3. **Never trust placeholder license labels.** Always fetch and audit the real upstream `MODEL_CARD` files before monetizing anything.  
4. **Write real unit tests for binary codecs.** A 20-line JUnit test verifying the MPEG frame sync header immediately caught the missing `id3tag_init()` call.  
5. **Test on a real phone early.** A screenshot from a single real test exposed the `v2.0.4` bug immediately.  
6. **Balance APK size with lazy extraction.** Compressing `.onnx` assets \+ lazy-extracting bundled voices on first use kept startup under 1 second while shipping 14 languages offline.

---

## Documentation

- [docs/BUILD\_JOURNAL.md](http://docs/BUILD_JOURNAL.md) — full step-by-step engineering log & bugs fixed  
- [docs/ARCHITECTURE\_AND\_LICENSING.md](http://docs/ARCHITECTURE_AND_LICENSING.md) — offline pipeline, privacy guarantees & open-source licenses  
- [docs/YOUTUBE\_VOICE\_LICENSE\_AUDIT.md](http://docs/YOUTUBE_VOICE_LICENSE_AUDIT.md) — full 51-voice YouTube monetization license table  
- [docs/ADDING\_VOICE\_MODELS.md](http://docs/ADDING_VOICE_MODELS.md) — how to add new `sherpa-onnx` or HuggingFace Piper voice models

---

## Tech Stack

- **Language & UI:** Kotlin, Jetpack Compose, Material 3 (Dark & Light themes), Navigation Compose  
- **Offline Neural TTS:** Sherpa-ONNX `v1.13.8` (Apache-2.0, 16 KB page-aligned) \+ Piper VITS models \+ `espeak-ng-data`  
- **System Fallback:** Android `TextToSpeech` API (strictly local voices only)  
- **Audio & Export:** Media3 ExoPlayer, custom PCM WAV codec & Hann overlap-add `PitchShifter`, `de.sciss:jump3r` (pure-Java LAME 3.98.4 MP3 encoder), MediaStore \+ FileProvider  
- **Data & Background:** Room, DataStore Preferences, WorkManager (resumable HTTP `Range` downloads \+ SHA-256 verification), Apache Commons Compress (`.tar.bz2`), OkHttp 4

> *This repo is a build log and explainer. Third-party voice models and open-source components remain under their respective licenses listed in [docs/ARCHITECTURE\_AND\_LICENSING.md](http://docs/ARCHITECTURE_AND_LICENSING.md).*