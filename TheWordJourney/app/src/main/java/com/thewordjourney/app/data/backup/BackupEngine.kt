package com.thewordjourney.app.data.backup

import com.thewordjourney.app.data.db.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

const val BACKUP_FORMAT_VERSION = 1

@Serializable
data class BackupManifest(
    val formatVersion: Int = BACKUP_FORMAT_VERSION,
    val dbSchemaVersion: Int = WordJourneyDatabase.SCHEMA_VERSION,
    val appVersion: String = "1.0.0",
    val createdAtEpochMs: Long,
    val isEncrypted: Boolean = false,
    val saltBase64: String? = null,
    val ivBase64: String? = null,
    val kdfIterations: Int = 120_000,
    val payloadSha256: String,
    val planCount: Int,
    val assignmentCount: Int,
    val completedChapterCount: Int,
    val sessionCount: Int,
    val noteCount: Int,
    val bookmarkCount: Int
)

@Serializable
data class BackupPlanDto(
    val id: String,
    val name: String,
    val sourceFileName: String,
    val sourceFormat: String,
    val headerNote: String = "",
    val isActive: Boolean = true,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)

@Serializable
data class BackupPlanVersionDto(
    val id: String,
    val planId: String,
    val versionNumber: Int,
    val sourceFileName: String,
    val sourceSha256: String,
    val sourceFormat: String,
    val summaryNote: String = "",
    val assignmentCount: Int,
    val importedAtEpochMs: Long,
    val isCurrent: Boolean,
    val rawSnapshotText: String = ""
)

@Serializable
data class BackupAssignmentDto(
    val id: String,
    val planVersionId: String,
    val readingNumber: Int,
    val dateLabel: String? = null,
    val isoDate: String? = null,
    val displayReferences: String,
    val rawSourceText: String,
    val milestoneNote: String? = null,
    val detectedStatus: String = "PENDING",
    val detectedIndicator: String? = null,
    val confirmedCompleted: Boolean = false,
    val completedDate: String? = null,
    val completedAtEpochMs: Long? = null,
    val isManuallyEdited: Boolean = false
)

@Serializable
data class BackupSegmentDto(
    val id: String,
    val assignmentId: String,
    val segmentOrder: Int,
    val bookId: Int,
    val startChapter: Int,
    val endChapter: Int,
    val startVerse: Int? = null,
    val endVerse: Int? = null,
    val chapterCanonicalId: String,
    val rawReference: String
)

@Serializable
data class BackupCompletedChapterDto(
    val chapterCanonicalId: String,
    val bookId: Int,
    val chapterNumber: Int,
    val testament: String,
    val firstCompletedAtEpochMs: Long,
    val firstCompletedDate: String? = null,
    val lastReadAtEpochMs: Long,
    val source: String,
    val timesRead: Int = 1
)

@Serializable
data class BackupPartialVerseDto(
    val id: String,
    val chapterCanonicalId: String,
    val bookId: Int,
    val chapterNumber: Int,
    val startVerse: Int,
    val endVerse: Int,
    val recordedDate: String,
    val recordedAtEpochMs: Long,
    val sessionId: String? = null
)

@Serializable
data class BackupSessionDto(
    val id: String,
    val sessionDate: String,
    val timestampEpochMs: Long,
    val rawInput: String,
    val parsedSummary: String,
    val uniqueNewChaptersCount: Int,
    val repeatedChaptersCount: Int,
    val partialReferencesCount: Int,
    val durationMinutes: Int? = null,
    val isPlannedReading: Boolean,
    val isAdditionalReading: Boolean,
    val assignmentIdsCsv: String = "",
    val chapterCanonicalIdsCsv: String = "",
    val source: String,
    val notes: String? = null
)

@Serializable
data class BackupConsistencyDto(
    val date: String,
    val hasReading: Boolean,
    val plannedCompleted: Boolean,
    val additionalReading: Boolean,
    val partialOnly: Boolean,
    val totalChaptersRead: Int,
    val newUniqueChapters: Int,
    val durationMinutes: Int? = null,
    val sessionCount: Int,
    val isScheduledDay: Boolean = true,
    val updatedAtEpochMs: Long
)

