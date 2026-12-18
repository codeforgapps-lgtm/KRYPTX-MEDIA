package com.kryptx.media

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay
import java.io.File
import java.util.Locale

@Composable
fun PlayerTabScreen(
    isFullscreen: Boolean,
    onFullscreenChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVolume = remember(audioManager) { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }

    val files by DownloadBus.localFiles.collectAsState()
    val picked by DownloadBus.selectedPlayItem.collectAsState()
    val currentItem = picked ?: files.firstOrNull()

    val exoPlayer = remember(context) {
        ExoPlayer.Builder(context).build()
    }

    var isPlaying by remember { mutableStateOf(false) }
    var posMs by remember { mutableLongStateOf(0L) }
    var durMs by remember { mutableLongStateOf(0L) }
    var showControls by remember { mutableStateOf(true) }
    var speed by remember { mutableFloatStateOf(1.0f) }

    var seekOverlayText by remember { mutableStateOf<String?>(null) }
    var brightnessIndicator by remember { mutableStateOf<Float?>(null) }
    var volumeIndicator by remember { mutableStateOf<Float?>(null) }

    LaunchedEffect(currentItem?.path) {
        val item = currentItem ?: return@LaunchedEffect
        val file = File(item.path)
        if (file.exists()) {
            exoPlayer.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true
        }
    }

    LaunchedEffect(exoPlayer) {
        while (true) {
            isPlaying = exoPlayer.isPlaying
            posMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            durMs = exoPlayer.duration.coerceAtLeast(0L)
            delay(350L)
        }
    }

    LaunchedEffect(seekOverlayText) {
        if (seekOverlayText != null) {
            delay(650L)
            seekOverlayText = null
        }
    }

    LaunchedEffect(brightnessIndicator) {
        if (brightnessIndicator != null) {
            delay(700L)
            brightnessIndicator = null
        }
    }

    LaunchedEffect(volumeIndicator) {
        if (volumeIndicator != null) {
            delay(700L)
            volumeIndicator = null
        }
    }

    LaunchedEffect(isFullscreen) {
        activity?.requestedOrientation = if (isFullscreen) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            exoPlayer.release()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
    ) {
        if (!isFullscreen) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    KryptxLogoBox(size = 38.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "KRYPTX PLAYER",
                            color = TextWhite,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.2.sp
                        )
                        Text(
                            text = "Downloaded Media (${files.size})",
                            color = TextSub,
                            fontSize = 11.sp
                        )
                    }
                }
                IconButton(onClick = { MediaStorageHelper.refreshLocalFiles(context) }) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Refresh", tint = CyanNeon)
                }
            }
        }

        // Video / Audio Stage with Just Player-style Gestures
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (isFullscreen) Modifier.fillMaxSize()
                    else Modifier
                        .padding(horizontal = 14.dp)
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(18.dp))
                        .border(1.3.dp, Brush.linearGradient(listOf(CyanNeon.copy(alpha = 0.7f), BlueGlow.copy(alpha = 0.5f))), RoundedCornerShape(18.dp))
                )
                .background(Color.Black)
        ) {
            if (currentItem != null) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            useController = false
                            keepScreenOn = true
                            player = exoPlayer
                        }
                    },
                    update = { view ->
                        view.player = exoPlayer
                    },
                    modifier = Modifier.fillMaxSize()
                )

                // Gesture Layer: Double-tap -10s / +10s + Brightness/Volume swipe
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onTap = { showControls = !showControls },
                                onDoubleTap = { offset ->
                                    if (offset.x < size.width / 2f) {
                                        exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                                        seekOverlayText = "-10s"
                                    } else {
                                        val limit = exoPlayer.duration.coerceAtLeast(0L)
                                        val target = exoPlayer.currentPosition + 10_000L
                                        exoPlayer.seekTo(if (limit > 0L) target.coerceAtMost(limit) else target)
                                        seekOverlayText = "+10s"
                                    }
                                }
                            )
                        }
                        .pointerInput(Unit) {
                            detectVerticalDragGestures { change, dragAmount ->
                                val delta = -dragAmount / (size.height.coerceAtLeast(1) * 0.9f)
                                if (change.position.x < size.width / 2f) {
                                    activity?.window?.let { win ->
                                        val lp = win.attributes
                                        val base = if (lp.screenBrightness < 0f) 0.5f else lp.screenBrightness
                                        val next = (base + delta).coerceIn(0.05f, 1.0f)
                                        lp.screenBrightness = next
                                        win.attributes = lp
                                        brightnessIndicator = next
                                    }
                                } else {
                                    val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume
                                    val nextPct = (current + delta).coerceIn(0f, 1f)
                                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, (nextPct * maxVolume).toInt(), 0)
                                    volumeIndicator = nextPct
                                }
                            }
                        }
                )

                // Double-tap seek glowing ripple badge
                seekOverlayText?.let { txt ->
                    Box(
                        modifier = Modifier
                            .align(if (txt.startsWith("-")) Alignment.CenterStart else Alignment.CenterEnd)
                            .padding(horizontal = 34.dp)
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(CyanNeon.copy(alpha = 0.25f))
                            .border(2.dp, CyanNeon, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                if (txt.startsWith("-")) Icons.Filled.FastRewind else Icons.Filled.FastForward,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(txt, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }

                // Brightness vertical indicator (left)
                brightnessIndicator?.let { valPct ->
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = 12.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black.copy(alpha = 0.65f))
                            .padding(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Filled.BrightnessHigh, contentDescription = null, tint = AmberNeon, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(modifier = Modifier.width(5.dp).height(64.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFF2D3A4E))) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .fillMaxHeight(valPct)
                                    .background(AmberNeon)
                            )
                        }
                    }
                }

                // Volume vertical indicator (right)
                volumeIndicator?.let { valPct ->
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 12.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black.copy(alpha = 0.65f))
                            .padding(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Filled.VolumeUp, contentDescription = null, tint = CyanNeon, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(modifier = Modifier.width(5.dp).height(64.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFF2D3A4E))) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .fillMaxHeight(valPct)
                                    .background(CyanNeon)
                            )
                        }
                    }
                }

                // Custom Dark-Neon Controls Overlay
                if (showControls) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)))
                            )
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Slider(
                            value = if (durMs > 0L) (posMs.toFloat() / durMs).coerceIn(0f, 1f) else 0f,
                            onValueChange = { frac ->
                                if (durMs > 0L) exoPlayer.seekTo((frac * durMs).toLong())
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = CyanNeon,
                                activeTrackColor = CyanNeon,
                                inactiveTrackColor = Color(0xFF394B63)
                            ),
                            modifier = Modifier.height(24.dp)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play() },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                        contentDescription = "Play/Pause",
                                        tint = Color.White
                                    )
                                }
                                Text(
                                    text = "${MediaStorageHelper.formatDuration(posMs / 1000)} / ${MediaStorageHelper.formatDuration(durMs / 1000)}",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color.White.copy(alpha = 0.14f))
                                        .clickable {
                                            speed = when (speed) {
                                                1.0f -> 1.25f
                                                1.25f -> 1.5f
                                                1.5f -> 2.0f
                                                2.0f -> 0.75f
                                                else -> 1.0f
                                            }
                                            exoPlayer.playbackParameters = PlaybackParameters(speed)
                                        }
                                        .padding(horizontal = 7.dp, vertical = 4.dp)
                                ) {
                                    Text("${speed}x", color = CyanNeon, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                IconButton(
                                    onClick = { openExternalPlayer(context, File(currentItem.path), currentItem.isAudio) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Filled.OpenInNew, contentDescription = "Open in VLC", tint = AmberNeon, modifier = Modifier.size(19.dp))
                                }
                                IconButton(
                                    onClick = { onFullscreenChange(!isFullscreen) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                                        contentDescription = "Fullscreen",
                                        tint = Color.White,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Filled.Videocam, contentDescription = null, tint = CyanNeon.copy(alpha = 0.6f), modifier = Modifier.size(40.dp))
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Abhi koi video download nahi hua", color = TextSub, fontSize = 13.sp)
                    Text("DOWNLOAD tab se URL paste karo", color = CyanNeon, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (!isFullscreen) {
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "MY DOWNLOADS",
                color = CyanNeon,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.2.sp,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))

            if (files.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                    Text("Downloaded videos aur music yahan dikhenge", color = TextSub, fontSize = 13.sp)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(files, key = { it.id }) { item ->
                        val active = currentItem?.id == item.id
                        GlassNeonCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { DownloadBus.selectedPlayItem.value = item },
                            glowColor = if (active) CyanNeon else Color.Transparent,
                            borderColors = if (active) listOf(CyanNeon, MintGlow) else listOf(Color(0xFF2B3E5A), Color(0xFF172235)),
                            cornerRadius = 16.dp
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (item.isAudio) AmberNeon.copy(alpha = 0.2f) else CyanNeon.copy(alpha = 0.18f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        if (item.isAudio) Icons.Filled.MusicNote else Icons.Filled.PlayArrow,
                                        contentDescription = null,
                                        tint = if (item.isAudio) AmberNeon else CyanNeon,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        color = TextWhite,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = buildString {
                                            append(if (item.isAudio) "Audio • " else "Video • ")
                                            append(MediaStorageHelper.formatSize(item.sizeBytes))
                                            if (active) append(" • Playing Now")
                                        },
                                        color = if (active) CyanNeon else TextSub,
                                        fontSize = 11.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                                IconButton(onClick = { shareLocalFile(context, File(item.path), item.isAudio) }) {
                                    Icon(Icons.Filled.Share, contentDescription = "Share", tint = TextSub, modifier = Modifier.size(19.dp))
                                }
                                IconButton(onClick = {
                                    File(item.path).delete()
                                    if (active) DownloadBus.selectedPlayItem.value = null
                                    MediaStorageHelper.refreshLocalFiles(context)
                                    Toast.makeText(context, "Deleted", Toast.LENGTH_SHORT).show()
                                }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = RedAlert, modifier = Modifier.size(19.dp))
                                }
                            }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(16.dp)) }
                }
            }
        }
    }
}

private fun openExternalPlayer(context: Context, file: File, isAudio: Boolean) {
    try {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val mime = when (file.extension.lowercase(Locale.US)) {
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            else -> if (isAudio) "audio/*" else "video/*"
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Open with Player (VLC / etc.)"))
    } catch (_: Throwable) {
        Toast.makeText(context, "External player open nahi ho paya", Toast.LENGTH_SHORT).show()
    }
}

private fun shareLocalFile(context: Context, file: File, isAudio: Boolean) {
    try {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = if (isAudio) "audio/*" else "video/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share media"))
    } catch (_: Throwable) {
        Toast.makeText(context, "Share failed", Toast.LENGTH_SHORT).show()
    }
}

private fun Context.findActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}
