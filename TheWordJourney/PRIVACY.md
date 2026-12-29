# Privacy Policy & Offline Security Guarantee

**Effective Date:** December 2026  
**Application:** **The Word Journey** (`com.thewordjourney.app`)

---

## Summary

**The Word Journey is strictly local-first and offline-only.** Your Bible reading plans, completed chapters, streaks, notes, highlights, bookmarks, and personal documents **never leave your device** unless *you* explicitly export a file using Android's system file picker (Storage Access Framework).

---

## 1. Zero Data Collection & Zero Network Access

- **No `INTERNET` permission:** `android.permission.INTERNET` and `android.permission.ACCESS_NETWORK_STATE` are explicitly removed at manifest merge time (`tools:node="remove"`) and verified absent from the packaged APK via `aapt2 dump permissions`.
- **No servers or cloud backends:** No Firebase, Supabase, remote databases, user accounts, sign-in, or cloud Bible APIs.
- **No analytics, ads, or trackers:** No crash telemetry SDKs, advertising IDs, cookies, or third-party trackers.
- **No automatic Android cloud backup:** `android:allowBackup="false"` and `res/xml/data_extraction_rules.xml` exclude app databases, preferences, and files from automatic OS cloud backups and device-to-device background transfers so your private notes are only moved when *you* choose.

---

## 2. Permissions Used

| Permission | Why It Exists |
|---|---|
| `POST_NOTIFICATIONS` | Optional local offline reading & backup reminders (Android 13+). App works normally if denied. |
| `RECEIVE_BOOT_COMPLETED` | Allows WorkManager to reschedule your optional local reminders after restarting the phone. |
| `WAKE_LOCK` / `FOREGROUND_SERVICE` | Internal WorkManager permissions used exclusively for local background scheduling (no network use). |
| `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | Standard AndroidX internal permission isolating app-local broadcast receivers. |

---

## 3. Local File Access & Document Privacy

- Reading plans (`.docx`, `.doc`, `.pdf`, `.txt`) and backups (`.zip`) are accessed **only** when you pick them through Android's Storage Access Framework (`OpenDocument` / `CreateDocument`).
- Original reading-plan documents are **never modified or uploaded**.
- Text-to-Speech **Read Aloud** uses Android's built-in `TextToSpeech` engine, prefers installed offline voices (`!isNetworkConnectionRequired`), and passes `KEY_FEATURE_NETWORK_SYNTHESIS = "false"`.

---

## 4. Backup Encryption & Integrity

When you export a local `.zip` backup, you may optionally enable password encryption:
- **Key Derivation:** `PBKDF2WithHmacSHA256` with **120,000 iterations** and a random 16-byte salt per backup.
- **Encryption:** **AES-256-GCM** authenticated encryption with a random 12-byte IV.
- **Integrity Check:** **SHA-256** checksum over `payload.json` stored in `manifest.json` and verified prior to restoration.
- **Passphrase Responsibility:** There is no server or password-reset mechanism. Store your backup passphrase safely if encryption is enabled.

---

## 5. Personal Repository & Google Drive Privacy

- Keep any personal Google Drive backup folder set to **Restricted / Private (owner only)**.
- Do **not** commit personal reading-plan `.docx` files, exported `.zip` backups, or personal notes to any public Git repository.
- Automated tests in this repository use synthetic fixtures (and optionally read an external local file only via the `SAMPLE_DOCX_PATH` environment variable) so no personal paths or reading records are embedded in the codebase.

---

## 6. Deleting Your Data

You can remove all local reading history anytime by clearing app storage or uninstalling **The Word Journey** in Android Settings.
