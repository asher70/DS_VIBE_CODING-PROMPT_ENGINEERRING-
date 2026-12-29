package com.thewordjourney.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.*
import androidx.navigation.navArgument
import com.thewordjourney.app.data.analytics.ConsistencyStats
import com.thewordjourney.app.data.db.UserSettings
import com.thewordjourney.app.data.reminders.ReminderScheduler
import com.thewordjourney.app.data.repository.ProgressSnapshot
import com.thewordjourney.app.data.repository.VerseOfDay
import com.thewordjourney.app.data.repository.WordJourneyRepository
import com.thewordjourney.app.ui.Routes
import com.thewordjourney.app.ui.screens.*
import com.thewordjourney.app.ui.theme.TheWordJourneyTheme
import kotlinx.coroutines.launch
import java.net.URLDecoder
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repo = (application as TheWordJourneyApp).repository
        setContent {
            TheWordJourneyRoot(repo = repo)
        }
    }
}

private data class BottomNavTab(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private val bottomTabs = listOf(
    BottomNavTab(Routes.HOME, "Home", Icons.Outlined.Home),
    BottomNavTab(Routes.BIBLE, "Bible", Icons.AutoMirrored.Outlined.MenuBook),
    BottomNavTab(Routes.PLAN, "My Plan", Icons.Outlined.Checklist),
    BottomNavTab(Routes.PROGRESS, "Progress", Icons.Outlined.PieChart),
    BottomNavTab(Routes.HISTORY, "History", Icons.Outlined.CalendarMonth)
)

@Composable
fun TheWordJourneyRoot(repo: WordJourneyRepository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route

    val settings by repo.observeSettings().collectAsState(initial = UserSettings(id = 1))
    val allPlans by repo.observeAllPlans().collectAsState(initial = emptyList())
    val activePlan by repo.observeActivePlan().collectAsState(initial = null)
    val assignments by repo.observeActiveAssignmentsWithProgress().collectAsState(initial = emptyList())
    val progress by repo.observeProgress().collectAsState(initial = ProgressSnapshot(otCompleted = 0, ntCompleted = 0, bibleCompleted = 0))
    val bookProgress by repo.observeAllBookProgress().collectAsState(initial = emptyList())
    val consistencyRecords by repo.observeAllDailyConsistency().collectAsState(initial = emptyList())
    val consistencyStats by repo.observeConsistencyStats().collectAsState(
        initial = ConsistencyStats(
            readToday = false,
            plannedCompletedToday = false,
            chaptersReadToday = 0,
            durationMinutesToday = null,
            currentStreakDays = 0,
            longestStreakDays = 0,
            totalReadingDays = 0,
            missedDaysInCurrentMonth = 0,
            readingDaysThisWeek = 0,
            weeklyGoalDays = 6,
            weeklyConsistencyPercent = 0f,
            readingDaysThisMonth = 0,
            averageChaptersPerReadingDay = 0f,
            estimatedOtCompletionDate = null,
            estimatedBibleCompletionDate = null
        )
    )
    val sessions by repo.observeAllSessions().collectAsState(initial = emptyList())
    val notes by repo.observeAllNotes().collectAsState(initial = emptyList())
    val bookmarks by repo.observeAllBookmarks().collectAsState(initial = emptyList())
    val backupHistory by repo.observeBackupMetadata().collectAsState(initial = emptyList())
    val auditLogs by repo.observeAuditLogs().collectAsState(initial = emptyList())

    val versions by remember(activePlan?.id) {
        activePlan?.let { repo.observeVersionsForPlan(it.id) } ?: kotlinx.coroutines.flow.flowOf(emptyList())
    }.collectAsState(initial = emptyList())

    var verseOfDay by remember { mutableStateOf<VerseOfDay?>(null) }
    LaunchedEffect(activePlan?.id, assignments.size, progress.bibleCompleted) {
        verseOfDay = repo.getVerseOfTheDay(LocalDate.now())
    }

    val showBottomBar = bottomTabs.any { it.route == currentRoute }

    TheWordJourneyTheme(themeMode = settings.themeMode) {
        Scaffold(
            bottomBar = {
                if (showBottomBar) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.primary
                    ) {
                        bottomTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label, maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = Routes.HOME,
                modifier = Modifier.padding(innerPadding)
            ) {
                composable(Routes.HOME) {
                    HomeScreen(
                        activePlan = activePlan,
                        assignments = assignments,
                        progress = progress,
                        consistency = consistencyStats,
                        bookProgress = bookProgress,
                        settings = settings,
                        verseOfDay = verseOfDay,
                        onReadAssignment = { awp ->
                            val firstCid = awp.requiredChapterIds.firstOrNull()
                            if (firstCid != null) {
                                val code = firstCid.substringBefore('-')
                                val ch = firstCid.substringAfter('-').toIntOrNull() ?: 1
                                val bookId = com.thewordjourney.app.data.model.BibleCanon.findByCode(code)?.id ?: 1
                                navController.navigate(Routes.reader(bookId, ch, awp.requiredChapterIds.joinToString(",")))
                            } else {
                                navController.navigate(Routes.BIBLE)
                            }
                        },
                        onMarkAssignmentComplete = { awp ->
                            scope.launch { repo.markAssignmentComplete(awp.assignment.id) }
                        },
                        onUpdateTodayClick = { prefill ->
                            navController.navigate(Routes.dailyUpdate(prefill))
                        },
                        onOpenImport = { navController.navigate(Routes.IMPORT_PLAN) },
                        onOpenBackup = { navController.navigate(Routes.BACKUP) },
                        onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                        onOpenProgress = { navController.navigate(Routes.PROGRESS) },
                        onOpenHistory = { navController.navigate(Routes.HISTORY) },
                        onOpenPlan = { navController.navigate(Routes.PLAN) },
                        onOpenVerseInReader = { bookId, ch ->
                            navController.navigate(Routes.reader(bookId, ch))
                        }
                    )
                }

                composable(Routes.BIBLE) {
                    BibleBrowserScreen(
                        bookProgress = bookProgress,
                        bookmarks = bookmarks,
                        onSearchVerses = { q -> repo.searchVerses(q) },
                        onOpenChapter = { bid, ch -> navController.navigate(Routes.reader(bid, ch)) },
                        onRemoveBookmark = { cid, v -> scope.launch { repo.removeBookmark(cid, v) } }
                    )
                }

                composable(Routes.PLAN) {
                    MyPlanScreen(
                        allPlans = allPlans,
                        activePlan = activePlan,
                        versions = versions,
                        assignments = assignments,
                        notes = notes,
                        progress = progress,
                        onSelectPlan = { pid -> scope.launch { repo.setActivePlan(pid) } },
                        onSwitchVersion = { pid, vid -> scope.launch { repo.switchPlanVersion(pid, vid) } },
                        onOpenImport = { navController.navigate(Routes.IMPORT_PLAN) },
                        onReadAssignment = { awp ->
                            val firstCid = awp.requiredChapterIds.firstOrNull()
                            if (firstCid != null) {
                                val code = firstCid.substringBefore('-')
                                val ch = firstCid.substringAfter('-').toIntOrNull() ?: 1
                                val bookId = com.thewordjourney.app.data.model.BibleCanon.findByCode(code)?.id ?: 1
                                navController.navigate(Routes.reader(bookId, ch, awp.requiredChapterIds.joinToString(",")))
                            }
                        },
                        onMarkAssignmentComplete = { awp -> scope.launch { repo.markAssignmentComplete(awp.assignment.id) } },
                        onEditAssignmentRefs = { aId, raw -> repo.updateAssignmentReferences(aId, raw) },
                        onSaveAssignmentNote = { aId, title, body ->
                            scope.launch { repo.saveNote("ASSIGNMENT", title, body, assignmentId = aId) }
                        },
                        onCreateNtPlan = { scope.launch { repo.createNewTestamentReadingPlan() } }
                    )
                }

                composable(Routes.PROGRESS) {
                    ProgressScreen(
                        progress = progress,
                        consistency = consistencyStats,
                        bookProgress = bookProgress,
                        observeChaptersForBook = { bid -> repo.observeChapterStatusesForBook(bid) },
                        onToggleChapterComplete = { cid, done ->
                            scope.launch { repo.toggleChapterCompletedManually(cid, done) }
                        },
                        onOpenChapterInReader = { bid, ch -> navController.navigate(Routes.reader(bid, ch)) },
                        onCreateNtPlan = { scope.launch { repo.createNewTestamentReadingPlan() } }
                    )
                }

                composable(Routes.HISTORY) {
                    HistoryScreen(
                        sessions = sessions,
                        consistencyRecords = consistencyRecords,
                        consistencyStats = consistencyStats,
                        progress = progress,
                        auditLogs = auditLogs,
                        onEditSession = { id, d, dur, note -> scope.launch { repo.editSession(id, d, dur, note) } },
                        onDeleteSession = { id, revert -> scope.launch { repo.deleteSession(id, revert) } }
                    )
                }

                composable(
                    route = Routes.DAILY_UPDATE,
                    arguments = listOf(navArgument("prefill") { type = NavType.StringType; defaultValue = "" })
                ) { entry ->
                    val prefill = runCatching {
                        URLDecoder.decode(entry.arguments?.getString("prefill").orEmpty(), "UTF-8")
                    }.getOrDefault("")
                    DailyUpdateScreen(
                        prefillInput = prefill,
                        onPreview = { raw -> repo.previewDailyUpdate(raw) },
                        onCommit = { pv, date, dur, note -> repo.commitDailyUpdate(pv, date, dur, note) },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(Routes.IMPORT_PLAN) {
                    ImportPlanScreen(
                        onParseStream = { name, stream, mime, extractor ->
                            repo.prepareImportPreview(name, stream, mime, extractor)
                        },
                        onSavePlan = { preview, options ->
                            repo.saveImportedPlan(preview, options)
                        },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(Routes.BACKUP) {
                    BackupRestoreScreen(
                        settings = settings,
                        backupHistory = backupHistory,
                        onExportBackup = { out, fname, pw -> repo.exportBackup(out, fname, pw) },
                        onValidateBackup = { input, pw -> repo.validateBackup(input, pw) },
                        onRestoreBackup = { pv, fname, replace -> repo.restoreBackup(pv, fname, replace) },
                        onUpdateReminderInterval = { days ->
                            scope.launch {
                                repo.updateSettings { it.copy(backupReminderDays = days) }
                                ReminderScheduler.scheduleBackupReminder(context, days)
                            }
                        },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(Routes.SETTINGS) {
                    SettingsScreen(
                        settings = settings,
                        onUpdateSettings = { tx -> scope.launch { repo.updateSettings(tx) } },
                        onScheduleReminder = { enabled, h, m, mask, snd ->
                            ReminderScheduler.scheduleDailyReminder(context, enabled, h, m, mask, snd)
                        },
                        onRunIntegrityAudit = { repo.runIntegrityAudit() },
                        onOpenImport = { navController.navigate(Routes.IMPORT_PLAN) },
                        onOpenBackup = { navController.navigate(Routes.BACKUP) },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(
                    route = Routes.READER,
                    arguments = listOf(
                        navArgument("bookId") { type = NavType.IntType },
                        navArgument("chapter") { type = NavType.IntType },
                        navArgument("chaptersCsv") { type = NavType.StringType; defaultValue = "" }
                    )
                ) { entry ->
                    val bookId = entry.arguments?.getInt("bookId") ?: 1
                    val chapter = entry.arguments?.getInt("chapter") ?: 1
                    val csv = runCatching {
                        URLDecoder.decode(entry.arguments?.getString("chaptersCsv").orEmpty(), "UTF-8")
                    }.getOrDefault("")
                    BibleReaderScreen(
                        initialBookId = bookId,
                        initialChapter = chapter,
                        chapterSequenceCsv = csv,
                        settings = settings,
                        loadVerses = { b, c -> repo.db.bibleDao().getVerses(b, c) },
                        observeBookmarks = { cid -> repo.observeBookmarksForChapter(cid) },
                        observeNotes = { cid -> repo.observeNotesForChapter(cid) },
                        isChapterCompleted = { cid -> repo.db.progressDao().getCompletedChapter(cid) != null },
                        onMarkChapterRead = { b, c -> scope.launch { repo.markSingleChapterRead(b, c) } },
                        onSaveBookmark = { b, c, v, txt, col, note ->
                            scope.launch { repo.saveBookmark(b, c, v, txt, col, note) }
                        },
                        onRemoveBookmark = { cid, v -> scope.launch { repo.removeBookmark(cid, v) } },
                        onSaveNote = { type, title, body, cid, v ->
                            scope.launch { repo.saveNote(type, title, body, chapterCanonicalId = cid, verseNumber = v) }
                        },
                        onUpdateSettings = { tx -> scope.launch { repo.updateSettings(tx) } },
                        onBack = { navController.popBackStack() }
                    )
                }
            }
        }
    }
}
