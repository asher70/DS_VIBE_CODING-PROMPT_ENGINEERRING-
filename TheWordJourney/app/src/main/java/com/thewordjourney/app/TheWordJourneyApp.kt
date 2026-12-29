package com.thewordjourney.app

import android.app.Application
import com.thewordjourney.app.data.db.WordJourneyDatabase
import com.thewordjourney.app.data.reminders.ReminderScheduler
import com.thewordjourney.app.data.repository.WordJourneyRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class TheWordJourneyApp : Application() {
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: WordJourneyDatabase by lazy {
        WordJourneyDatabase.getInstance(this)
    }

    val repository: WordJourneyRepository by lazy {
        WordJourneyRepository(database, this)
    }

    override fun onCreate() {
        super.onCreate()
        ReminderScheduler.ensureNotificationChannel(this)
        applicationScope.launch {
            repository.ensureSeedMetadata()
        }
    }
}
