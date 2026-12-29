package com.thewordjourney.app.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import com.thewordjourney.app.audio.TtsMode
import com.thewordjourney.app.audio.rememberKjvTtsController
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thewordjourney.app.data.db.*
import com.thewordjourney.app.data.model.BibleCanon
import com.thewordjourney.app.ui.components.ParchmentCard
import com.thewordjourney.app.ui.components.StatusPill
import com.thewordjourney.app.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun BibleBrowserScreen(
    bookProgress: List<BookProgressRow>,
    bookmarks: List<VerseBookmark>,
    onSearchVerses: suspend (String) -> List<BibleVerse>,
    onOpenChapter: (Int, Int) -> Unit,
    onRemoveBookmark: (String, Int) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0=OT, 1=NT, 2=Search, 3=Bookmarks
    var expandedBookId by remember { mutableStateOf<Int?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<BibleVerse>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val books = remember(bookProgress, selectedTab) {
        when (selectedTab) {
            0 -> bookProgress.filter { it.testament == "OT" }
            1 -> bookProgress.filter { it.testament == "NT" }
            else -> emptyList()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text(
            text = "KJV Offline Bible",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = "Complete 66 books • 1,189 chapters • 100% offline",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))

        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.primary
        ) {
            listOf("OT (39)", "NT (27)", "Search", "Bookmarks").forEachIndexed { idx, label ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(label, maxLines = 1, style = MaterialTheme.typography.labelLarge) }
                )
            }
        }
        Spacer(Modifier.height(12.dp))

        when (selectedTab) {
            0, 1 -> {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(books, key = { it.id }) { book ->
                        val isExpanded = expandedBookId == book.id
                        ParchmentCard(
                            onClick = { expandedBookId = if (isExpanded) null else book.id }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(book.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "${book.completedChapters}/${book.chapterCount} chapters completed",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = if (isExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isExpanded) {
                                Spacer(Modifier.height(10.dp))
                                val chs = (1..book.chapterCount).toList()
                                val rows = chs.chunked(6)
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    rows.forEach { row ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            row.forEach { ch ->
                                                Surface(
                                                    onClick = { onOpenChapter(book.id, ch) },
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(42.dp)
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Text(
                                                            text = ch.toString(),
                                                            style = MaterialTheme.typography.labelLarge,
                                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                                        )
                                                    }
                                                }
                                            }
                                            repeat(6 - row.size) {
                                                Spacer(Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            2 -> {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search KJV verses offline (e.g., shepherd, grace)") },
                    leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = {
                                searchQuery = ""
                                searchResults = emptyList()
                            }) { Icon(Icons.Outlined.Close, null) }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        scope.launch {
                            searching = true
                            searchResults = onSearchVerses(searchQuery)
                            searching = false
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (searching) "Searching…" else "Search Scripture Offline")
                }
                Spacer(Modifier.height(10.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(searchResults, key = { it.id }) { v ->
                        val book = BibleCanon.getById(v.bookId)
                        ParchmentCard(onClick = { onOpenChapter(v.bookId, v.chapterNumber) }) {
                            Text(
                                "${book.name} ${v.chapterNumber}:${v.verseNumber}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                v.text,
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Serif),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    if (!searching && searchQuery.length >= 2 && searchResults.isEmpty()) {
                        item {
                            Text(
                                "No verses matched “$searchQuery”.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 12.dp)
                            )
                        }
                    }
                }
            }
            3 -> {
                if (bookmarks.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            "Tap any verse while reading KJV Scripture to bookmark, highlight, or add a personal note.",
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(24.dp)
                        )
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(bookmarks, key = { it.id }) { bm ->
                            val book = BibleCanon.getById(bm.bookId)
                            ParchmentCard(onClick = { onOpenChapter(bm.bookId, bm.chapterNumber) }) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "${book.name} ${bm.chapterNumber}:${bm.verseNumber}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                    IconButton(onClick = { onRemoveBookmark(bm.chapterCanonicalId, bm.verseNumber) }) {
                                        Icon(Icons.Outlined.DeleteOutline, "Remove bookmark", modifier = Modifier.size(18.dp))
                                    }
                                }
                                Text(
                                    bm.verseTextSnapshot,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Serif)
                                )
                                if (!bm.note.isNullOrBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "Note: ${bm.note}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BibleReaderScreen(
    initialBookId: Int,
    initialChapter: Int,
    chapterSequenceCsv: String,
    settings: UserSettings,
    loadVerses: suspend (Int, Int) -> List<BibleVerse>,
    observeBookmarks: (String) -> kotlinx.coroutines.flow.Flow<List<VerseBookmark>>,
    observeNotes: (String) -> kotlinx.coroutines.flow.Flow<List<ReadingNote>>,
    isChapterCompleted: suspend (String) -> Boolean,
    onMarkChapterRead: (Int, Int) -> Unit,
    onSaveBookmark: (Int, Int, Int, String, String, String?) -> Unit,
    onRemoveBookmark: (String, Int) -> Unit,
    onSaveNote: (String, String, String, String, Int?) -> Unit,
    onUpdateSettings: ((UserSettings) -> UserSettings) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    val assignmentChapters = remember(chapterSequenceCsv) {
        if (chapterSequenceCsv.isBlank()) emptyList()
        else chapterSequenceCsv.split(',').filter { it.isNotBlank() }.mapNotNull { cid ->
            val code = cid.substringBefore('-')
            val ch = cid.substringAfter('-').toIntOrNull()
            val book = BibleCanon.findByCode(code)
            if (book != null && ch != null) book.id to ch else null
        }
    }

    var currentBookId by remember { mutableIntStateOf(initialBookId.coerceIn(1, 66)) }
    var currentChapter by remember { mutableIntStateOf(initialChapter.coerceAtLeast(1)) }
    var multiChapterMode by remember { mutableStateOf(assignmentChapters.size > 1) }

    val chaptersToRender = remember(multiChapterMode, currentBookId, currentChapter, assignmentChapters) {
        if (multiChapterMode && assignmentChapters.isNotEmpty()) assignmentChapters
        else listOf(currentBookId to currentChapter)
    }

    var versesByChapter by remember { mutableStateOf<Map<String, List<BibleVerse>>>(emptyMap()) }
    var completedMap by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
    var showAppearanceSheet by remember { mutableStateOf(false) }
    var selectedVerse by remember { mutableStateOf<BibleVerse?>(null) }
    var noteDraft by remember { mutableStateOf("") }
    var snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val ttsController = rememberKjvTtsController()
    val ttsState = ttsController.uiState

    val allRenderedVerses = remember(chaptersToRender, versesByChapter) {
        chaptersToRender.flatMap { (bid, chNum) ->
            versesByChapter[BibleCanon.chapterCanonicalId(bid, chNum)].orEmpty()
        }
    }

    // Build item index map so LazyColumn scrolls smoothly to the currently spoken verse
    val verseItemIndexMap = remember(chaptersToRender, versesByChapter) {
        val map = hashMapOf<Int, Int>()
        var idx = 0
        chaptersToRender.forEach { (bid, chNum) ->
            val cid = BibleCanon.chapterCanonicalId(bid, chNum)
            idx++ // chapter header item
            val vs = versesByChapter[cid].orEmpty()
            if (vs.isEmpty()) {
                idx++
            } else {
                vs.forEach { v ->
                    map[v.id] = idx++
                }
            }
        }
        map
    }

    LaunchedEffect(ttsState.currentVerse?.id) {
        val vid = ttsState.currentVerse?.id ?: return@LaunchedEffect
        val targetIndex = verseItemIndexMap[vid] ?: return@LaunchedEffect
        listState.animateScrollToItem(targetIndex)
    }

    LaunchedEffect(ttsState.errorMessage) {
        val msg = ttsState.errorMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        ttsController.clearError()
    }

    LaunchedEffect(chaptersToRender) {
        ttsController.stop()
        val loaded = linkedMapOf<String, List<BibleVerse>>()
        val comp = linkedMapOf<String, Boolean>()
        for ((bid, ch) in chaptersToRender) {
            val cid = BibleCanon.chapterCanonicalId(bid, ch)
            loaded[cid] = loadVerses(bid, ch)
            comp[cid] = isChapterCompleted(cid)
        }
        versesByChapter = loaded
        completedMap = comp
    }

    val currentCid = BibleCanon.chapterCanonicalId(currentBookId, currentChapter)
    val bookmarksFlow = remember(currentCid) { observeBookmarks(currentCid) }
    val chapterNotesFlow = remember(currentCid) { observeNotes(currentCid) }
    val bookmarks by bookmarksFlow.collectAsState(initial = emptyList())
    val chapterNotes by chapterNotesFlow.collectAsState(initial = emptyList())
    val bookMeta = BibleCanon.getById(currentBookId)

    val (readerBg, readerInk, readerMuted) = when (settings.readerMode.uppercase()) {
        "DARK" -> Triple(Color(0xFF101513), Color(0xFFECE6D8), Color(0xFF94A39B))
        "SEPIA" -> Triple(SepiaBackground, SepiaInk, Color(0xFF72604B))
        "LIGHT" -> Triple(IvorySurface, InkText, MutedMossText)
        else -> Triple(MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.onBackground, MaterialTheme.colorScheme.onSurfaceVariant)
    }

    Scaffold(
        containerColor = readerBg,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = readerBg, titleContentColor = readerInk),
                navigationIcon = {
                    IconButton(onClick = {
                        ttsController.stop()
                        onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = readerInk)
                    }
                },
                title = {
                    Column {
                        Text(
                            text = if (multiChapterMode && assignmentChapters.size > 1) {
                                "${BibleCanon.getById(assignmentChapters.first().first).name} Reading (${assignmentChapters.size} ch)"
                            } else "${bookMeta.name} $currentChapter",
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "King James Version • Offline",
                            style = MaterialTheme.typography.labelSmall,
                            color = readerMuted
                        )
                    }
                },
                actions = {
                    if (assignmentChapters.size > 1) {
                        TextButton(onClick = { multiChapterMode = !multiChapterMode }) {
                            Text(if (multiChapterMode) "Single" else "All ${assignmentChapters.size}", color = AntiqueGold)
                        }
                    }
                    IconButton(
                        onClick = {
                            if (ttsState.isBarVisible) {
                                ttsController.stop()
                            } else if (allRenderedVerses.isNotEmpty()) {
                                ttsController.startContinuousFrom(allRenderedVerses, 0)
                            }
                        }
                    ) {
                        Icon(
                            imageVector = if (ttsState.isBarVisible) Icons.Outlined.StopCircle else Icons.AutoMirrored.Outlined.VolumeUp,
                            contentDescription = if (ttsState.isBarVisible) "Stop Read Aloud" else "Read Chapter Aloud",
                            tint = if (ttsState.isBarVisible) AntiqueGold else readerInk
                        )
                    }
                    IconButton(onClick = { showAppearanceSheet = true }) {
                        Icon(Icons.Outlined.TextFields, "Reading Display Settings", tint = readerInk)
                    }
                }
            )
        },
        bottomBar = {
            Column {
                if (ttsState.isBarVisible) {
                    Surface(
                        color = if (settings.readerMode == "DARK") Color(0xFF1A2520) else SageContainer,
                        border = BorderStroke(0.5.dp, AntiqueGold.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Outlined.VolumeUp,
                                contentDescription = null,
                                tint = if (settings.readerMode == "DARK") CandleGold else ForestGreen,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
                                Text(
                                    text = ttsState.currentReferenceLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (settings.readerMode == "DARK") CandleGold else ForestGreen,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = when {
                                        ttsState.isPaused -> "Paused"
                                        ttsState.mode == TtsMode.SINGLE_VERSE -> "Reading verse aloud"
                                        else -> "Reading aloud • ${ttsState.queueIndex + 1}/${ttsState.queueSize}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = readerMuted
                                )
                            }
                            TextButton(
                                onClick = { ttsController.cycleSpeechRate() },
                                contentPadding = PaddingValues(horizontal = 6.dp)
                            ) {
                                Text(
                                    String.format("%.1f×", ttsState.speechRate),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = AntiqueGold
                                )
                            }
                            if (ttsState.mode == TtsMode.CONTINUOUS) {
                                IconButton(
                                    onClick = { ttsController.previousVerse() },
                                    enabled = ttsState.queueIndex > 0,
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Outlined.SkipPrevious, "Previous Verse", modifier = Modifier.size(20.dp))
                                }
                            }
                            IconButton(
                                onClick = { ttsController.togglePauseResume() },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = if (ttsState.isSpeaking && !ttsState.isPaused) Icons.Outlined.PauseCircle else Icons.Outlined.PlayCircle,
                                    contentDescription = if (ttsState.isSpeaking && !ttsState.isPaused) "Pause" else "Resume",
                                    tint = if (settings.readerMode == "DARK") CandleGold else ForestGreen,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            if (ttsState.mode == TtsMode.CONTINUOUS) {
                                IconButton(
                                    onClick = { ttsController.nextVerse() },
                                    enabled = ttsState.queueIndex < ttsState.queueSize - 1,
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Outlined.SkipNext, "Next Verse", modifier = Modifier.size(20.dp))
                                }
                            }
                            IconButton(
                                onClick = { ttsController.stop() },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Outlined.Close, "Stop Read Aloud", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
                Surface(color = readerBg, tonalElevation = 2.dp, border = BorderStroke(0.5.dp, readerMuted.copy(alpha = 0.25f))) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = {
                            multiChapterMode = false
                            if (currentChapter > 1) currentChapter--
                            else if (currentBookId > 1) {
                                currentBookId--
                                currentChapter = BibleCanon.getById(currentBookId).chapterCount
                            }
                        }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Previous Chapter", tint = readerInk) }

                        TextButton(onClick = {
                            multiChapterMode = false
                            if (currentBookId > 1) { currentBookId--; currentChapter = 1 }
                        }) { Text("Prev Book", style = MaterialTheme.typography.labelSmall, color = readerMuted) }

                        Button(
                            onClick = {
                                if (multiChapterMode && assignmentChapters.isNotEmpty()) {
                                    assignmentChapters.forEach { (b, c) -> onMarkChapterRead(b, c) }
                                    completedMap = completedMap.mapValues { true }
                                    scope.launch { snackbarHostState.showSnackbar("Marked ${assignmentChapters.size} chapters read") }
                                } else {
                                    onMarkChapterRead(currentBookId, currentChapter)
                                    completedMap = completedMap + (currentCid to true)
                                    scope.launch { snackbarHostState.showSnackbar("Marked ${bookMeta.name} $currentChapter read") }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ForestGreen, contentColor = IvorySurface),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Outlined.Check, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (completedMap[currentCid] == true && !multiChapterMode) "Read" else "Mark Read", style = MaterialTheme.typography.labelLarge)
                        }

                        TextButton(onClick = {
                            multiChapterMode = false
                            if (currentBookId < 66) { currentBookId++; currentChapter = 1 }
                        }) { Text("Next Book", style = MaterialTheme.typography.labelSmall, color = readerMuted) }

                        IconButton(onClick = {
                            multiChapterMode = false
                            if (currentChapter < bookMeta.chapterCount) currentChapter++
                            else if (currentBookId < 66) {
                                currentBookId++
                                currentChapter = 1
                            }
                        }) { Icon(Icons.AutoMirrored.Outlined.ArrowForward, "Next Chapter", tint = readerInk) }
                    }
                }
            }
        }
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 20.dp),
            contentPadding = PaddingValues(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            chaptersToRender.forEach { (bid, chNum) ->
                val cid = BibleCanon.chapterCanonicalId(bid, chNum)
                val bMeta = BibleCanon.getById(bid)
                val verses = versesByChapter[cid].orEmpty()

                item(key = "hdr_$cid") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp, bottom = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${bMeta.name.uppercase()} $chNum",
                            style = MaterialTheme.typography.headlineMedium.copy(letterSpacing = 1.4.sp),
                            color = if (settings.readerMode == "DARK") CandleGold else ForestGreen
                        )
                        if (completedMap[cid] == true) {
                            StatusPill("Completed", SageContainer, ForestGreen)
                        }
                    }
                    HorizontalDivider(color = AntiqueGold.copy(alpha = 0.45f), thickness = 1.dp)
                }

                if (verses.isEmpty()) {
                    item(key = "empty_$cid") {
                        Text(
                            "No KJV verse text loaded for ${bMeta.name} $chNum.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = readerMuted,
                            modifier = Modifier.padding(vertical = 16.dp)
                        )
                    }
                } else {
                    items(verses, key = { it.id }) { verse ->
                        val bm = bookmarks.firstOrNull { it.chapterCanonicalId == cid && it.verseNumber == verse.verseNumber }
                        val isCurrentlySpoken = ttsState.isBarVisible && ttsState.currentVerse?.id == verse.id
                        val hlColor = when {
                            isCurrentlySpoken -> AntiqueGold.copy(alpha = 0.28f)
                            bm?.highlightColor == "GOLD" -> HighlightGold
                            bm?.highlightColor == "SAGE" -> HighlightSage
                            bm?.highlightColor == "SKY" -> HighlightSky
                            bm?.highlightColor == "ROSE" -> HighlightRose
                            else -> Color.Transparent
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(hlColor, RoundedCornerShape(6.dp))
                                .clickable {
                                    selectedVerse = verse
                                    noteDraft = bm?.note.orEmpty()
                                }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = buildAnnotatedString {
                                    withStyle(
                                        SpanStyle(
                                            color = AntiqueGold,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = (settings.readerFontSizeSp * 0.72f).sp
                                        )
                                    ) {
                                        append("${verse.verseNumber}  ")
                                    }
                                    append(verse.text)
                                    if (bm != null) {
                                        append(" ✦")
                                    }
                                    if (isCurrentlySpoken) {
                                        append("  ♪")
                                    }
                                },
                                fontFamily = FontFamily.Serif,
                                fontSize = settings.readerFontSizeSp.sp,
                                lineHeight = (settings.readerFontSizeSp * settings.readerLineSpacing).sp,
                                color = readerInk
                            )
                        }
                    }
                }
            }

            if (chapterNotes.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(12.dp))
                    Text("Your Notes for This Chapter", style = MaterialTheme.typography.titleMedium, color = readerInk)
                    Spacer(Modifier.height(6.dp))
                    chapterNotes.forEach { n ->
                        ParchmentCard(modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                            Text(n.title, style = MaterialTheme.typography.titleSmall)
                            Text(n.content, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }

    // Verse Actions Bottom Sheet (Read Aloud, From Here, Bookmark, Highlight, Note, Copy, Share)
    // Uses ModalBottomSheet rather than AlertDialog to avoid perpetual TextField-in-Dialog recomposition
    // and provide a cleaner thumb-friendly Bible reading experience.
    selectedVerse?.let { verse ->
        val bName = BibleCanon.getById(verse.bookId).name
        val refLabel = "$bName ${verse.chapterNumber}:${verse.verseNumber} (KJV)"
        ModalBottomSheet(
            onDismissRequest = { selectedVerse = null },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(refLabel, style = MaterialTheme.typography.titleLarge)
                    IconButton(onClick = { selectedVerse = null }) {
                        Icon(Icons.Outlined.Close, "Close")
                    }
                }
                Text(
                    verse.text,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Serif),
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            if (ttsState.isBarVisible && ttsState.currentVerse?.id == verse.id && ttsState.mode == TtsMode.SINGLE_VERSE) {
                                ttsController.stop()
                            } else {
                                ttsController.speakSingleVerse(verse)
                            }
                            selectedVerse = null
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ForestGreen,
                            contentColor = IvorySurface
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.VolumeUp, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            if (ttsState.isBarVisible && ttsState.currentVerse?.id == verse.id && ttsState.mode == TtsMode.SINGLE_VERSE) "Stop" else "Read Aloud",
                            maxLines = 1
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            val startIdx = allRenderedVerses.indexOfFirst { it.id == verse.id }.coerceAtLeast(0)
                            ttsController.startContinuousFrom(allRenderedVerses, startIdx)
                            selectedVerse = null
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.PlayCircle, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("From Here", maxLines = 1)
                    }
                }
                Text("Highlight / Bookmark Color", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("GOLD" to HighlightGold, "SAGE" to HighlightSage, "SKY" to HighlightSky, "ROSE" to HighlightRose).forEach { (name, col) ->
                        Surface(
                            onClick = {
                                onSaveBookmark(verse.bookId, verse.chapterNumber, verse.verseNumber, verse.text, name, noteDraft.ifBlank { null })
                                selectedVerse = null
                            },
                            color = col.copy(alpha = 0.9f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.size(36.dp),
                            border = BorderStroke(1.dp, InkText.copy(alpha = 0.25f))
                        ) {}
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = {
                        onRemoveBookmark(verse.chapterCanonicalId, verse.verseNumber)
                        selectedVerse = null
                    }) { Text("Clear") }
                }
                OutlinedTextField(
                    value = noteDraft,
                    onValueChange = { noteDraft = it },
                    label = { Text("Personal note") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString("“${verse.text}” — $refLabel"))
                            scope.launch { snackbarHostState.showSnackbar("Copied verse") }
                            selectedVerse = null
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.ContentCopy, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Copy")
                    }
                    OutlinedButton(
                        onClick = {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, "“${verse.text}” — $refLabel")
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Share Verse"))
                            selectedVerse = null
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.Share, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Share")
                    }
                }
                Button(
                    onClick = {
                        if (noteDraft.isNotBlank()) {
                            onSaveNote("VERSE", refLabel, noteDraft, verse.chapterCanonicalId, verse.verseNumber)
                            onSaveBookmark(verse.bookId, verse.chapterNumber, verse.verseNumber, verse.text, "GOLD", noteDraft)
                        } else {
                            onSaveBookmark(verse.bookId, verse.chapterNumber, verse.verseNumber, verse.text, "GOLD", null)
                        }
                        selectedVerse = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Save Bookmark & Note") }
            }
        }
    }

    // Reader Display Settings Dialog
    if (showAppearanceSheet) {
        AlertDialog(
            onDismissRequest = { showAppearanceSheet = false },
            title = { Text("Reading Display") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Font Size: ${settings.readerFontSizeSp.toInt()} sp")
                    Slider(
                        value = settings.readerFontSizeSp,
                        onValueChange = { sz -> onUpdateSettings { it.copy(readerFontSizeSp = sz) } },
                        valueRange = 14f..28f
                    )
                    Text("Line Spacing: ${String.format("%.2f", settings.readerLineSpacing)}×")
                    Slider(
                        value = settings.readerLineSpacing,
                        onValueChange = { sp -> onUpdateSettings { it.copy(readerLineSpacing = sp) } },
                        valueRange = 1.2f..2.1f
                    )
                    Text("Reading Surface")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("FOLLOW_APP" to "Auto", "LIGHT" to "Cream", "SEPIA" to "Sepia", "DARK" to "Night").forEach { (key, label) ->
                            FilterChip(
                                selected = settings.readerMode == key,
                                onClick = { onUpdateSettings { it.copy(readerMode = key) } },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showAppearanceSheet = false }) { Text("Done") } }
        )
    }
}
