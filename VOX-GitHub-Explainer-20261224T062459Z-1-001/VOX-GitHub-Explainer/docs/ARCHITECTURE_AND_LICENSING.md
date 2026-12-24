# Architecture, Privacy & Licensing (v1.1.0)

## Offline Synthesis Pipeline

1. **Text Input** — Home script editor, shared plain text (`ACTION_SEND`), or saved Room project.
2. **`TextChunker`** — Splits long narration scripts at paragraph and sentence boundaries while preserving abbreviations (`Dr.`, `Mr.`, `U.S.`), decimals (`3.14`), and multi-script terminators (`. ! ? । ॥ ؟ 。 ！ ？`).
3. **`TtsEngineManager`** — Runs synthesis strictly locally on `Dispatchers.Default`:
   - **Neural Voices (`BUNDLED_NEURAL` / `DOWNLOADABLE_NEURAL`):** Runs **`SherpaOnnxEngine` (`sherpa-onnx v1.13.8` with built-in `espeak-ng`)** under a **single-loaded-model mutex**. Previous native model memory is always released before loading another.
   - **System Voices (`ANDROID_SYSTEM`):** Runs `SystemTtsEngine` (`TextToSpeech.synthesizeToFile`), rejecting voices that report `isNetworkConnectionRequired == true`.
4. **Lazy Bundled Extraction** — All 16 pre-bundled voices (14 languages) are registered immediately in Room on first launch, while only `espeak-ng-data.zip` and the default voice (`en_US-joe-medium-int8`) extract at startup. Other bundled voices extract on demand in `<300 ms`.
5. **Failure Isolation & Retry** — Each chunk writes its own temporary `.wav`. Failed chunks can be retried individually without re-synthesizing completed chunks.
6. **Post-Processing:**
   - `WavCodec.concatenate()` joins chunks with a 180 ms natural pause.
   - `PitchShifter` (Hann-window overlap-add + linear resampling) preserves pitch settings in exported neural files.
   - `Mp3Encoder` encodes 128 kbps mono MP3 offline via pure-Java `de.sciss:jump3r` core LAME classes.
7. **Storage & Playback** — Stored in `filesDir/audio/`, indexed in Room (`audio_outputs`), played via **Media3 ExoPlayer**, and exported to `Music/VOX` or `Downloads/VOX` via Scoped Storage `MediaStore` (zero legacy storage permissions).

## Privacy Guarantees

- **Zero network requests during synthesis, playback, project editing, or export.**
- `INTERNET` permission is strictly used by `ModelDownloadWorker` when the user taps **Download** or **Install All** in Voice Library.
- No telemetry, analytics SDKs, or cloud API keys.

## Third-Party Licensing

| Component | License | Usage |
| :--- | :--- | :--- |
| Sherpa-ONNX `v1.13.8` (`k2-fsa/sherpa-onnx`) | Apache-2.0 | Native offline TTS engine (includes `espeak-ng`, 16 KB page-aligned) |
| ONNX Runtime (inside Sherpa-ONNX AAR) | MIT | Tensor execution runtime |
| eSpeak NG data (`espeak-ng-data`) | GPL-3.0 | Text-to-phoneme dictionaries |
| Piper VITS voice models | Per-model (see [YOUTUBE_VOICE_LICENSE_AUDIT.md](YOUTUBE_VOICE_LICENSE_AUDIT.md)) | Neural voice weights |
| `de.sciss:jump3r` (LAME 3.98.4 Java port) | LGPL-2.1 | Pure-Java offline MP3 encoding |
| AndroidX Compose, Media3, Room, WorkManager, DataStore | Apache-2.0 | UI, playback, database, downloads, preferences |
| Apache Commons Compress & OkHttp 4 | Apache-2.0 | `.tar.bz2` extraction & resumable HTTP downloads |
| `kotlinx.serialization` & Coroutines | Apache-2.0 | JSON parsing & async concurrency |

> **Distribution Note:** Because `espeak-ng-data` is GPL-3.0 and `jump3r` is LGPL-2.1, comply with source-availability and attribution notices if distributing modified binaries commercially.
