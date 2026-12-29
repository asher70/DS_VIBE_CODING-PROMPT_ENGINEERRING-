package com.thewordjourney.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        BibleBook::class,
        BibleChapter::class,
        BibleVerse::class,
        ReadingPlan::class,
        ReadingPlanVersion::class,
        ReadingAssignment::class,
        ReadingReferenceSegment::class,
        CompletedChapter::class,
        PartialVerseProgress::class,
        ReadingSession::class,
        DailyConsistency::class,
        ReadingNote::class,
        VerseBookmark::class,
        UserSettings::class,
        BackupMetadata::class,
        AuditLog::class
    ],
    version = 1,
    exportSchema = true
)
abstract class WordJourneyDatabase : RoomDatabase() {
    abstract fun bibleDao(): BibleDao
    abstract fun planDao(): PlanDao
    abstract fun progressDao(): ProgressDao
    abstract fun sessionDao(): SessionDao
    abstract fun annotationDao(): AnnotationDao
    abstract fun systemDao(): SystemDao

    companion object {
        const val DB_NAME = "word_journey.db"
        const val SEED_ASSET_PATH = "database/word_journey_seed.db"
        const val SCHEMA_VERSION = 1

        /**
         * Example forward migration placeholder documenting the strict non-destructive
         * migration policy. Real future schema versions add explicit MIGRATION_1_2, etc.
         */
        val ALL_MIGRATIONS: Array<Migration> = emptyArray()

        @Volatile
        private var INSTANCE: WordJourneyDatabase? = null

        fun getInstance(context: Context): WordJourneyDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }

        fun buildDatabase(context: Context): WordJourneyDatabase {
            val builder = Room.databaseBuilder(
                context,
                WordJourneyDatabase::class.java,
                DB_NAME
            )
            // Use pre-packaged offline KJV database when present in assets.
            val hasSeedAsset = try {
                context.assets.open(SEED_ASSET_PATH).use { true }
            } catch (_: Exception) {
                false
            }
            if (hasSeedAsset) {
                builder.createFromAsset(SEED_ASSET_PATH)
            }
            return builder
                .addMigrations(*ALL_MIGRATIONS)
                .addCallback(object : Callback() {
                    override fun onOpen(db: SupportSQLiteDatabase) {
                        super.onOpen(db)
                        db.execSQL("PRAGMA foreign_keys = ON")
                    }
                })
                .build()
        }

        fun buildInMemory(context: Context): WordJourneyDatabase {
            return Room.inMemoryDatabaseBuilder(context, WordJourneyDatabase::class.java)
                .allowMainThreadQueries()
                .addCallback(object : Callback() {
                    override fun onOpen(db: SupportSQLiteDatabase) {
                        super.onOpen(db)
                        db.execSQL("PRAGMA foreign_keys = ON")
                    }
                })
                .build()
        }
    }
}
