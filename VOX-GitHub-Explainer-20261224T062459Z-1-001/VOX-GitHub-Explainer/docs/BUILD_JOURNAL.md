# Build Journal: Debugging & Shipping VOX – Offline TTS

This journal records the real engineering decisions, errors, and breakthroughs while building **VOX – Offline TTS** from `v1.0.0` to `v1.1.0` using vibe coding.

---

## Phase 1 — Environment & Engine Evaluation

Available toolchain on the Linux build VM:
- **OpenJDK 21**, **Android SDK 34/35/36**, **Build-Tools 35.0.0**, **Gradle 8.8**
- No Android NDK preinstalled → prebuilt `.aar` / pure-Java libraries were critical.

### Why Sherpa-ONNX instead of raw Piper?
- `rhasspy/piper` was archived read-only on **October 6, 2025**.
- `OHF-Voice/piper1-gpl` is actively maintained, **but** is licensed `GPL-3.0-or-later` and requires manual NDK/CMake cross-compilation of `espeak-ng` + `onnxruntime`.
- `k2-fsa/sherpa-onnx` is **Apache-2.0**, ships prebuilt Android `.aar` binaries with **16 KB page-aligned** `.so` files (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`), and runs Piper VITS models offline via a clean Kotlin `OfflineTts` API.

---

## Bug #1 — Maven Central HTTP 429 Rate Limit
- **Symptom:** HEAD checks against `repo1.maven.org` returned `HTTP/2 429`.
- **Fix:** Configured `settings.gradle.kts` to use Google's official Maven Central mirror:
  `https://maven-central.storage-download.googleapis.com/maven2/`
- **Result:** Every dependency resolved cleanly with `HTTP 200`.

---

## Bug #2 — `jump3r` Uses `javax.sound.sampled` (Missing on Android)
- **Symptom:** Checking `jump3r-1.0.5.jar` bytecode showed `de.sciss.jump3r.lowlevel.LameEncoder` imports `javax.sound.sampled.AudioFormat`, which does not exist in Android's runtime.
- **Verification:** Scanned every `.class` entry inside `jump3r.jar` — **only `LameEncoder.class`** referenced `javax/sound`.
- **Fix:** Wired the pure-Java LAME core classes (`Lame`, `BitStream`, `Quantize`, `QuantizePVT`, `Takehiro`, `Reservoir`, `PsyModel`, `GainAnalysis`, `Presets`, `VBRTag`, `Version`, `ID3Tag`, `MPGLib`, `Interface`, `Common`) directly in `Mp3Encoder.kt`.

---

## Bug #3 — `NullPointerException: gfc.tag_spec is null`
- **Symptom:** First JUnit run (`WavAndMp3CodecTest.encodesRealPlayableMp3Offline`) failed inside `Lame.lame_init_params(Lame.java:1199)` → `ID3Tag.id3tag_write_v2`.
- **Fix:** Added `gfp.write_id3tag_automatic = false` and `id3.id3tag_init(gfp)` before `lame.lame_init_params(gfp)`.
- **Result:** 11/11 unit tests passed, including MPEG frame sync header verification (`0xFF 0xE0+`).

---

## Bug #4 — Raw HuggingFace Piper Models Missing ONNX Metadata
- **Discovery:** Comparing the tail bytes of a `sherpa-onnx` Piper `.onnx` file vs a raw `rhasspy/piper-voices` `.onnx` file showed Sherpa-ONNX expects ONNX `ModelProto.metadata_props` (protobuf field `14`, wire type `2` = tag `0x72`): `model_type=vits`, `comment=piper`, `language`, `voice`, `has_espeak=1`, `n_speakers`, `sample_rate`.
- **Fix:** Implemented streaming protobuf appending in `OnnxMetadataWriter.kt` (appends ~150 bytes directly to the end of the file without loading the 63 MB model into RAM!) plus `PiperTokenGenerator.kt` to build `tokens.txt` from `*.onnx.json`.
- **Live Proof (`te_IN-padmavathi-medium.onnx`):** Synthesized **4.82 s of 22,050 Hz Telugu audio in 0.935 s (RTF 0.194)**.

---

## Bug #5 (Critical Real-Phone Bug!) — `sherpa-onnx v2.0.4` Dropped `espeak-ng`
- **Symptom:** After installing `v1.0.0` on a physical Android phone and selecting **Joe (Medium)** (`en_US-joe-medium-int8`), every chunk failed with:
  > `Neural engine returned empty audio samples.`
- **Root Cause:** Running `strings libsherpa-onnx-jni.so` on `sherpa-onnx-2.0.4.aar` revealed:
  > `WARNING: --kokoro-lang is deprecated and ignored in sherpa-onnx >= v2.0.0. espeak-ng is no longer used.`
- **Fix:** Replaced `sherpa-onnx-2.0.4.aar` with **`sherpa-onnx-1.13.8.aar`** (still 16 KB page-aligned on all `.so` files, verified with `zipalign -c -P 16 4` and `strings` inside the final APK). Also added smart punctuation normalization (`—`/`–` → `,`, curly quotes → ASCII quotes, zero-width space removal) in `SherpaOnnxEngine.kt`.
- **Live Proof (`sherpa-onnx-v1.13.8-linux-x64-shared`):**
  - **Joe (Medium)** on the exact user test script (`Barcelona`, `Laporta`, `Barça`, `Szczęsny`, `—`): **12.85 s @ 22,050 Hz in 6.037 s (RTF 0.470)**
  - **Kristin (Medium):** **3.82 s @ 22,050 Hz in 2.105 s (RTF 0.551)**
  - **Hindi (Rohan):** **2.71 s @ 22,050 Hz in 1.679 s (RTF 0.620)**
  - **Malayalam (Arjun):** **2.79 s @ 22,050 Hz in 1.484 s (RTF 0.531)**
  - **Telugu (Padmavathi, HF patched):** **4.82 s @ 22,050 Hz in 0.935 s (RTF 0.194)**

---

## Improvement #6 — YouTube Copyright Audit & 16-Voice Offline Bundle (`v1.1.0`)
- Audited all 51 HuggingFace `rhasspy/piper-voices` `MODEL_CARD` files directly.
- Caught mislabeled entries in `v1.0.0` (e.g. `hfc_female`/`hfc_male` are actually `CC BY-NC-SA 4.0`, and `en_GB-alan` is `All Rights Reserved`).
- Added `LicenseTier` (`YT_SAFE`, `CREDIT_NEEDED`, `NON_COMMERCIAL`, `VERIFY_LICENSE`), color-coded badges, `YT Safe (No Credit)` filter chip, and 1-tap `Copy Credit`.
- Switched bundled default voice from `en_US-amy-low-int8` to **`en_US-joe-medium-int8` (CC0, 22 kHz)**.
- Pre-bundled **16 offline neural voices across 14 languages** inside `assets/bundled_models/` (compressed `.onnx` without duplicate `espeak-ng-data/`, extracted lazily on first use).
- Final `v1.1.0` APK: **293.2 MB**, `apksigner verify` OK, `zipalign -c -P 16 4` OK, 11/11 JUnit tests passing, `lintVitalRelease` passing.
