# Architecture Overview — The Word Journey

**The Word Journey** follows a clean, offline-first **Single-Activity + Jetpack Compose + Repository + Room SQLite** architecture with strict separation between:
1. **Reading Plan Schedule** (what sequence you planned and which version you imported)
2. **Bible Chapter Completion** (single authoritative completion record per canonical chapter)
3. **Partial Verse Progress** (never inflates chapter completion percentages)
4. **Daily Consistency & Streaks** (strictly derived from real reading sessions)

Visual PNG/SVG versions of all diagrams live in [`../diagrams/`](../diagrams/).

---

## System Architecture

```mermaid
flowchart TB
    subgraph UI["Presentation Layer — Jetpack Compose (Material 3)"]
        Tabs["5 Bottom Tabs\nHome • Bible • My Plan • Progress • History"]
        Reader["BibleReaderScreen\n(Multi-chapter • ModalBottomSheet • TTS Bar)"]
        Flows["Workflow Screens\nDaily Update • Import Plan • Backup & Restore • Settings"]
    end

    subgraph Core["Repository & Domain Engines (Pure Kotlin / Offline)"]
        Repo["WordJourneyRepository\n(Transactional Coordinator)"]
        Parser["BibleReferenceParser\n(66 Books • Ranges • Partials • Typos)"]
        Importer["DocumentExtractor + ReadingPlanImporter\n(.docx • .doc • .pdf • .txt • Diff Engine)"]
        Backup["BackupEngine\n(ZIP + JSON + SHA-256 + AES-256-GCM)"]
        Analytics["ConsistencyCalculator + IntegrityValidator"]
        TTS["KjvTtsController\n(Offline Voice Filter • Rate 0.8x–1.5x)"]
    end

    subgraph Local["Local Device Storage & Android OS Services"]
        Room["WordJourneyDatabase (Room SQLite)\n16 Normalized Tables + 31,102 KJV Verses"]
        DS["DataStore Preferences"]
        WM["WorkManager\n(Local Reading & Backup Reminders)"]
        SAF["Android Storage Access Framework\n(User-Selected Import / Export Only)"]
        ATTS["Android TextToSpeech\n(On-Device Voices)"]
    end

    UI --> Repo
    Reader --> TTS
    Repo --> Parser
    Repo --> Importer
    Repo --> Backup
    Repo --> Analytics
    Repo --> Room
    Repo --> DS
    Flows --> SAF
    Flows --> WM
    TTS --> ATTS
```

---

## Portability & New-Phone Recovery Flows

```mermaid
flowchart LR
    Doc["Word / PDF / TXT\nReading Plan"] -->|Import & Preview| Importer["ReadingPlanImporter\n(No auto-assumption)"]
    Importer -->|Scenario A: Fresh Install| A["Readings 1–6 Done\nReading 7 Pending"]
    Importer -->|Scenario B: New Phone\nUpdated Doc| B["Readings 1–15 Done\nReading 16 Next"]
    Importer -->|Scenario D: Existing App\nDiff Preview| D["New Version Added\nNotes & Dates Preserved\nRollback Supported"]

    App["WordJourneyDatabase"] -->|Export| Zip["Backup ZIP\nmanifest.json (SHA-256)\npayload.json / .enc"]
    Zip -->|Scenario C: Restore\nAES-256-GCM + Checksum| Clean["Clean / Merged Install\nZero Duplicates\nAudit Logged"]
```

---

## Key Design Decisions

| Concern | Solution | Why |
|---|---|---|
| **Prevent duplicate chapter counts** | `completed_chapters.chapterCanonicalId` PK (`GEN-001`..`REV-022`) | Re-reads create new `reading_sessions` rows and increment `timesRead` without inflating OT/NT/Bible % |
| **Preserve skipped gaps** | Explicit `reading_reference_segments` per assignment | Reading `Jeremiah 35–37` then `45–47` never marks `38–44` complete |
| **Prevent plan-version cascade wipe** | Explicit `@Update updatePlan()` instead of `REPLACE` | SQLite `REPLACE` triggers `ON DELETE CASCADE`; `@Update` safely retains prior `reading_plan_versions` |
| **Keep Verse Actions snappy & idle** | `ModalBottomSheet` instead of `AlertDialog` with `OutlinedTextField` | Avoids upstream Compose `TextField`-in-`Dialog` perpetual recomposition and improves thumb reach |
| **Offline KJV Read Aloud** | `KjvTtsController` with `!isNetworkConnectionRequired` filter | Reads single verses or continuous chapters offline; cleanly shuts down on screen disposal |
| **Zero-network guarantee** | `tools:node="remove"` on `INTERNET` & `ACCESS_NETWORK_STATE` | Verified via `aapt2 dump permissions` on every built APK |
| **Pre-packaged SQLite parity** | `scripts/build_kjv_seed_db.py` consumes Room's exported `1.json` | Guarantees identical DDL, indices, `user_version`, and Room `identityHash` |

---

## Package Structure

- `com.thewordjourney.app.audio` — `KjvTtsController`, `KjvSpeechFormatter`
- `com.thewordjourney.app.data.analytics` — `ConsistencyCalculator`, `IntegrityValidator`
- `com.thewordjourney.app.data.backup` — `BackupEngine` & kotlinx.serialization DTOs
- `com.thewordjourney.app.data.db` — 16 Room entities, 6 DAOs, `WordJourneyDatabase`
- `com.thewordjourney.app.data.importer` — `DocumentExtractor` (`.docx`/`.doc`/`.pdf`/`.txt`), `ReadingPlanImporter`
- `com.thewordjourney.app.data.model` — `BibleCanon` (66 books, exact chapter counts, typo aliases)
- `com.thewordjourney.app.data.parser` — `BibleReferenceParser`
- `com.thewordjourney.app.data.reminders` — `ReminderScheduler`, `DailyReadingReminderWorker`, `BackupReminderWorker`
- `com.thewordjourney.app.data.repository` — `WordJourneyRepository`
- `com.thewordjourney.app.ui.*` — Custom theme, reusable sanctuary components, routes, and all Compose screens
