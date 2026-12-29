#!/usr/bin/env python3
"""
Generates app/src/main/assets/database/word_journey_seed.db directly from:
  1. Room's KSP-exported schema JSON (app/schemas/com.thewordjourney.app.data.db.WordJourneyDatabase/1.json)
  2. Verified public-domain KJV JSON (en_kjv.json: 66 books, 1,189 chapters, 31,102 verses)

Guarantees 100% schema & Room identity hash parity!
"""
import json
import os
import sqlite3
import sys

CANON_CODES = [
    # OT (39)
    ("GEN", "Gen"), ("EXO", "Exod"), ("LEV", "Lev"), ("NUM", "Num"), ("DEU", "Deut"),
    ("JOS", "Josh"), ("JDG", "Judg"), ("RUT", "Ruth"), ("1SA", "1Sam"), ("2SA", "2Sam"),
    ("1KI", "1Kgs"), ("2KI", "2Kgs"), ("1CH", "1Chr"), ("2CH", "2Chr"), ("EZR", "Ezra"),
    ("NEH", "Neh"), ("EST", "Esth"), ("JOB", "Job"), ("PSA", "Ps"), ("PRO", "Prov"),
    ("ECC", "Eccl"), ("SNG", "Song"), ("ISA", "Isa"), ("JER", "Jer"), ("LAM", "Lam"),
    ("EZK", "Ezek"), ("DAN", "Dan"), ("HOS", "Hos"), ("JOL", "Joel"), ("AMO", "Amos"),
    ("OBA", "Obad"), ("JON", "Jonah"), ("MIC", "Mic"), ("NAM", "Nah"), ("HAB", "Hab"),
    ("ZEP", "Zeph"), ("HAG", "Hag"), ("ZEC", "Zech"), ("MAL", "Mal"),
    # NT (27)
    ("MAT", "Matt"), ("MRK", "Mark"), ("LUK", "Luke"), ("JHN", "John"), ("ACT", "Acts"),
    ("ROM", "Rom"), ("1CO", "1Cor"), ("2CO", "2Cor"), ("GAL", "Gal"), ("EPH", "Eph"),
    ("PHP", "Phil"), ("COL", "Col"), ("1TH", "1Thess"), ("2TH", "2Thess"), ("1TI", "1Tim"),
    ("2TI", "2Tim"), ("TIT", "Titus"), ("PHM", "Phlm"), ("HEB", "Heb"), ("JAS", "Jas"),
    ("1PE", "1Pet"), ("2PE", "2Pet"), ("1JN", "1John"), ("2JN", "2John"), ("3JN", "3John"),
    ("JUD", "Jude"), ("REV", "Rev"),
]


def main():
    if len(sys.argv) != 4:
        print("Usage: build_kjv_seed_db.py <schema_1.json> <en_kjv.json> <output_db_path>")
        sys.exit(1)

    schema_path, kjv_path, out_db = sys.argv[1], sys.argv[2], sys.argv[3]
    with open(schema_path, "r", encoding="utf-8") as f:
        schema = json.load(f)
    db_info = schema["database"]

    with open(kjv_path, "r", encoding="utf-8-sig") as f:
        kjv = json.load(f)

    assert len(kjv) == 66, f"Expected 66 books, got {len(kjv)}"

    os.makedirs(os.path.dirname(out_db), exist_ok=True)
    if os.path.exists(out_db):
        os.remove(out_db)

    conn = sqlite3.connect(out_db)
    cur = conn.cursor()
    cur.execute("PRAGMA foreign_keys = OFF;")

    # Execute Room-generated CREATE TABLE / CREATE INDEX statements verbatim
    for entity in db_info["entities"]:
        table_name = entity["tableName"]
        ddl = entity["createSql"].replace("${TABLE_NAME}", table_name)
        cur.execute(ddl)
        for idx in entity.get("indices", []):
            idx_ddl = idx["createSql"].replace("${TABLE_NAME}", table_name)
            cur.execute(idx_ddl)

    # Room master table + identity hash + version
    cur.execute("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
    cur.execute(
        "INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, ?)",
        (db_info["identityHash"],),
    )
    cur.execute(f"PRAGMA user_version = {db_info['version']};")

    # Populate BibleBook, BibleChapter, BibleVerse
    books_rows = []
    chapters_rows = []
    verses_rows = []

    ot_ch = 0
    nt_ch = 0

    for i, book in enumerate(kjv):
        book_id = i + 1
        code, abbr = CANON_CODES[i]
        testament = "OT" if book_id <= 39 else "NT"
        name = book["name"]
        ch_count = len(book["chapters"])
        if testament == "OT":
            ot_ch += ch_count
        else:
            nt_ch += ch_count

        books_rows.append((book_id, code, name, testament, ch_count, book_id, abbr))
        for ci, verses in enumerate(book["chapters"], start=1):
            cid = f"{code}-{ci:03d}"
            chapters_rows.append((cid, book_id, ci, testament, len(verses)))
            for vi, text in enumerate(verses, start=1):
                vid = book_id * 1_000_000 + ci * 1_000 + vi
                verses_rows.append((vid, cid, book_id, ci, vi, text.strip()))

    assert ot_ch == 929, f"OT chapter count mismatch: {ot_ch}"
    assert nt_ch == 260, f"NT chapter count mismatch: {nt_ch}"
    assert len(chapters_rows) == 1189, f"Total chapters mismatch: {len(chapters_rows)}"
    assert len(verses_rows) == 31102, f"Total verses mismatch: {len(verses_rows)}"

    cur.executemany(
        "INSERT INTO bible_books (id, canonicalCode, name, testament, chapterCount, bookOrder, abbreviation) VALUES (?,?,?,?,?,?,?)",
        books_rows,
    )
    cur.executemany(
        "INSERT INTO bible_chapters (canonicalId, bookId, chapterNumber, testament, verseCount) VALUES (?,?,?,?,?)",
        chapters_rows,
    )
    cur.executemany(
        "INSERT INTO bible_verses (id, chapterCanonicalId, bookId, chapterNumber, verseNumber, text) VALUES (?,?,?,?,?,?)",
        verses_rows,
    )

    # Default singleton settings row
    cur.execute(
        """
        INSERT INTO user_settings (
            id, themeMode, readerFontSizeSp, readerLineSpacing, readerMode,
            weeklyGoalDays, dailyTargetChapters, reminderEnabled, reminderHour,
            reminderMinute, reminderDaysMask, reminderSoundEnabled, lastBackupAtEpochMs,
            backupReminderDays, activePlanId, updatedAtEpochMs
        ) VALUES (1, 'SYSTEM', 18.0, 1.6, 'FOLLOW_APP', 6, 3, 0, 6, 30, 127, 1, NULL, 7, NULL, 0)
        """
    )

    cur.execute("PRAGMA foreign_keys = ON;")
    conn.commit()

    # Run integrity check before closing
    ic = cur.execute("PRAGMA integrity_check;").fetchall()
    fk = cur.execute("PRAGMA foreign_key_check;").fetchall()
    conn.execute("VACUUM;")
    conn.close()

    assert ic == [("ok",)], f"SQLite integrity check failed: {ic}"
    assert fk == [], f"SQLite FK check failed: {fk}"
    size_mb = os.path.getsize(out_db) / (1024 * 1024)
    print(f"Built {out_db} ({size_mb:.2f} MB) — 66 books, {ot_ch} OT / {nt_ch} NT chapters, {len(verses_rows)} KJV verses. Hash={db_info['identityHash']}")


if __name__ == "__main__":
    main()
