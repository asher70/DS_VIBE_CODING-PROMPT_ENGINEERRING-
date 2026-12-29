# The Word Journey

> **A private, 100% offline-first Android Bible reading, consistency, and progress management app with complete bundled KJV Scripture and offline Read Aloud.**

![Platform](https://img.shields.io/badge/Platform-Android%208.0%2B%20(API%2026–35)-1E4332)
![Language](https://img.shields.io/badge/Kotlin-2.0.21-B68D40)
![UI](https://img.shields.io/badge/Jetpack%20Compose-Material%203-2E6F4E)
![Database](https://img.shields.io/badge/Room%20SQLite-16%20Tables-3D6E8F)
![Offline](https://img.shields.io/badge/Network-Zero%20INTERNET%20Permission-1E4332)
![Version](https://img.shields.io/badge/Release-v1.1.0%20(code%202)-B68D40)

---

## Download APK (Private Google Drive)

- **Latest Build (`v1.1.0`, `versionCode 2`, 28.8 MB):** [Download `TheWordJourney-v1.1.0-debug.apk`](https://drive.google.com/file/d/1ogWNOS68PHjt_6pq7MFgZnm9ol0iRCuw/view?usp=drivesdk)
- **Project Folder (Private):** [Open **The Word Journey** in Google Drive](https://drive.google.com/drive/folders/1Rb_vI9phKD1NqexDFedhI2KnIbJ0I9-l)
- **SHA-256 (`app-debug.apk` v1.1.0):** `a3954db1b36e5750a94327910e4136b6c4c5aa6ea2e7045cf385bf25ab858c8d`
- **Install:** Download the `.apk` on Android 8.0+ and tap to install (debug-signed for personal sideloading; allow installing from your file manager/Drive if prompted). `v1.1.0` upgrades cleanly over `v1.0.0` while preserving all local data.

> **Privacy Notice:** Both the app and this Google Drive folder are kept **strictly private** by default. Do not change folder sharing to "Anyone with the link" unless you intentionally want to share your files. See [PRIVACY.md](PRIVACY.md).

---

## Three Independent, Connected Capabilities

1. **Reading Plan & Portability:** Import `.docx`, `.doc`, `.pdf`, or `.txt` schedules (numbered or date-grouped, tables, checkboxes, keywords, bold/uncertain detection). Reconstruct exact progress on a **brand-new phone** directly from an updated Word document or encrypted ZIP backup — without depending on an old device database.
2. **Consistency & Habit Tracker:** Daily streak, longest streak, grace window, flexible weekly targets (3–7 or custom 1–7 days/week), monthly heatmap calendar (Green: Planned, Blue: Additional, Yellow: Partial, Red: Missed scheduled day, Grey: None), catch-up mode (never resets your schedule), and offline WorkManager reminders.
3. **Bible Completion & Offline KJV + Read Aloud:** Complete **King James Version** (66 books, **929 OT**, **260 NT**, **1,189 total chapters**, **31,102 verses**) bundled inside SQLite — plus **100% offline Read Aloud** (Android `TextToSpeech` with offline English voice filtering) per verse, from any verse onward, or full chapters/assignments with pause/resume, prev/next, speed control (`0.8×–1.5×`), active-verse highlight, and auto-scroll.

---

## Architecture & Visual Diagrams

All diagrams are provided both as standalone high-resolution images in [`diagrams/`](diagrams/) and as inline Mermaid in [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md).

| Diagram | Preview / File | What It Shows |
|---|---|---|
| **Offline-First Architecture** | [`diagrams/architecture-overview.png`](diagrams/architecture-overview.png) · [SVG](diagrams/architecture-overview.svg) | Compose UI tabs, engine/repository layer, local Room/DataStore/TTS/SAF storage, and blocked network boundary |
| **Portability & New-Phone Recovery** | [`diagrams/data-portability-flow.png`](diagrams/data-portability-flow.png) · [SVG](diagrams/data-portability-flow.svg) | Scenarios A (first install), B (new phone), C (encrypted ZIP backup/restore), and D (plan version diff & rollback) |
| **16-Table Room ER Diagram** | [`diagrams/database-er-diagram.png`](diagrams/database-er-diagram.png) · [SVG](diagrams/database-er-diagram.svg) | Canonical Bible tables, plan versioning, authoritative chapter completion vs partial verses, sessions, notes & audit |

---

## Feature Highlights

- **Strict Bible Reference Parser (`BibleReferenceParser`):** Validates all 66 canonical books, exact chapter counts, and KJV verse counts. Supports ranges (`Jeremiah 35-37`), comma lists (`Jeremiah 45,46,47`), multi-book semicolons/newlines (`Jeremiah 35-37; Isaiah 1-3`), common misspellings, and **partial verse references** (`Jeremiah 35:1-19`) without marking full chapters complete or filling skipped gaps (`Jeremiah 38–44`).
- **Intelligent Document Importer (`DocumentExtractor` + `ReadingPlanImporter`):** Reads `.docx` (paragraphs, tables, headers/footers/comments, `w14:checkbox`, bold/strikethrough), `.doc` (pure-Kotlin OLE2 CFBF + fallback), `.pdf` (offline `pdfbox-android`), and `.txt` (UTF-8/BOM/UTF-16). Flags uncertain items, offers `"I have completed readings up to:"` cutoff setup, supports non-sequential toggles, and diffs updated versions while preserving existing notes, dates, and extra chapters.
- **Portable Encrypted Backups (`BackupEngine`):** Versioned JSON inside a `.zip` archive (`manifest.json` + `payload.json` / `payload.enc`), SHA-256 tamper verification, schema version compatibility check, duplicate detection, optional **PBKDF2WithHmacSHA256 (120,000 iterations) + AES-256-GCM** encryption, and automatic local backup reminders.
- **Offline KJV Reader (`BibleReaderScreen`):** Multi-chapter assignment view, adjustable font size and line spacing, Light/Sepia/Dark reading modes, verse bookmarks, 4 highlight colors, personal notes, Copy, Share, offline full-text search, **ModalBottomSheet** verse actions, and **offline Text-to-Speech Read Aloud**.
- **Built-In Data Integrity Audit:** Live in-app audit (`Settings → Run Check`) verifying 66 books / 929 OT / 260 NT / 1,189 chapters / 31,102 verses, zero duplicate completions, valid schedule segments, partial-verse separation, and session-backed consistency.

---

## Documentation Index

| Document | Contents |
|---|---|
| [`PRIVACY.md`](PRIVACY.md) | Offline-first privacy policy, zero-network permission proof, encryption details, and Drive privacy guidance |
| [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) | System layers, package layout, data integrity rules, and Mermaid diagrams |
| [`docs/DATABASE_SCHEMA.md`](docs/DATABASE_SCHEMA.md) | All 16 Room SQLite tables, foreign keys, unique constraints, and non-destructive migration policy |
| [`docs/BACKUP_RESTORE_GUIDE.md`](docs/BACKUP_RESTORE_GUIDE.md) | Step-by-step ZIP backup, encryption, restore, and Word-document new-phone recovery |
| [`docs/KJV_ATTRIBUTION.md`](docs/KJV_ATTRIBUTION.md) | KJV 1769 Oxford standard source, public-domain status, and UK Crown Copyright note |
| [`LICENSE`](LICENSE) | MIT License (application source code; Scripture text rights listed separately) |

---

## Privacy & Permissions Audit

Verified against the compiled `app-debug.apk` via `aapt2 dump permissions`:

- **NO** `android.permission.INTERNET` (explicitly stripped via `tools:node="remove"`)
- **NO** `android.permission.ACCESS_NETWORK_STATE`
- **NO** Firebase, Supabase, analytics SDKs, crash telemetry, ads, or remote APIs
- `android:allowBackup="false"` and cloud backup excluded via `data_extraction_rules.xml`
- Only requested permissions: `POST_NOTIFICATIONS` (optional local reminders), `RECEIVE_BOOT_COMPLETED` (reschedule local reminders), plus WorkManager internal permissions (`WAKE_LOCK`, `FOREGROUND_SERVICE`, `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`).

---

## Build & Run Automated Tests

**Requirements:** JDK 17 or 21, Android SDK (`compileSdk 35`, `build-tools 35.0.0`), Python 3 (only if regenerating the KJV seed DB).

```bash
# Optional: regenerate pre-packaged offline KJV SQLite seed DB from Room schema + KJV JSON
python3 scripts/build_kjv_seed_db.py \
  app/schemas/com.thewordjourney.app.data.db.WordJourneyDatabase/1.json \
  /path/to/en_kjv.json \
  app/src/main/assets/database/word_journey_seed.db

# Run all JVM + Robolectric + Room + Parser + Import + Backup + Compose UI tests (34/34 passing)
./gradlew :app:testDebugUnitTest

# Optional: run real-file docx import test against your own local document
SAMPLE_DOCX_PATH=/path/to/your_plan.docx ./gradlew :app:testDebugUnitTest --tests "*.DocumentImportTest"

# Assemble debug APK
./gradlew :app:assembleDebug

# Run on-device / emulator instrumentation tests
./gradlew :app:connectedDebugAndroidTest
```

### Verified Test Suite (`v1.1.0`)

| Suite | Passed | Scope |
|---|---|---|
| `BibleReferenceParserTest` | 10 / 10 | Ranges, lists, gaps, multi-book, partial verses, invalid & ambiguous rejection |
| `DocumentImportTest` | 5 / 5 | Real/synthetic `.docx` checkboxes & tables, UTF-8 BOM `.txt`, PDF, legacy `.doc` |
| `ConsistencyCalculatorTest` | 5 / 5 | Streaks, grace window, multi-session days, missed days, custom weekly goals, ETAs |
| `DatabaseProgressBackupRecoveryTest` | 7 / 7 | Scenarios A–D, encrypted ZIP backup/restore, checksum/version rejection, audit |
| `KjvSpeechFormatterTest` | 3 / 3 | Full/continuation speech formatting and rate cycling (`0.8×–1.5×`) |
| `OfflineKjvDatabaseTest` | 2 / 2 | Pre-packaged 6.08 MB SQLite KJV asset (31,102 verses), offline search, Verse of the Day |
| `UiNavigationComposeTest` | 2 / 2 | 5-tab navigation, Daily Update flow, KJV Reader top-bar & bottom-sheet Read Aloud |
| **Total** | **34 / 34** | **0 failures, 0 errors, 0 skipped** |

---

## Project Layout

```text
TheWordJourney/
├── app/
│   ├── schemas/                  # Exported Room schema JSON (1.json)
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── assets/
│       │   │   ├── bible/kjv_attribution.txt
│       │   │   └── database/word_journey_seed.db
│       │   └── java/com/thewordjourney/app/
│       │       ├── audio/        # Offline KjvTtsController & KjvSpeechFormatter
│       │       ├── data/         # analytics, backup, db, importer, model, parser, reminders, repository
│       │       └── ui/           # components, screens, theme, Routes
│       ├── test/                 # 34 JVM + Robolectric + Compose tests
│       └── androidTest/          # Hardware/emulator instrumentation tests
├── diagrams/                     # Architecture, portability flow & ER diagrams (SVG + PNG)
├── docs/                         # ARCHITECTURE, DATABASE_SCHEMA, BACKUP_RESTORE_GUIDE, KJV_ATTRIBUTION
├── scripts/build_kjv_seed_db.py  # Deterministic Room-compatible KJV SQLite generator
├── LICENSE
├── PRIVACY.md
└── README.md
```
to download apk go to phone and install apk:https://drive.google.com/file/d/1ogWNOS68PHjt_6pq7MFgZnm9ol0iRCuw/view?usp=sharing
---

## Known Limitations
- **Physical device / emulator checks:** Headless builds verify DB, parsing, backups, KJV SQLite loading, and Compose navigation via Robolectric; run `connectedDebugAndroidTest` and manual audio/SAF/notification checks on your phone.
- **TTS voices:** Offline Read Aloud uses Android's installed speech engine; ensure an offline English voice is downloaded under **Settings → Text-to-speech output**.
- **Legacy `.doc` & scanned PDFs:** Binary `.doc` extraction preserves text with limited checkbox/formatting fidelity (review in preview). Image-only scanned PDFs require external OCR.
- **Debug signing:** `app-debug.apk` is debug-signed for personal sideloading; generate a release keystore before publishing to any app store.
