package com.thewordjourney.app.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.thewordjourney.app.data.analytics.IntegrityReport
import com.thewordjourney.app.data.db.UserSettings
import com.thewordjourney.app.ui.components.ParchmentCard
import com.thewordjourney.app.ui.components.StatusPill
import com.thewordjourney.app.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    settings: UserSettings,
    onUpdateSettings: ((UserSettings) -> UserSettings) -> Unit,
    onScheduleReminder: (Boolean, Int, Int, Int, Boolean) -> Unit,
    onRunIntegrityAudit: suspend () -> IntegrityReport,
    onOpenImport: () -> Unit,
    onOpenBackup: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var auditReport by remember { mutableStateOf<IntegrityReport?>(null) }
    var auditing by remember { mutableStateOf(false) }
    var showAttribution by remember { mutableStateOf(false) }
    var customGoalInput by remember { mutableStateOf(settings.weeklyGoalDays.toString()) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Local reminders only; gracefully degrades if denied */ }

    val attributionText = remember {
        runCatching {
            context.assets.open("bible/kjv_attribution.txt").bufferedReader().use { it.readText() }
        }.getOrDefault("King James Version (KJV) — Public Domain (1769 Oxford standard text). Bundled locally inside the application for offline use.")
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Settings & Data Integrity") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Offline Privacy Guarantee
            item {
                ParchmentCard(containerColor = SageContainer.copy(alpha = 0.65f), borderColor = ForestGreen.copy(alpha = 0.35f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.OfflinePin, null, tint = ForestGreen, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("100% Offline & Private", style = MaterialTheme.typography.titleSmall, color = ForestGreen)
                            Text(
                                "No INTERNET permission • No cloud sync • No accounts • No ads • No analytics.",
                                style = MaterialTheme.typography.bodySmall,
                                color = InkText
                            )
                        }
                    }
                }
            }

            // Appearance
            item {
                ParchmentCard {
                    Text("Appearance", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("SYSTEM" to "System", "LIGHT" to "Cream Light", "DARK" to "Charcoal Dark").forEach { (k, l) ->
                            FilterChip(
                                selected = settings.themeMode == k,
                                onClick = { onUpdateSettings { it.copy(themeMode = k) } },
                                label = { Text(l) }
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("Default Reader Surface", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("FOLLOW_APP" to "Auto", "LIGHT" to "Cream", "SEPIA" to "Sepia", "DARK" to "Night").forEach { (k, l) ->
                            FilterChip(
                                selected = settings.readerMode == k,
                                onClick = { onUpdateSettings { it.copy(readerMode = k) } },
                                label = { Text(l) }
                            )
                        }
                    }
                }
            }

            // Flexible Weekly Consistency Goal
            item {
                ParchmentCard {
                    Text("Weekly Consistency Goal", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Choose how many days per week you aim to read. Missing a day never resets your reading plan.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (3..7).forEach { d ->
                            FilterChip(
                                selected = settings.weeklyGoalDays == d,
                                onClick = {
                                    customGoalInput = d.toString()
                                    onUpdateSettings { it.copy(weeklyGoalDays = d) }
                                },
                                label = { Text("$d d") }
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = customGoalInput,
                            onValueChange = { v ->
                                val cleaned = v.filter(Char::isDigit).take(1)
                                customGoalInput = cleaned
                            },
                            label = { Text("Custom (1–7)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = {
                            val g = customGoalInput.toIntOrNull()?.coerceIn(1, 7) ?: settings.weeklyGoalDays
                            customGoalInput = g.toString()
                            onUpdateSettings { it.copy(weeklyGoalDays = g) }
                        }) { Text("Set") }
                    }
                }
            }

            // Offline Local Reminders
            item {
                ParchmentCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Daily Reading Reminder", style = MaterialTheme.typography.titleMedium)
                            Text("Local offline notification via WorkManager", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = settings.reminderEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                                onUpdateSettings { it.copy(reminderEnabled = enabled) }
                                onScheduleReminder(enabled, settings.reminderHour, settings.reminderMinute, settings.reminderDaysMask, settings.reminderSoundEnabled)
                            }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Time: %02d:%02d".format(settings.reminderHour, settings.reminderMinute),
                            style = MaterialTheme.typography.titleSmall
                        )
                        OutlinedButton(onClick = {
                            val nh = (settings.reminderHour + 1) % 24
                            onUpdateSettings { it.copy(reminderHour = nh) }
                            onScheduleReminder(settings.reminderEnabled, nh, settings.reminderMinute, settings.reminderDaysMask, settings.reminderSoundEnabled)
                        }) { Text("+1 hr") }
                        OutlinedButton(onClick = {
                            val nm = (settings.reminderMinute + 15) % 60
                            onUpdateSettings { it.copy(reminderMinute = nm) }
                            onScheduleReminder(settings.reminderEnabled, settings.reminderHour, nm, settings.reminderDaysMask, settings.reminderSoundEnabled)
                        }) { Text("+15 min") }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Reminder Days", style = MaterialTheme.typography.labelLarge)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("M", "T", "W", "T", "F", "S", "S").forEachIndexed { idx, lbl ->
                            val bit = 1 shl idx
                            val active = (settings.reminderDaysMask and bit) != 0
                            FilterChip(
                                selected = active,
                                onClick = {
                                    val newMask = if (active) settings.reminderDaysMask and bit.inv() else settings.reminderDaysMask or bit
                                    onUpdateSettings { it.copy(reminderDaysMask = newMask) }
                                    onScheduleReminder(settings.reminderEnabled, settings.reminderHour, settings.reminderMinute, newMask, settings.reminderSoundEnabled)
                                },
                                label = { Text(lbl, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = settings.reminderSoundEnabled,
                            onCheckedChange = { snd ->
                                onUpdateSettings { it.copy(reminderSoundEnabled = snd) }
                                onScheduleReminder(settings.reminderEnabled, settings.reminderHour, settings.reminderMinute, settings.reminderDaysMask, snd)
                            }
                        )
                        Text("Notification sound enabled", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            // Data Portability Shortcuts
            item {
                ParchmentCard {
                    Text("Portability & Recovery", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onOpenImport, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) {
                            Icon(Icons.Outlined.UploadFile, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Import Plan")
                        }
                        OutlinedButton(onClick = onOpenBackup, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) {
                            Icon(Icons.Outlined.Save, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Backup / Restore")
                        }
                    }
                }
            }

            // Data Integrity Audit (Phase 11)
            item {
                ParchmentCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Database & Data Integrity Check", style = MaterialTheme.typography.titleMedium)
                            Text("Verify canonical chapters, zero duplicates, plan sequence, and real session backing.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Button(onClick = {
                            scope.launch {
                                auditing = true
                                auditReport = onRunIntegrityAudit()
                                auditing = false
                            }
                        }, shape = RoundedCornerShape(10.dp)) {
                            Text(if (auditing) "Checking…" else "Run Check")
                        }
                    }
                    auditReport?.let { rep ->
                        Spacer(Modifier.height(10.dp))
                        StatusPill(
                            text = if (rep.allPassed) "All ${rep.passedCount}/${rep.totalCount} Checks Passed" else "${rep.passedCount}/${rep.totalCount} Passed",
                            backgroundColor = if (rep.allPassed) SageContainer else MaterialTheme.colorScheme.errorContainer,
                            contentColor = if (rep.allPassed) ForestGreen else MaterialTheme.colorScheme.error
                        )
                        Spacer(Modifier.height(8.dp))
                        rep.items.forEach { item ->
                            Row(modifier = Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
                                Icon(
                                    imageVector = if (item.passed) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                                    contentDescription = null,
                                    tint = if (item.passed) StatusPlannedGreen else MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(16.dp).padding(top = 2.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Column {
                                    Text(item.name, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                                    Text(item.details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }

            // KJV Attribution
            item {
                ParchmentCard(onClick = { showAttribution = true }) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("KJV Source & License Attribution", style = MaterialTheme.typography.titleMedium)
                            Text("King James Version (1769 Oxford standard text) • Public Domain", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.Outlined.ChevronRight, null)
                    }
                }
            }
        }
    }

    if (showAttribution) {
        AlertDialog(
            onDismissRequest = { showAttribution = false },
            title = { Text("KJV Source & License Attribution") },
            text = { Text(attributionText, style = MaterialTheme.typography.bodySmall) },
            confirmButton = { TextButton(onClick = { showAttribution = false }) { Text("Close") } }
        )
    }
}
