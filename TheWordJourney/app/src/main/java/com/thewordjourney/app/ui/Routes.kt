package com.thewordjourney.app.ui

import java.net.URLEncoder

object Routes {
    // Bottom Navigation Tabs (Phase 12)
    const val HOME = "home"
    const val BIBLE = "bible"
    const val PLAN = "plan"
    const val PROGRESS = "progress"
    const val HISTORY = "history"

    // Detail & Workflow Screens
    const val DAILY_UPDATE = "daily_update?prefill={prefill}"
    const val IMPORT_PLAN = "import_plan"
    const val BACKUP = "backup"
    const val SETTINGS = "settings"
    const val READER = "reader/{bookId}/{chapter}?chaptersCsv={chaptersCsv}"

    fun dailyUpdate(prefill: String = ""): String {
        val enc = URLEncoder.encode(prefill, "UTF-8")
        return "daily_update?prefill=$enc"
    }

    fun reader(bookId: Int, chapter: Int, chaptersCsv: String = ""): String {
        val enc = URLEncoder.encode(chaptersCsv, "UTF-8")
        return "reader/$bookId/$chapter?chaptersCsv=$enc"
    }
}
