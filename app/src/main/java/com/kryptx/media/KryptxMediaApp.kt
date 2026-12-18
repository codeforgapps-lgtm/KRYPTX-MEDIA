package com.kryptx.media

import android.app.Application
import com.yausername.aria2c.Aria2c
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class KryptxMediaApp : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        PrefsRepo.loadIntoBus(this)
        MediaStorageHelper.refreshLocalFiles(this)

        appScope.launch {
            try {
                YoutubeDL.getInstance().init(this@KryptxMediaApp)
                DownloadBus.engineReady.value = true
                DownloadBus.engineStatus.value = "yt-dlp Engine: Ready"
            } catch (e: Throwable) {
                DownloadBus.engineReady.value = false
                DownloadBus.engineStatus.value = "Engine init failed: ${e.message ?: "Error"}"
            }

            try {
                FFmpeg.getInstance().init(this@KryptxMediaApp)
                DownloadBus.ffmpegReady.value = true
            } catch (_: Throwable) {
                DownloadBus.ffmpegReady.value = false
            }

            try {
                Aria2c.getInstance().init(this@KryptxMediaApp)
                DownloadBus.aria2cReady.value = true
            } catch (_: Throwable) {
                DownloadBus.aria2cReady.value = false
            }

            if (DownloadBus.engineReady.value) {
                val ver = try {
                    YoutubeDL.getInstance().version(this@KryptxMediaApp) ?: "Ready"
                } catch (_: Throwable) {
                    "Ready"
                }
                val ffTag = if (DownloadBus.ffmpegReady.value) "FFmpeg OK" else "FFmpeg off"
                DownloadBus.engineStatus.value = "yt-dlp $ver • $ffTag"
            }
        }
    }
}