@Serializable
data class BackupNoteDto(
    val id: String,
    val noteType: String,
    val chapterCanonicalId: String? = null,
    val verseNumber: Int? = null,
    val assignmentId: String? = null,
    val sessionId: String? = null,
    val title: String,
    val content: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)

@Serializable
data class BackupBookmarkDto(
    val id: String,
    val chapterCanonicalId: String,
    val bookId: Int,
    val chapterNumber: Int,
    val verseNumber: Int,
    val verseTextSnapshot: String,
    val highlightColor: String = "GOLD",
    val note: String? = null,
    val createdAtEpochMs: Long
)

@Serializable
data class BackupSettingsDto(
    val themeMode: String = "SYSTEM",
    val readerFontSizeSp: Float = 18f,
    val readerLineSpacing: Float = 1.6f,
    val readerMode: String = "FOLLOW_APP",
    val weeklyGoalDays: Int = 6,
    val dailyTargetChapters: Int = 3,
    val reminderEnabled: Boolean = false,
    val reminderHour: Int = 6,
    val reminderMinute: Int = 30,
    val reminderDaysMask: Int = 127,
    val reminderSoundEnabled: Boolean = true,
    val backupReminderDays: Int = 7,
    val activePlanId: String? = null
)

@Serializable
data class BackupAuditDto(
    val id: String,
    val timestampEpochMs: Long,
    val action: String,
    val details: String,
    val previousStateJson: String? = null,
    val newStateJson: String? = null
)

@Serializable
data class BackupPayload(
    val plans: List<BackupPlanDto>,
    val planVersions: List<BackupPlanVersionDto>,
    val assignments: List<BackupAssignmentDto>,
    val segments: List<BackupSegmentDto>,
    val completedChapters: List<BackupCompletedChapterDto>,
    val partialVerses: List<BackupPartialVerseDto>,
    val sessions: List<BackupSessionDto>,
    val consistency: List<BackupConsistencyDto>,
    val notes: List<BackupNoteDto>,
    val bookmarks: List<BackupBookmarkDto>,
    val settings: BackupSettingsDto? = null,
    val auditLogs: List<BackupAuditDto> = emptyList()
)

data class BackupPreviewResult(
    val manifest: BackupManifest,
    val payload: BackupPayload,
    val duplicateCompletedChapterIds: Set<String>,
    val duplicateSessionIds: Set<String>,
    val duplicatePlanIds: Set<String>,
    val nextPendingReadingNumber: Int?
)

sealed class BackupValidationResult {
    data class Valid(val preview: BackupPreviewResult) : BackupValidationResult()
    data class PasswordRequired(val manifest: BackupManifest) : BackupValidationResult()
    data class Invalid(val reason: String) : BackupValidationResult()
}

/**
 * Local-only versioned JSON-inside-ZIP backup & restore engine.
 * Supports SHA-256 tamper/corruption checks and optional AES-256-GCM password encryption.
 */
object BackupEngine {

    private const val MANIFEST_ENTRY = "manifest.json"
    private const val PAYLOAD_PLAIN_ENTRY = "payload.json"
    private const val PAYLOAD_ENCRYPTED_ENTRY = "payload.enc"
    private const val KDF_ITERATIONS = 120_000

