package com.kryptx.media

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.util.Locale
import java.util.UUID

class DownloadEngineService : Service() {

    companion object {
        const val ACTION_START = "com.kryptx.media.ACTION_START"
        const val ACTION_PAUSE = "com.kryptx.media.ACTION_PAUSE"
        const val ACTION_RESUME = "com.kryptx.media.ACTION_RESUME"
        const val ACTION_CANCEL = "com.kryptx.media.ACTION_CANCEL"
        const val ACTION_TOGGLE_FAST = "com.kryptx.media.ACTION_TOGGLE_FAST"

        const val EXTRA_URL = "url"
        const val EXTRA_TITLE = "title"
        const val EXTRA_THUMB = "thumb"
        const val EXTRA_QUALITY = "quality"
        const val EXTRA_FORMAT_ARG = "format_arg"
        const val EXTRA_MERGE_EXT = "merge_ext"
        const val EXTRA_IS_AUDIO = "is_audio"
        const val EXTRA_CLIENT_ARG = "client_arg"

        private const val PROCESS_ID = "kryptx_active_dl"
        private const val CHANNEL_PROGRESS = "kryptx_download_progress"
        private const val CHANNEL_DONE = "kryptx_download_done"
        private const val NOTIF_ID = 2001
        private const val DONE_NOTIF_ID = 2002

        private val speedRegex = Regex("""at\s+([^\s]+/s)""")
        private val sizeRegex = Regex("""of\s+~?([^\s]+)""")
        private val ytClientOrder = listOf(
            "android_vr,android",
            "tv,web_embedded",
            "ios,mweb",
            ""
        )

        suspend fun fetchFormats(context: Context, url: String): FetchedVideoInfo {
            if (!DownloadBus.engineReady.value) {
                YoutubeDL.getInstance().init(context)
                DownloadBus.engineReady.value = true
            }

            val isYoutube = url.contains("youtu.be", true) || url.contains("youtube.com", true)
            val hasCookies = YoutubeCookieHelper.hasCookies(context)
            val cookiePath = YoutubeCookieHelper.cookiesFile(context).absolutePath
            val clientsToTry = if (isYoutube) ytClientOrder else listOf("")

            var lastError: Throwable? = null
            for (client in clientsToTry) {
                try {
                    val req = YoutubeDLRequest(url).apply {
                        addOption("-J")
                        addOption("--no-playlist")
                        addOption("--no-warnings")
                        addOption("--force-ipv4")
                        addOption("--socket-timeout", "15")
                        if (client.isNotEmpty()) {
                            addOption("--extractor-args", "youtube:player_client=$client")
                        }
                        if (isYoutube && hasCookies) {
                            addOption("--cookies", cookiePath)
                        }
                    }
                    val resp = YoutubeDL.getInstance().execute(req, "kryptx_info_${System.currentTimeMillis()}")
                    val json = JSONObject(resp.out)
                    return parseFetchedInfo(url, json, client)
                } catch (e: Throwable) {
                    lastError = e
                }
            }

            val rawMsg = lastError?.message.orEmpty()
            if (rawMsg.contains("sign in", true) || rawMsg.contains("bot", true)) {
                throw RuntimeException("YouTube ne sign-in maanga. Settings -> 'Update yt-dlp (Nightly)' dabao ya 'YouTube Sign-In' karo.")
            }
            throw lastError ?: RuntimeException("Video formats fetch nahi ho paaye")
        }

        private fun parseFetchedInfo(url: String, json: JSONObject, clientArg: String): FetchedVideoInfo {
            val title = json.optString("title").ifBlank { "Video Download" }
            val thumbnail = json.optString("thumbnail").ifBlank { null }
            val duration = json.optLong("duration", 0L)
            val uploader = json.optString("uploader").ifBlank { json.optString("extractor_key") }

            val formatsArr = json.optJSONArray("formats")
            val bestByHeight = linkedMapOf<Int, Pair<Long, String>>()
            var bestAudioSize = 0L

            if (formatsArr != null) {
                for (i in 0 until formatsArr.length()) {
                    val f = formatsArr.getJSONObject(i)
                    val vcodec = f.optString("vcodec", "none")
                    val acodec = f.optString("acodec", "none")
                    val height = f.optInt("height", 0)
                    val size = f.optLong("filesize", 0L).takeIf { it > 0L }
                        ?: f.optLong("filesize_approx", 0L)
                    val ext = f.optString("ext", "mp4")

                    if (vcodec == "none" && acodec != "none") {
                        if (size > bestAudioSize) bestAudioSize = size
                    } else if (vcodec != "none" && height >= 144) {
                        val existing = bestByHeight[height]
                        if (existing == null || size > existing.first) {
                            bestByHeight[height] = size to ext
                        }
                    }
                }
            }

            val videoOptions = mutableListOf<FormatOption>()
            val sortedHeights = bestByHeight.keys.sortedDescending()
            val targetHeights = sortedHeights.filter {
                it in listOf(2160, 1440, 1080, 720, 480, 360, 240)
            }.ifEmpty { sortedHeights.take(6) }

            for (h in targetHeights) {
                val info = bestByHeight[h] ?: continue
                val totalEst = if (info.first > 0L) info.first + bestAudioSize else 0L
                val isHighRes = h > 1080
                val mergeExt = if (isHighRes) "mkv" else "mp4"
                val badge = when {
                    h >= 2160 -> "4K"
                    h >= 1440 -> "2K"
                    h >= 1080 -> "FHD"
                    h >= 720 -> "HD"
                    else -> "SD"
                }
                val fmtExpr = if (isHighRes) {
                    "bestvideo[height<=$h]+bestaudio/best[height<=$h]/best"
                } else {
                    "bestvideo[height<=$h][ext=mp4]+bestaudio[ext=m4a]/bestvideo[height<=$h]+bestaudio/best[height<=$h]/best"
                }
                videoOptions.add(
                    FormatOption(
                        id = "v_$h",
                        label = "${h}p$badge",
                        badge = badge,
                        subLabel = "${mergeExt.uppercase(Locale.US)} • Original Audio • ${MediaStorageHelper.formatSize(totalEst)}",
                        formatArg = fmtExpr,
                        ext = mergeExt,
                        isAudio = false,
                        height = h,
                        sizeBytes = totalEst
                    )
                )
            }

            if (videoOptions.isEmpty()) {
                videoOptions.add(
                    FormatOption(
                        id = "v_best",
                        label = "Best Available",
                        badge = "AUTO",
                        subLabel = "MP4 • Original Audio • Auto",
                        formatArg = "bestvideo+bestaudio/best",
                        ext = "mp4",
                        isAudio = false,
                        height = 2160,
                        sizeBytes = 0L
                    )
                )
            }

            val estMp3 = if (duration > 0L) (duration * 24_000L) else bestAudioSize
            val audioOptions = listOf(
                FormatOption(
                    id = "a_320",
                    label = "MP3 320 kbps",
                    badge = "HQ",
                    subLabel = "Best Music Quality • ${MediaStorageHelper.formatSize((duration * 40_000L).coerceAtLeast(0L))}",
                    formatArg = "320K",
                    ext = "mp3",
                    isAudio = true,
                    height = 0,
                    sizeBytes = duration * 40_000L
                ),
                FormatOption(
                    id = "a_192",
                    label = "MP3 192 kbps",
                    badge = "STD",
                    subLabel = "Balanced Audio • ${MediaStorageHelper.formatSize(estMp3)}",
                    formatArg = "192K",
                    ext = "mp3",
                    isAudio = true,
                    height = 0,
                    sizeBytes = estMp3
                ),
                FormatOption(
                    id = "a_m4a",
                    label = "M4A Original",
                    badge = "ORIG",
                    subLabel = "Fast Extract • ${MediaStorageHelper.formatSize(bestAudioSize)}",
                    formatArg = "0",
                    ext = "m4a",
                    isAudio = true,
                    height = 0,
                    sizeBytes = bestAudioSize
                )
            )

            return FetchedVideoInfo(
                url = url,
                title = title,
                thumbnail = thumbnail,
                durationSec = duration,
                uploader = uploader,
                videoFormats = videoOptions,
                audioFormats = audioOptions,
                clientArg = clientArg
            )
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var nm: NotificationManager

    @Volatile private var pauseRequested = false
    @Volatile private var cancelRequested = false
    @Volatile private var isBusy = false
    private var lastNotifUpdateMs = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        createChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val url = intent.getStringExtra(EXTRA_URL) ?: return START_NOT_STICKY
                val dl = ActiveDownload(
                    url = url,
                    title = intent.getStringExtra(EXTRA_TITLE) ?: "KRYPTX Download",
                    thumbnail = intent.getStringExtra(EXTRA_THUMB),
                    qualityLabel = intent.getStringExtra(EXTRA_QUALITY) ?: "Best",
                    formatArg = intent.getStringExtra(EXTRA_FORMAT_ARG) ?: "bestvideo+bestaudio/best",
                    mergeExt = intent.getStringExtra(EXTRA_MERGE_EXT) ?: "mp4",
                    isAudio = intent.getBooleanExtra(EXTRA_IS_AUDIO, false),
                    clientArg = intent.getStringExtra(EXTRA_CLIENT_ARG) ?: "",
                    state = DownloadStatus.PREPARING,
                    statusText = "Starting engine..."
                )
                startDownloadTask(dl, isResume = false)
            }
            ACTION_PAUSE -> {
                pauseRequested = true
                cancelRequested = false
                try { YoutubeDL.getInstance().destroyProcessById(PROCESS_ID) } catch (_: Throwable) {}
                DownloadBus.activeDownload.value?.let { cur ->
                    val paused = cur.copy(state = DownloadStatus.PAUSED, statusText = "Paused")
                    DownloadBus.activeDownload.value = paused
                    nm.notify(NOTIF_ID, buildProgressNotification(paused))
                }
            }
            ACTION_RESUME -> {
                val cur = DownloadBus.activeDownload.value
                if (cur != null && !isBusy) {
                    startDownloadTask(cur.copy(state = DownloadStatus.PREPARING, statusText = "Resuming..."), isResume = true)
                }
            }
            ACTION_CANCEL -> {
                cancelRequested = true
                pauseRequested = false
                try { YoutubeDL.getInstance().destroyProcessById(PROCESS_ID) } catch (_: Throwable) {}
                MediaStorageHelper.cleanupTempFiles(this)
                DownloadBus.activeDownload.value?.let { cur ->
                    PrefsRepo.addHistory(
                        this,
                        HistoryEntry(
                            id = UUID.randomUUID().toString(),
                            url = cur.url,
                            title = cur.title,
                            qualityLabel = cur.qualityLabel,
                            isAudio = cur.isAudio,
                            filePath = null,
                            status = "Cancelled",
                            timestampMs = System.currentTimeMillis()
                        )
                    )
                }
                DownloadBus.activeDownload.value = null
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
            ACTION_TOGGLE_FAST -> {
                val next = !DownloadBus.fastMode.value
                PrefsRepo.setFastMode(this, next)
                DownloadBus.activeDownload.value?.let { cur ->
                    nm.notify(NOTIF_ID, buildProgressNotification(cur))
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun startDownloadTask(initial: ActiveDownload, isResume: Boolean) {
        if (isBusy) return
        isBusy = true
        pauseRequested = false
        cancelRequested = false

        DownloadBus.activeDownload.value = initial
        startFg(buildProgressNotification(initial))

        scope.launch {
            val outDir = MediaStorageHelper.appDownloadsDir(this@DownloadEngineService)
            val beforeFiles = outDir.listFiles()?.map { it.absolutePath }?.toSet().orEmpty()

            try {
                if (!DownloadBus.engineReady.value) {
                    YoutubeDL.getInstance().init(this@DownloadEngineService)
                    DownloadBus.engineReady.value = true
                }

                val safeTitle = initial.title
                    .replace(Regex("""[\\/:*?"<>|]"""), " ")
                    .trim()
                    .take(70)
                    .ifBlank { "KRYPTX_Video" }

                val outTemplate = File(outDir, "$safeTitle [${initial.qualityLabel}].%(ext)s").absolutePath
                val isYoutube = initial.url.contains("youtu.be", true) || initial.url.contains("youtube.com", true)

                val request = YoutubeDLRequest(initial.url).apply {
                    addOption("--no-playlist")
                    addOption("--no-mtime")
                    addOption("--continue")
                    addOption("--newline")
                    addOption("--force-ipv4")
                    addOption("-o", outTemplate)

                    if (isYoutube && initial.clientArg.isNotBlank()) {
                        addOption("--extractor-args", "youtube:player_client=${initial.clientArg}")
                    }
                    if (isYoutube && YoutubeCookieHelper.hasCookies(this@DownloadEngineService)) {
                        addOption("--cookies", YoutubeCookieHelper.cookiesFile(this@DownloadEngineService).absolutePath)
                    }

                    if (DownloadBus.fastMode.value) {
                        addOption("--concurrent-fragments", "8")
                        if (DownloadBus.useAria2c.value && DownloadBus.aria2cReady.value) {
                            addOption("--downloader", "libaria2c.so")
                            addOption("--downloader-args", "aria2c:-x 8 -s 8 -k 1M")
                        }
                    } else {
                        addOption("--concurrent-fragments", "2")
                    }

                    if (initial.isAudio) {
                        addOption("-x")
                        addOption("--audio-format", initial.mergeExt)
                        addOption("--audio-quality", initial.formatArg)
                    } else {
                        addOption("-f", initial.formatArg)
                        addOption("--merge-output-format", initial.mergeExt)
                    }
                }

                val startState = initial.copy(
                    state = DownloadStatus.DOWNLOADING,
                    statusText = if (isResume) "Resuming download..." else "Downloading..."
                )
                DownloadBus.activeDownload.value = startState
                nm.notify(NOTIF_ID, buildProgressNotification(startState))

                YoutubeDL.getInstance().execute(request, PROCESS_ID) { progress, etaInSeconds, line ->
                    if (pauseRequested || cancelRequested) return@execute
                    val merging = line.contains("[Merger]", true) ||
                        line.contains("[ExtractAudio]", true) ||
                        line.contains("[ffmpeg]", true)

                    val speed = speedRegex.find(line)?.groupValues?.getOrNull(1)
                    val size = sizeRegex.find(line)?.groupValues?.getOrNull(1)
                    val cur = DownloadBus.activeDownload.value ?: startState
                    val etaText = if (etaInSeconds > 0) "${etaInSeconds}s left" else cur.etaText

                    val updated = cur.copy(
                        progress = progress.coerceIn(0f, 100f) / 100f,
                        statusText = if (merging) "Merging audio & video..." else "Downloading...",
                        speedText = speed ?: cur.speedText,
                        sizeText = size ?: cur.sizeText,
                        etaText = etaText,
                        state = if (merging) DownloadStatus.MERGING else DownloadStatus.DOWNLOADING
                    )
                    DownloadBus.activeDownload.value = updated

                    val now = System.currentTimeMillis()
                    if (now - lastNotifUpdateMs >= 450L || merging) {
                        lastNotifUpdateMs = now
                        nm.notify(NOTIF_ID, buildProgressNotification(updated))
                    }
                }

                if (pauseRequested || cancelRequested) return@launch

                val outputFile = outDir.listFiles()
                    .orEmpty()
                    .filter { f ->
                        f.isFile &&
                            !f.name.endsWith(".part") &&
                            !f.name.endsWith(".ytdl") &&
                            !f.name.endsWith(".temp")
                    }
                    .sortedByDescending { it.lastModified() }
                    .firstOrNull { it.absolutePath !in beforeFiles }
                    ?: outDir.listFiles()
                        .orEmpty()
                        .filter { it.isFile && !it.name.endsWith(".part") && !it.name.endsWith(".ytdl") }
                        .maxByOrNull { it.lastModified() }

                outputFile?.let { publishToPublicDownloads(it, initial.isAudio) }
                MediaStorageHelper.refreshLocalFiles(this@DownloadEngineService)

                val done = initial.copy(
                    progress = 1f,
                    statusText = "Completed • Ready in Player",
                    speedText = "Done",
                    etaText = "0s",
                    state = DownloadStatus.COMPLETED,
                    outputPath = outputFile?.absolutePath
                )
                DownloadBus.activeDownload.value = done

                PrefsRepo.addHistory(
                    this@DownloadEngineService,
                    HistoryEntry(
                        id = UUID.randomUUID().toString(),
                        url = initial.url,
                        title = initial.title,
                        qualityLabel = initial.qualityLabel,
                        isAudio = initial.isAudio,
                        filePath = outputFile?.absolutePath,
                        status = "Completed",
                        timestampMs = System.currentTimeMillis()
                    )
                )

                showCompletedNotification(done)
                ServiceCompat.stopForeground(this@DownloadEngineService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
            } catch (e: Throwable) {
                if (pauseRequested) {
                    val paused = (DownloadBus.activeDownload.value ?: initial).copy(
                        state = DownloadStatus.PAUSED,
                        statusText = "Paused • Tap Resume"
                    )
                    DownloadBus.activeDownload.value = paused
                    nm.notify(NOTIF_ID, buildProgressNotification(paused))
                } else if (!cancelRequested) {
                    val failed = (DownloadBus.activeDownload.value ?: initial).copy(
                        state = DownloadStatus.FAILED,
                        statusText = e.message?.take(100) ?: "Download failed"
                    )
                    DownloadBus.activeDownload.value = failed
                    PrefsRepo.addHistory(
                        this@DownloadEngineService,
                        HistoryEntry(
                            id = UUID.randomUUID().toString(),
                            url = initial.url,
                            title = initial.title,
                            qualityLabel = initial.qualityLabel,
                            isAudio = initial.isAudio,
                            filePath = null,
                            status = "Failed",
                            timestampMs = System.currentTimeMillis()
                        )
                    )
                    ServiceCompat.stopForeground(this@DownloadEngineService, ServiceCompat.STOP_FOREGROUND_DETACH)
                    nm.notify(DONE_NOTIF_ID, buildSimpleNotification("Download Failed", failed.statusText))
                    stopSelf()
                }
            } finally {
                isBusy = false
            }
        }
    }

    private fun publishToPublicDownloads(file: File, isAudio: Boolean) {
        try {
            val mime = when (file.extension.lowercase(Locale.US)) {
                "mp3" -> "audio/mpeg"
                "m4a" -> "audio/mp4"
                "mkv" -> "video/x-matroska"
                "webm" -> "video/webm"
                else -> if (isAudio) "audio/*" else "video/mp4"
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, file.name)
                    put(MediaStore.Downloads.MIME_TYPE, mime)
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/KRYPTX")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return
                contentResolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(file).use { input -> input.copyTo(out) }
                }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                contentResolver.update(uri, values, null, null)
            } else {
                @Suppress("DEPRECATION")
                val pubDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "KRYPTX")
                if (!pubDir.exists()) pubDir.mkdirs()
                val dest = File(pubDir, file.name)
                file.copyTo(dest, overwrite = true)
                MediaScannerConnection.scanFile(this, arrayOf(dest.absolutePath), arrayOf(mime), null)
            }
        } catch (_: Throwable) {}
    }

    private fun startFg(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    private fun buildProgressNotification(dl: ActiveDownload): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra("auto_paste", true)
        }
        val openPi = PendingIntent.getActivity(
            this, 10, openIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pauseResumeAction = if (dl.state == DownloadStatus.PAUSED) ACTION_RESUME else ACTION_PAUSE
        val pauseResumeLabel = if (dl.state == DownloadStatus.PAUSED) "RESUME" else "PAUSE"
        val prPi = PendingIntent.getService(
            this, 11, Intent(this, DownloadEngineService::class.java).apply { action = pauseResumeAction },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val cancelPi = PendingIntent.getService(
            this, 12, Intent(this, DownloadEngineService::class.java).apply { action = ACTION_CANCEL },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val fastLabel = if (DownloadBus.fastMode.value) "FAST: ON" else "FAST: OFF"
        val fastPi = PendingIntent.getService(
            this, 13, Intent(this, DownloadEngineService::class.java).apply { action = ACTION_TOGGLE_FAST },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pct = (dl.progress * 100).toInt().coerceIn(0, 100)
        val details = if (dl.state == DownloadStatus.PAUSED) {
            "Paused at $pct% • Tap Resume"
        } else {
            "$pct% •${dl.speedText} • ${dl.sizeText} •${dl.etaText}"
        }

        val modeTag = if (DownloadBus.fastMode.value) "Fast Mode" else "Standard"
        return NotificationCompat.Builder(this, CHANNEL_PROGRESS)
            .setSmallIcon(R.drawable.ic_kryptx_dl_logo)
            .setContentTitle("${dl.title} (${dl.qualityLabel})")
            .setContentText(details)
            .setSubText("$modeTag • KRYPTX")
            .setProgress(100, pct, dl.state == DownloadStatus.PREPARING || dl.state == DownloadStatus.MERGING)
            .setOngoing(dl.state != DownloadStatus.PAUSED)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPi)
            .addAction(0, pauseResumeLabel, prPi)
            .addAction(0, "CANCEL", cancelPi)
            .addAction(0, fastLabel, fastPi)
            .build()
    }

    private fun showCompletedNotification(dl: ActiveDownload) {
        val playIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra("open_tab", 1)
        }
        val playPi = PendingIntent.getActivity(
            this, 20, playIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notif = NotificationCompat.Builder(this, CHANNEL_DONE)
            .setSmallIcon(R.drawable.ic_kryptx_dl_logo)
            .setContentTitle("Downloaded • ${dl.qualityLabel}")
            .setContentText("${dl.title} — Tap to play in KRYPTX Player")
            .setAutoCancel(true)
            .setContentIntent(playPi)
            .build()
        nm.notify(DONE_NOTIF_ID, notif)
    }

    private fun buildSimpleNotification(title: String, body: String): Notification {
        return NotificationCompat.Builder(this, CHANNEL_DONE)
            .setSmallIcon(R.drawable.ic_kryptx_dl_logo)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .build()
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_PROGRESS, "Live Downloads", NotificationManager.IMPORTANCE_LOW)
            )
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_DONE, "Download Alerts", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
    }
}
