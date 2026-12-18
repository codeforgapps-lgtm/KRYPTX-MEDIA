package com.kryptx.media

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

enum class DownloadStatus {
    IDLE, PREPARING, DOWNLOADING, MERGING, PAUSED, COMPLETED, FAILED, CANCELLED
}

data class FormatOption(
    val id: String,
    val label: String,
    val badge: String,
    val subLabel: String,
    val formatArg: String,
    val ext: String,
    val isAudio: Boolean,
    val height: Int,
    val sizeBytes: Long
)

data class FetchedVideoInfo(
    val url: String,
    val title: String,
    val thumbnail: String?,
    val durationSec: Long,
    val uploader: String,
    val videoFormats: List<FormatOption>,
    val audioFormats: List<FormatOption>,
    val clientArg: String = ""
)

data class ActiveDownload(
    val url: String,
    val title: String,
    val thumbnail: String?,
    val qualityLabel: String,
    val formatArg: String,
    val mergeExt: String,
    val isAudio: Boolean,
    val clientArg: String = "",
    val progress: Float = 0f,
    val statusText: String = "Preparing...",
    val speedText: String = "--",
    val sizeText: String = "--",
    val etaText: String = "--",
    val state: DownloadStatus = DownloadStatus.PREPARING,
    val outputPath: String? = null
)

data class HistoryEntry(
    val id: String,
    val url: String,
    val title: String,
    val qualityLabel: String,
    val isAudio: Boolean,
    val filePath: String?,
    val status: String,
    val timestampMs: Long
)

data class LocalMediaItem(
    val id: String,
    val title: String,
    val path: String,
    val sizeBytes: Long,
    val isAudio: Boolean,
    val dateMs: Long
)

object DownloadBus {
    val engineReady = MutableStateFlow(false)
    val ffmpegReady = MutableStateFlow(false)
    val aria2cReady = MutableStateFlow(false)
    val engineStatus = MutableStateFlow("Initializing yt-dlp...")

    val activeDownload = MutableStateFlow<ActiveDownload?>(null)
    val historyList = MutableStateFlow<List<HistoryEntry>>(emptyList())
    val localFiles = MutableStateFlow<List<LocalMediaItem>>(emptyList())

    val fastMode = MutableStateFlow(true)
    val useAria2c = MutableStateFlow(false)
    val defaultMaxHeight = MutableStateFlow(2160)

    val requestedTab = MutableStateFlow<Int?>(null)
    val pendingUrl = MutableStateFlow<String?>(null)
    val pendingAutoPaste = MutableStateFlow(false)
    val selectedPlayItem = MutableStateFlow<LocalMediaItem?>(null)
}

object PrefsRepo {
    private const val PREFS_NAME = "kryptx_dl_prefs"
    private const val KEY_FAST = "fast_mode"
    private const val KEY_ARIA = "use_aria2c"
    private const val KEY_MAX_H = "default_max_height"
    private const val KEY_HISTORY = "history_json"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadIntoBus(context: Context) {
        val p = prefs(context)
        DownloadBus.fastMode.value = p.getBoolean(KEY_FAST, true)
        DownloadBus.useAria2c.value = p.getBoolean(KEY_ARIA, false)
        DownloadBus.defaultMaxHeight.value = p.getInt(KEY_MAX_H, 2160)
        DownloadBus.historyList.value = loadHistory(context)
    }

    fun setFastMode(context: Context, enabled: Boolean) {
        DownloadBus.fastMode.value = enabled
        prefs(context).edit().putBoolean(KEY_FAST, enabled).apply()
    }

    fun setUseAria2c(context: Context, enabled: Boolean) {
        DownloadBus.useAria2c.value = enabled
        prefs(context).edit().putBoolean(KEY_ARIA, enabled).apply()
    }

    fun setDefaultMaxHeight(context: Context, height: Int) {
        DownloadBus.defaultMaxHeight.value = height
        prefs(context).edit().putInt(KEY_MAX_H, height).apply()
    }

