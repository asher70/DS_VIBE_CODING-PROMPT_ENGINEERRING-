# Adding New Languages & Voice Models

VOX supports two zero-code model formats inside `app/src/main/assets/voice_catalog.json`. Both share the single already-bundled `espeak-ng-data` directory on-device to keep storage usage minimal.

## Option 1: Pre-packaged `sherpa-onnx` `.tar.bz2` (Recommended)

Browse verified releases at:
`https://github.com/k2-fsa/sherpa-onnx/releases/tag/tts-models`

Prefer **`-int8`** variants (~20 MB compressed, fast on mobile CPUs, low RAM).

Add an entry to `app/src/main/assets/voice_catalog.json`:

```json
{
  "id": "hi_IN-rohan-medium-int8",
  "name": "Rohan (Medium)",
  "languageCode": "hi_IN",
  "languageName": "Hindi",
  "region": "India",
  "accent": "Standard Hindi (India)",
  "gender": "Male",
  "quality": "medium",
  "sampleRate": 22050,
  "numSpeakers": 1,
  "sourceType": "DOWNLOADABLE_NEURAL",
  "packageFormat": "SHERPA_TAR_BZ2",
  "archiveName": "vits-piper-hi_IN-rohan-medium-int8.tar.bz2",
  "downloadUrl": "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-hi_IN-rohan-medium-int8.tar.bz2",
  "jsonUrl": "",
  "sha256": "<exact-64-char-sha256-hex>",
  "sizeBytes": 21076377,
  "espeakVoice": "hi",
  "license": "Piper Voices / Open Dataset",
  "sampleText": "आज हम एक नई कहानी पूरी तरह ऑफ़लाइन सुनेंगे।",
  "memoryEstimateMb": 120
}
```

When the user downloads this entry:
1. `ModelDownloadWorker` downloads it with HTTP `Range` resume support.
2. Verifies the SHA-256 hash byte-for-byte.
3. Extracts only `*.onnx`, `tokens.txt`, and metadata (skipping duplicate `espeak-ng-data/`).
4. Saves the record into Room `installed_models`.

## Option 2: Direct HuggingFace `rhasspy/piper-voices` `.onnx` + `.onnx.json`

For voices published in `https://huggingface.co/rhasspy/piper-voices` that do not yet have a `sherpa-onnx` archive (for example Telugu, Tamil, Kannada, Bengali, Marathi, Gujarati):

```json
{
  "id": "te_IN-maya-medium",
  "name": "Maya (Medium)",
  "languageCode": "te_IN",
  "languageName": "Telugu",
  "region": "India",
  "accent": "Telugu (India)",
  "gender": "Female",
  "quality": "medium",
  "sampleRate": 22050,
  "numSpeakers": 1,
  "sourceType": "DOWNLOADABLE_NEURAL",
  "packageFormat": "HF_PIPER_ONNX",
  "archiveName": "te_IN-maya-medium.onnx",
  "downloadUrl": "https://huggingface.co/rhasspy/piper-voices/resolve/main/te/te_IN/maya/medium/te_IN-maya-medium.onnx",
  "jsonUrl": "https://huggingface.co/rhasspy/piper-voices/resolve/main/te/te_IN/maya/medium/te_IN-maya-medium.onnx.json",
  "sha256": "",
  "sizeBytes": 63221984,
  "espeakVoice": "te",
  "license": "Piper Voices / Open Dataset",
  "sampleText": "నమస్కారం! నేను మాయ. ఇది పూర్తిగా ఆఫ్‌లైన్ తెలుగు వాయిస్.",
  "memoryEstimateMb": 140
}
```

When downloaded, VOX automatically:
1. Fetches both the `.onnx` weights and `.onnx.json` config.
2. Generates `tokens.txt` from `phoneme_id_map` via `PiperTokenGenerator`.
3. Streams ONNX protobuf `metadata_props` (`model_type=vits`, `comment=piper`, `has_espeak=1`, `voice`, `n_speakers`, `sample_rate`) onto the end of the `.onnx` file via `OnnxMetadataWriter` (uses <1 KB RAM).
4. Points Sherpa-ONNX to the shared `filesDir/espeak-ng-data/` directory.

## Verifying New Entries

Run `gradle testDebugUnitTest` to verify `voice_catalog.json` parses cleanly and check the exact model URL returns HTTP 200. Confirm the target `espeakVoice` dictionary exists inside `espeak-ng-data/lang/`.
