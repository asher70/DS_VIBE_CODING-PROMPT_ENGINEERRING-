# Backup, Restore & New-Phone Recovery Guide

**The Word Journey** stores 100% of your data locally with **zero cloud uploads** and **no `INTERNET` permission**. Two independent portability mechanisms guarantee you never lose your reading position:

---

## Method 1: Full Local ZIP Backup (Recommended)

A `.zip` backup preserves your **entire** reading history:
- Active and previous reading plans & version snapshots
- Reading sequence & segments
- Unique completed chapters & re-read counts
- Partial verse progress
- All daily reading sessions (with dates, durations, notes)
- Reading notes, verse bookmarks & highlight colors
- Daily consistency heatmap & streak history
- Settings & reminder preferences
- Audit logs

### Archive Structure
- `manifest.json` — format version, DB schema version, record counts, SHA-256 checksum, optional KDF/IV metadata
- `payload.json` (unencrypted) **or** `payload.enc` (optional **PBKDF2WithHmacSHA256** 120,000 iterations + **AES-256-GCM** encrypted payload)

### Exporting
1. Open **Backup & New-Phone Restore** (save icon on Home top bar, or via **Settings**).
2. Optionally toggle **Encrypt backup with password (AES-256-GCM)** and enter a passphrase.
3. Tap **Export Local Backup (.zip)** and save via Android's Storage Access Framework to Downloads, SD card, USB drive, or your preferred personal storage folder.

### Restoring on a New Phone
1. Install **The Word Journey** on the new phone.
2. Open **Restore Backup** from the Home card (or **Settings → Backup / Restore**).
3. Select your `.zip` archive.
4. If encrypted, enter the password to unlock and verify the **SHA-256 checksum**.
5. Review the preview (counts, duplicate check, and **Next pending reading after restore**).
6. Choose **Clean restore** (recommended on a fresh device) or leave unchecked to merge safely without duplicating chapters or sessions.
7. Tap **Confirm & Restore Backup**.

---

## Method 2: Recovering Directly From Your Word Document (.docx / .doc / .pdf / .txt)

Even without a ZIP backup, your original reading-plan document reconstructs your schedule and progress:
1. Install **The Word Journey** on the new phone.
2. Tap **Import Plan** and pick your latest Word document.
3. The app extracts all numbered or date-grouped entries, checkboxes (`[x]`, `☑`, `✓`), completion keywords (`Completed`, `Done`, `Read`), and flags any uncertain formatting (`bold`, `*`, or conflicting marks) for confirmation.
4. If the document does not contain explicit completion marks (e.g., a dated reading log), enter your last completed entry in **"I have completed readings up to:"** (for example, `15` marks Readings 1–15 done and sets Reading `16` as next) or toggle individual readings manually.
5. For date-grouped logs, optionally check **"Also record dated completed readings into History & Consistency Calendar"** if those entries reflect actual past reading days.
6. Tap **Confirm & Save Reading Plan**.

### Updating an Existing Plan With a Newer Word Document
When you import a newer version of the same reading plan:
- The app compares old and new versions and displays newly completed, already completed, newly added, and conflicting entries.
- Your existing reading notes, completion dates, and extra chapters read outside the schedule are **preserved**.
- Previous versions remain accessible under **My Plan → Version History**.

---

## Troubleshooting Validation Errors
- **SHA-256 checksum mismatch:** The ZIP file was truncated, corrupted, or edited outside the app. Export or copy an intact copy.
- **Incompatible backup version:** Update **The Word Journey** to a version supporting that backup format.
- **Incorrect password:** Re-enter the exact passphrase used during export.
