# Database Schema & Migration Documentation

**Database Name:** `word_journey.db`  
**Engine:** SQLite via AndroidX Room (`2.6.1`)  
**Current Schema Version:** `1` (`exportSchema = true`, exported to `app/schemas/com.thewordjourney.app.data.db.WordJourneyDatabase/1.json`)  
**Foreign Keys:** Enabled (`PRAGMA foreign_keys = ON`)  
**Pre-packaged Offline Asset:** `app/src/main/assets/database/word_journey_seed.db`

---

## Core Architectural Principles

1. **Single Authoritative Completion Record:** Every Bible chapter has an immutable canonical ID (`GEN-001`, `JER-035`, `PSA-119`, `REV-022`). `completed_chapters` uses `chapterCanonicalId` as its primary key — duplicate completion rows are physically impossible.
2. **Plan Completion ≠ Bible Completion:** `reading_assignments` store scheduled readings; an assignment is considered **Completed** dynamically when every required full-chapter `reading_reference_segments` entry exists in `completed_chapters`.
3. **Partial Reading Separation:** `partial_verse_progress` tracks verse ranges (e.g., `Jeremiah 35:1-19`). It never inserts into `completed_chapters` and never increases OT/NT/Entire Bible percentages.
4. **Consistency Separation:** `daily_consistency` is computed solely from actual `reading_sessions` rows. Missing days never modify or reset a reading plan, and un-dated imports never fabricate daily streaks.
5. **Non-Destructive Versioning:** `reading_plan_versions` stores immutable snapshots of each imported Word document so users can compare changes or revert to an earlier version without erasing history, notes, or additional chapters.

---

## Entity Overview (16 Tables)

| # | Table | Primary Key | Foreign Keys / Constraints | Purpose |
|---|---|---|---|---|
| 1 | `bible_books` | `id` (1..66) | UNIQUE(`canonicalCode`, `bookOrder`, `name`) | 39 OT + 27 NT canonical books |
| 2 | `bible_chapters` | `canonicalId` | FK → `bible_books(id)`, UNIQUE(`bookId`, `chapterNumber`) | 929 OT + 260 NT = 1,189 chapters |
| 3 | `bible_verses` | `id` | FK → `bible_chapters`, `bible_books`, UNIQUE(`chapterCanonicalId`, `verseNumber`) | 31,102 authentic KJV verses |
| 4 | `reading_plans` | `id` (UUID) | Index(`isActive`) | Logical reading plan container |
| 5 | `reading_plan_versions` | `id` (UUID) | FK → `reading_plans` CASCADE, UNIQUE(`planId`, `versionNumber`) | Immutable imported plan snapshots |
| 6 | `reading_assignments` | `id` (UUID) | FK → `reading_plan_versions` CASCADE, UNIQUE(`planVersionId`, `readingNumber`) | Numbered/dated reading entries |
| 7 | `reading_reference_segments` | `id` (UUID) | FK → `reading_assignments` CASCADE, `bible_books`, `bible_chapters` | Exact non-gap scripture segments |
| 8 | `completed_chapters` | `chapterCanonicalId` | FK → `bible_chapters`, `bible_books`, UNIQUE(`bookId`, `chapterNumber`) | Authoritative chapter completions + `timesRead` |
| 9 | `partial_verse_progress` | `id` (UUID) | FK → `bible_chapters`, `bible_books`, `reading_sessions` SET_NULL | Verse-level partial reads |
| 10 | `reading_sessions` | `id` (UUID) | Indexes(`sessionDate`, `timestampEpochMs`) | Individual reading session events |
| 11 | `daily_consistency` | `date` (`YYYY-MM-DD`) | — | Per-day habit summary |
| 12 | `reading_notes` | `id` (UUID) | FK → `bible_chapters` SET_NULL | Notes on chapters, verses, plans, sessions |
| 13 | `verse_bookmarks` | `id` (UUID) | FK → `bible_chapters`, `bible_books`, UNIQUE(`chapterCanonicalId`, `verseNumber`) | Bookmarks & highlights |
| 14 | `user_settings` | `id` (= 1) | Singleton | Theme, reader typography, goals, reminders |
| 15 | `backup_metadata` | `id` (UUID) | Index(`createdAtEpochMs`) | Export/restore log with SHA-256 |
| 16 | `audit_logs` | `id` (UUID) | Index(`timestampEpochMs`) | Audit trail for imports & corrections |

---

## Migration Strategy

- All future schema changes **must** add explicit `Migration(oldVersion, newVersion)` objects in `WordJourneyDatabase.ALL_MIGRATIONS`.
- Destructive fallback (`fallbackToDestructiveMigration()`) is intentionally **omitted** so user reading history can never be silently wiped on app upgrades.
- Room exports every schema JSON into `app/schemas/com.thewordjourney.app.data.db.WordJourneyDatabase/<version>.json` for automated migration testing via `androidx.room:room-testing`.
- Regenerating the pre-packaged KJV seed asset after any v1 schema adjustment is deterministic:
  ```bash
  python3 scripts/build_kjv_seed_db.py \
    app/schemas/com.thewordjourney.app.data.db.WordJourneyDatabase/1.json \
    path/to/en_kjv.json \
    app/src/main/assets/database/word_journey_seed.db
  ```