    val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    fun createZipBackup(
        payload: BackupPayload,
        outputStream: OutputStream,
        password: String? = null,
        appVersion: String = "1.0.0",
        nowEpochMs: Long = System.currentTimeMillis()
    ): BackupManifest {
        val plainBytes = json.encodeToString(payload).toByteArray(Charsets.UTF_8)
        val payloadHash = sha256Hex(plainBytes)

        val isEncrypted = !password.isNullOrEmpty()
        val saltBytes: ByteArray?
        val ivBytes: ByteArray?
        val storedBytes: ByteArray

        if (isEncrypted) {
            val rng = SecureRandom()
            saltBytes = ByteArray(16).also { rng.nextBytes(it) }
            ivBytes = ByteArray(12).also { rng.nextBytes(it) }
            val key = deriveAesKey(password!!, saltBytes, KDF_ITERATIONS)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, ivBytes))
            storedBytes = cipher.doFinal(plainBytes)
        } else {
            saltBytes = null
            ivBytes = null
            storedBytes = plainBytes
        }

        val manifest = BackupManifest(
            formatVersion = BACKUP_FORMAT_VERSION,
            dbSchemaVersion = WordJourneyDatabase.SCHEMA_VERSION,
            appVersion = appVersion,
            createdAtEpochMs = nowEpochMs,
            isEncrypted = isEncrypted,
            saltBase64 = saltBytes?.let { Base64.getEncoder().encodeToString(it) },
            ivBase64 = ivBytes?.let { Base64.getEncoder().encodeToString(it) },
            kdfIterations = KDF_ITERATIONS,
            payloadSha256 = payloadHash,
            planCount = payload.plans.size,
            assignmentCount = payload.assignments.size,
            completedChapterCount = payload.completedChapters.size,
            sessionCount = payload.sessions.size,
            noteCount = payload.notes.size,
            bookmarkCount = payload.bookmarks.size
        )

        val manifestBytes = json.encodeToString(manifest).toByteArray(Charsets.UTF_8)

        ZipOutputStream(outputStream).use { zos ->
            zos.putNextEntry(ZipEntry(MANIFEST_ENTRY))
            zos.write(manifestBytes)
            zos.closeEntry()

            val payloadEntryName = if (isEncrypted) PAYLOAD_ENCRYPTED_ENTRY else PAYLOAD_PLAIN_ENTRY
            zos.putNextEntry(ZipEntry(payloadEntryName))
            zos.write(storedBytes)
            zos.closeEntry()
        }

        return manifest
    }

    fun readAndValidateZipBackup(
        inputStream: InputStream,
        password: String? = null,
        existingCompletedIds: Set<String> = emptySet(),
        existingSessionIds: Set<String> = emptySet(),
        existingPlanIds: Set<String> = emptySet()
    ): BackupValidationResult {
        val zipBytes = try {
            inputStream.readBytes()
        } catch (e: Exception) {
            return BackupValidationResult.Invalid("Could not read backup file: ${e.message}")
        }

        var manifestBytes: ByteArray? = null
        var plainBytes: ByteArray? = null
        var encBytes: ByteArray? = null

        try {
            ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    when (entry.name) {
                        MANIFEST_ENTRY -> manifestBytes = zis.readBytes()
                        PAYLOAD_PLAIN_ENTRY -> plainBytes = zis.readBytes()
                        PAYLOAD_ENCRYPTED_ENTRY -> encBytes = zis.readBytes()
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        } catch (_: Exception) {
            return BackupValidationResult.Invalid("Corrupted ZIP archive: file could not be extracted.")
        }

        if (manifestBytes == null) {
            return BackupValidationResult.Invalid("Invalid backup: missing manifest.json.")
        }

        val manifest = try {
            json.decodeFromString<BackupManifest>(String(manifestBytes!!, Charsets.UTF_8))
        } catch (e: Exception) {
            return BackupValidationResult.Invalid("Invalid backup manifest: ${e.message}")
        }

        if (manifest.formatVersion > BACKUP_FORMAT_VERSION) {
            return BackupValidationResult.Invalid(
                "Incompatible backup version (${manifest.formatVersion}). Please update The Word Journey to restore backups newer than format v$BACKUP_FORMAT_VERSION."
            )
        }
        if (manifest.dbSchemaVersion > WordJourneyDatabase.SCHEMA_VERSION) {
            return BackupValidationResult.Invalid(
                "Incompatible database schema version (${manifest.dbSchemaVersion}). This app supports up to v${WordJourneyDatabase.SCHEMA_VERSION}."
            )
        }

        val decryptedBytes: ByteArray = if (manifest.isEncrypted) {
            if (encBytes == null) {
                return BackupValidationResult.Invalid("Corrupted backup: manifest says encrypted, but payload.enc is missing.")
            }
            if (password.isNullOrEmpty()) {
                return BackupValidationResult.PasswordRequired(manifest)
            }
            val salt = manifest.saltBase64?.let { runCatching { Base64.getDecoder().decode(it) }.getOrNull() }
                ?: return BackupValidationResult.Invalid("Corrupted backup: missing encryption salt.")
            val iv = manifest.ivBase64?.let { runCatching { Base64.getDecoder().decode(it) }.getOrNull() }
                ?: return BackupValidationResult.Invalid("Corrupted backup: missing encryption IV.")
            try {
                val key = deriveAesKey(password, salt, manifest.kdfIterations)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
                cipher.doFinal(encBytes)
            } catch (_: Exception) {
                return BackupValidationResult.Invalid("Incorrect password or corrupted encrypted backup.")
            }
        } else {
            plainBytes ?: return BackupValidationResult.Invalid("Invalid backup: missing payload.json.")
        }

        val actualHash = sha256Hex(decryptedBytes)
        if (!actualHash.equals(manifest.payloadSha256, ignoreCase = true)) {
            return BackupValidationResult.Invalid("Backup integrity check failed: SHA-256 checksum mismatch. The file may be corrupted or modified.")
        }

        val payload = try {
            json.decodeFromString<BackupPayload>(String(decryptedBytes, Charsets.UTF_8))
        } catch (e: Exception) {
            return BackupValidationResult.Invalid("Invalid backup payload JSON: ${e.message}")
        }

        // Compute duplicate detection and next pending reading preview
        val dupChapters = payload.completedChapters.map { it.chapterCanonicalId }.filter { it in existingCompletedIds }.toSet()
        val dupSessions = payload.sessions.map { it.id }.filter { it in existingSessionIds }.toSet()
        val dupPlans = payload.plans.map { it.id }.filter { it in existingPlanIds }.toSet()

        val activePlanId = payload.settings?.activePlanId ?: payload.plans.firstOrNull { it.isActive }?.id ?: payload.plans.firstOrNull()?.id
        val currentVersionId = payload.planVersions.firstOrNull { it.planId == activePlanId && it.isCurrent }?.id
            ?: payload.planVersions.firstOrNull { it.planId == activePlanId }?.id
        val completedChapterSet = payload.completedChapters.map { it.chapterCanonicalId }.toSet()
        val nextPending = if (currentVersionId != null) {
            val segsByAssignment = payload.segments.groupBy { it.assignmentId }
            payload.assignments
                .filter { it.planVersionId == currentVersionId }
                .sortedBy { it.readingNumber }
                .firstOrNull { a ->
                    val requiredChapters = segsByAssignment[a.id].orEmpty()
                        .filter { it.startVerse == null }
                        .flatMap { seg ->
                            (seg.startChapter..seg.endChapter).map { ch ->
                                com.thewordjourney.app.data.model.BibleCanon.chapterCanonicalId(seg.bookId, ch)
                            }
                        }
                    if (requiredChapters.isEmpty()) !a.confirmedCompleted
                    else !requiredChapters.all { it in completedChapterSet }
                }?.readingNumber
        } else null

        return BackupValidationResult.Valid(
            BackupPreviewResult(
                manifest = manifest,
                payload = payload,
                duplicateCompletedChapterIds = dupChapters,
                duplicateSessionIds = dupSessions,
                duplicatePlanIds = dupPlans,
                nextPendingReadingNumber = nextPending
            )
        )
    }

    fun exportToBytes(
        payload: BackupPayload,
        password: String? = null,
        appVersion: String = "1.0.0",
        nowEpochMs: Long = System.currentTimeMillis()
    ): Pair<ByteArray, BackupManifest> {
        val baos = ByteArrayOutputStream()
        val manifest = createZipBackup(payload, baos, password, appVersion, nowEpochMs)
        return baos.toByteArray() to manifest
    }

    private fun deriveAesKey(password: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val keyBytes = factory.generateSecret(spec).encoded
        spec.clearPassword()
        return SecretKeySpec(keyBytes, "AES")
    }
}
