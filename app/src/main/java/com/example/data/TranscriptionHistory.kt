package com.example.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import kotlin.math.max

data class TranscriptionHistoryEntry(
    val id: String,
    val timestampMs: Long,
    val text: String,
    val audioFileName: String,
    val durationMs: Long,
    val fileSizeBytes: Long,
    val model: String,
    val mode: String
)

object TranscriptionHistory {
    const val RETENTION_DAYS = 30L
    private const val DIRECTORY_NAME = "transcription_history"
    private const val INDEX_FILE_NAME = "index.json"

    @Volatile
    private var historyDirectory: File? = null

    private val updates = kotlinx.coroutines.flow.MutableStateFlow(0L)
    val changes: kotlinx.coroutines.flow.StateFlow<Long> = updates

    @Synchronized
    fun initialize(context: Context) {
        val directory = File(context.applicationContext.filesDir, DIRECTORY_NAME)
        if (!directory.exists()) directory.mkdirs()
        historyDirectory = directory
        cleanupExpired()
    }

    @Synchronized
    fun save(
        context: Context,
        sourceAudioFile: File,
        text: String,
        durationMs: Long,
        model: String,
        mode: String,
        timestampMs: Long = System.currentTimeMillis()
    ): TranscriptionHistoryEntry? {
        initializeIfNeeded(context)

        if (!sourceAudioFile.exists() || sourceAudioFile.length() <= 0L || text.isBlank()) return null

        val directory = requireNotNull(historyDirectory)
        if (!cleanupExpired(timestampMs)) return null

        val id = UUID.randomUUID().toString()
        val extension = sourceAudioFile.extension.lowercase().takeIf { it == "ogg" } ?: "m4a"
        val audioFileName = "$id.$extension"
        val destination = File(directory, audioFileName)
        val entry = TranscriptionHistoryEntry(
            id = id,
            timestampMs = timestampMs,
            text = text.trim(),
            audioFileName = audioFileName,
            durationMs = max(0L, durationMs),
            fileSizeBytes = sourceAudioFile.length(),
            model = model.removePrefix("models/"),
            mode = mode.lowercase()
        )

        try {
            val updatedEntries = requireNotNull(readEntries()) + entry
            sourceAudioFile.copyTo(destination, overwrite = false)
            writeEntries(updatedEntries.sortedByDescending { it.timestampMs })
            sourceAudioFile.delete()
            return entry
        } catch (e: Exception) {
            destination.delete()
            return null
        }
    }

    fun getAll(context: Context) = load(context).orEmpty()

    @Synchronized
    fun load(context: Context): List<TranscriptionHistoryEntry>? {
        initializeIfNeeded(context)
        cleanupExpired()
        return readEntries()?.sortedByDescending { it.timestampMs }
    }

    fun getAudioFile(context: Context, entry: TranscriptionHistoryEntry): File? {
        initializeIfNeeded(context)
        val file = File(requireNotNull(historyDirectory), entry.audioFileName)
        return file.takeIf { it.exists() && it.isFile }
    }

    @Synchronized
    fun delete(context: Context, id: String): Boolean {
        initializeIfNeeded(context)
        val entries = readEntries() ?: return false
        val entry = entries.firstOrNull { it.id == id } ?: return false
        val directory = requireNotNull(historyDirectory)
        return runCatching {
            writeEntries(entries.filterNot { it.id == id })
            val audio = File(directory, entry.audioFileName)
            !audio.exists() || audio.delete()
        }.getOrDefault(false)
    }

    @Synchronized
    fun clear(context: Context) {
        initializeIfNeeded(context)
        val directory = requireNotNull(historyDirectory)
        writeEntries(emptyList())
        directory.listFiles()?.filter { it.extension in setOf("ogg", "m4a") }
            ?.forEach { check(it.delete()) }
    }

    // Missing or malformed metadata is never permission to delete audio.
    @Synchronized
    fun cleanupExpired(nowMs: Long = System.currentTimeMillis()): Boolean {
        val directory = historyDirectory ?: return false
        val entries = readEntries() ?: return false
        val (expired, retained) = entries.partition { it.timestampMs <= nowMs - retentionWindowMs() }
        if (expired.isEmpty()) return true
        return runCatching {
            writeEntries(retained)
            expired.forEach { File(directory, it.audioFileName).delete() }
        }.isSuccess
    }

    private fun initializeIfNeeded(context: Context) {
        if (historyDirectory == null) initialize(context)
    }

    private fun retentionWindowMs(): Long = RETENTION_DAYS * 24L * 60L * 60L * 1000L

    private fun indexFile(): File = File(requireNotNull(historyDirectory), INDEX_FILE_NAME)

    private fun backupFile() = File(requireNotNull(historyDirectory), "index.json.bak")

    private fun decode(file: File): List<TranscriptionHistoryEntry>? = runCatching {
        val array = JSONArray(file.readText())
        List(array.length()) { i -> requireNotNull(array.getJSONObject(i).toEntry()) }
            .also { entries -> require(entries.distinctBy { it.audioFileName }.size == entries.size) }
    }.getOrNull()

    private fun readEntries(): List<TranscriptionHistoryEntry>? {
        val index = indexFile()
        val backup = backupFile()
        decode(index)?.let { return it }
        // Only a verified mirror may replace a broken index. Never sweep unindexed clips.
        decode(backup)?.let { return it }
        if (index.exists() || backup.exists()) return null
        val files = index.parentFile?.listFiles() ?: return null
        return if (files.none { it.extension in setOf("m4a", "ogg") }) emptyList() else null
    }

    private fun writeEntries(entries: List<TranscriptionHistoryEntry>) {
        val directory = requireNotNull(historyDirectory)
        val tempFile = File(directory, "$INDEX_FILE_NAME.tmp")
        val array = JSONArray()

        entries.forEach { entry ->
            array.put(JSONObject().apply {
                put("id", entry.id)
                put("timestampMs", entry.timestampMs)
                put("text", entry.text)
                put("audioFileName", entry.audioFileName)
                put("durationMs", entry.durationMs)
                put("fileSizeBytes", entry.fileSizeBytes)
                put("model", entry.model)
                put("mode", entry.mode)
            })
        }

        val serialized = array.toString()
        tempFile.writeText(serialized)
        val backup = backupFile()
        // Invalidate the old mirror before committing to prevent deleted entries resurfacing.
        if (backup.exists()) {
            if (decode(indexFile()) == null && decode(backup) != null) {
                check(backup.renameTo(indexFile()))
            } else {
                check(backup.delete())
            }
        }
        check(tempFile.renameTo(indexFile()))
        updates.value++
        runCatching {
            tempFile.writeText(serialized)
            check(tempFile.renameTo(backup))
        }.onFailure { tempFile.delete() }
    }

    private fun JSONObject.toEntry(): TranscriptionHistoryEntry? {
        val id = (opt("id") as? String)?.takeIf { it.isNotBlank() } ?: return null
        val audioFileName = optString("audioFileName").takeIf {
            it == "$id.m4a" || it == "$id.ogg"
        } ?: return null
        if (File(audioFileName).name != audioFileName || optLong("timestampMs") <= 0L) return null
        val text = (opt("text") as? String)?.takeIf { it.isNotBlank() } ?: return null
        return TranscriptionHistoryEntry(
            id = id,
            timestampMs = optLong("timestampMs"),
            text = text,
            audioFileName = audioFileName,
            durationMs = optLong("durationMs"),
            fileSizeBytes = optLong("fileSizeBytes"),
            model = optString("model", "unknown"),
            mode = optString("mode", "smart")
        )
    }
}