    fun addHistory(context: Context, entry: HistoryEntry) {
        val current = loadHistory(context).toMutableList()
        current.add(0, entry)
        val trimmed = current.take(80)
        saveHistory(context, trimmed)
        DownloadBus.historyList.value = trimmed
    }

    fun deleteHistoryItem(context: Context, id: String) {
        val updated = loadHistory(context).filterNot { it.id == id }
        saveHistory(context, updated)
        DownloadBus.historyList.value = updated
    }

    fun clearHistory(context: Context) {
        saveHistory(context, emptyList())
        DownloadBus.historyList.value = emptyList()
    }

    private fun saveHistory(context: Context, list: List<HistoryEntry>) {
        val arr = JSONArray()
        for (item in list) {
            val obj = JSONObject()
                .put("id", item.id)
                .put("url", item.url)
                .put("title", item.title)
                .put("qualityLabel", item.qualityLabel)
                .put("isAudio", item.isAudio)
                .put("filePath", item.filePath ?: "")
                .put("status", item.status)
                .put("timestampMs", item.timestampMs)
            arr.put(obj)
        }
        prefs(context).edit().putString(KEY_HISTORY, arr.toString()).apply()
    }

    private fun loadHistory(context: Context): List<HistoryEntry> {
        val raw = prefs(context).getString(KEY_HISTORY, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        HistoryEntry(
                            id = o.optString("id"),
                            url = o.optString("url"),
                            title = o.optString("title"),
                            qualityLabel = o.optString("qualityLabel"),
                            isAudio = o.optBoolean("isAudio"),
                            filePath = o.optString("filePath").ifBlank { null },
                            status = o.optString("status"),
                            timestampMs = o.optLong("timestampMs")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}

object MediaStorageHelper {
    private val videoExts = setOf("mp4", "mkv", "webm", "mov", "3gp")
    private val audioExts = setOf("mp3", "m4a", "opus", "ogg", "wav", "flac")

    fun appDownloadsDir(context: Context): File {
        val dir = File(context.filesDir, "downloads")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun scanLocalFiles(context: Context): List<LocalMediaItem> {
        val dir = appDownloadsDir(context)
        val files = dir.listFiles().orEmpty()
        return files
            .filter { f ->
                f.isFile &&
                    !f.name.endsWith(".part") &&
                    !f.name.endsWith(".ytdl") &&
                    !f.name.endsWith(".temp")
            }
            .mapNotNull { f ->
                val ext = f.extension.lowercase(Locale.US)
                val isAudio = ext in audioExts
                val isVideo = ext in videoExts
                if (!isVideo && !isAudio) return@mapNotNull null
                LocalMediaItem(
                    id = f.absolutePath,
                    title = f.nameWithoutExtension,
                    path = f.absolutePath,
                    sizeBytes = f.length(),
                    isAudio = isAudio,
                    dateMs = f.lastModified()
                )
            }
            .sortedByDescending { it.dateMs }
    }

    fun refreshLocalFiles(context: Context) {
        DownloadBus.localFiles.value = scanLocalFiles(context)
    }

    fun cleanupTempFiles(context: Context): Int {
        val dir = appDownloadsDir(context)
        var removed = 0
        dir.listFiles().orEmpty().forEach { f ->
            if (f.isFile && (f.name.endsWith(".part") || f.name.endsWith(".ytdl") || f.name.endsWith(".temp"))) {
                if (f.delete()) removed++
            }
        }
        return removed
    }

    fun formatSize(bytes: Long): String {
        if (bytes <= 0L) return "Size auto"
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1024.0) String.format(Locale.US, "%.2f GB", mb / 1024.0)
        else String.format(Locale.US, "%.1f MB", mb)
    }

    fun formatDuration(sec: Long): String {
        if (sec <= 0L) return "--:--"
        val h = sec / 3600
        val m = (sec % 3600) / 60
        val s = sec % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        else String.format(Locale.US, "%02d:%02d", m, s)
    }
}
