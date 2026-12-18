package com.kryptx.media

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIncomingIntent(intent)
        setContent {
            KryptxMediaRoot()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        intent ?: return
        if (intent.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val shared = intent.getStringExtra(Intent.EXTRA_TEXT)
            val foundUrl = shared?.let { Regex("""https?://\S+""").find(it)?.value }
            if (!foundUrl.isNullOrBlank()) {
                DownloadBus.pendingUrl.value = foundUrl
                DownloadBus.requestedTab.value = 0
            }
        }
        if (intent.hasExtra("open_tab")) {
            DownloadBus.requestedTab.value = intent.getIntExtra("open_tab", 0)
        }
        if (intent.getBooleanExtra("auto_paste", false)) {
            DownloadBus.pendingAutoPaste.value = true
            DownloadBus.requestedTab.value = 0
        }
    }
}

@Composable
fun KryptxMediaRoot() {
    var showSplash by remember { mutableStateOf(true) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var isPlayerFullscreen by remember { mutableStateOf(false) }

    val requestedTab by DownloadBus.requestedTab.collectAsState()
    LaunchedEffect(requestedTab) {
        requestedTab?.let {
            selectedTab = it
            DownloadBus.requestedTab.value = null
        }
    }

    if (showSplash) {
        SplashCounterScreen(onFinished = { showSplash = false })
    } else {
        Scaffold(
            containerColor = BgDark,
            bottomBar = {
                if (!isPlayerFullscreen) {
                    NavigationBar(containerColor = Color(0xFF0A111C), tonalElevation = 0.dp) {
                        val tabs = listOf(
                            Triple("DOWNLOAD", Icons.Filled.Download, 0),
                            Triple("PLAYER", Icons.Filled.PlayArrow, 1),
                            Triple("HISTORY", Icons.Filled.History, 2),
                            Triple("SETTINGS", Icons.Filled.Settings, 3)
                        )
                        tabs.forEach { (label, icon, idx) ->
                            NavigationBarItem(
                                selected = selectedTab == idx,
                                onClick = { selectedTab = idx },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = CyanNeon,
                                    selectedTextColor = CyanNeon,
                                    unselectedIconColor = TextSub,
                                    unselectedTextColor = TextSub,
                                    indicatorColor = Color(0xFF15273D)
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(BgDark)
                    .padding(innerPadding)
            ) {
                when (selectedTab) {
                    0 -> DownloadHomeTab(onOpenSettings = { selectedTab = 3 }, onOpenPlayer = { selectedTab = 1 })
                    1 -> PlayerTabScreen(
                        isFullscreen = isPlayerFullscreen,
                        onFullscreenChange = { isPlayerFullscreen = it }
                    )
                    2 -> HistoryTabScreen(onPlayItem = { path ->
                        val match = DownloadBus.localFiles.value.firstOrNull { it.path == path }
                        if (match != null) {
                            DownloadBus.selectedPlayItem.value = match
                            selectedTab = 1
                        }
                    }, onRetryUrl = { url ->
                        DownloadBus.pendingUrl.value = url
                        selectedTab = 0
                    })
                    3 -> SettingsTabScreen()
                }
            }
        }
    }
}

@Composable
fun SplashCounterScreen(onFinished: () -> Unit) {
    var count by remember { mutableIntStateOf(1) }
    val engineStatus by DownloadBus.engineStatus.collectAsState()

    val infinite = rememberInfiniteTransition(label = "ring")
    val spin by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
        label = "spin"
    )

    LaunchedEffect(Unit) {
        for (i in 1..100) {
            count = i
            delay(18L)
        }
        delay(220L)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDeep)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(CyanNeon.copy(alpha = 0.22f), Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 0.4f),
                        radius = size.width * 0.72f
                    )
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            KryptxLogoBox(size = 112.dp)
            Spacer(modifier = Modifier.height(18.dp))
            Text("KRYPTX", color = TextWhite, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 5.sp)
            Text("VIDEO DOWNLOADER & MEDIA PLAYER", color = TextSub, fontSize = 11.sp, letterSpacing = 1.4.sp)

            Spacer(modifier = Modifier.height(42.dp))

            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(106.dp)) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(color = Color(0xFF1A283D), style = Stroke(width = 7.dp.toPx()))
                    drawArc(
                        brush = Brush.linearGradient(listOf(MintGlow, CyanNeon, BlueGlow)),
                        startAngle = spin - 90f,
                        sweepAngle = (count * 3.6f).coerceIn(10f, 360f),
                        useCenter = false,
                        style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
                Text("$count%", color = CyanNeon, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
            }

            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = if (count >= 100) "100% • READY" else "LOADING ENGINE...",
                color = if (count >= 100) MintGlow else TextWhite,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.5.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(engineStatus, color = TextSub, fontSize = 11.sp)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadHomeTab(
    onOpenSettings: () -> Unit,
    onOpenPlayer: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val engineReady by DownloadBus.engineReady.collectAsState()
    val engineStatus by DownloadBus.engineStatus.collectAsState()
    val activeDownload by DownloadBus.activeDownload.collectAsState()
    val fastMode by DownloadBus.fastMode.collectAsState()
    val pendingUrl by DownloadBus.pendingUrl.collectAsState()
    val pendingAutoPaste by DownloadBus.pendingAutoPaste.collectAsState()

    var urlInput by remember { mutableStateOf("") }
    var isFetching by remember { mutableStateOf(false) }
    var fetchError by remember { mutableStateOf<String?>(null) }
    var fetchedInfo by remember { mutableStateOf<FetchedVideoInfo?>(null) }
    var sheetIsAudioTab by remember { mutableStateOf(false) }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {}

    fun pasteFromClipboard(autoFetch: Boolean = false) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val text = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
        if (text.isBlank()) {
            Toast.makeText(context, "Clipboard khaali hai", Toast.LENGTH_SHORT).show()
            return
        }
        val clean = Regex("""https?://\S+""").find(text)?.value ?: text
        urlInput = clean
        fetchError = null
        if (autoFetch && clean.startsWith("http")) {
            isFetching = true
            scope.launch {
                try {
                    val info = withContext(Dispatchers.IO) { DownloadEngineService.fetchFormats(context, clean) }
                    fetchedInfo = info
                } catch (e: Throwable) {
                    fetchError = e.message?.take(160) ?: "Link fetch failed"
                } finally {
                    isFetching = false
                }
            }
        }
    }

    fun startFetch() {
        val clean = urlInput.trim()
        if (!clean.startsWith("http")) {
            fetchError = "Sahi video URL paste karo (http/https)"
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        fetchError = null
        isFetching = true
        scope.launch {
            try {
                val info = withContext(Dispatchers.IO) { DownloadEngineService.fetchFormats(context, clean) }
                fetchedInfo = info
            } catch (e: Throwable) {
                fetchError = e.message?.take(160) ?: "Formats fetch nahi ho paaye"
            } finally {
                isFetching = false
            }
        }
    }

    LaunchedEffect(pendingUrl) {
        val u = pendingUrl ?: return@LaunchedEffect
        urlInput = u
        DownloadBus.pendingUrl.value = null
        startFetch()
    }

    LaunchedEffect(pendingAutoPaste) {
        if (pendingAutoPaste) {
            DownloadBus.pendingAutoPaste.value = false
            pasteFromClipboard(autoFetch = true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                KryptxLogoBox(size = 44.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text("KRYPTX", color = TextWhite, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp)
                    Text("4K DOWNLOADER & PLAYER", color = CyanNeon, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                }
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF152236))
                    .border(1.dp, CardBorder, CircleShape)
                    .clickable { onOpenSettings() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = CyanNeon, modifier = Modifier.size(21.dp))
            }
        }

        GlassNeonCard(
            modifier = Modifier.fillMaxWidth(),
            glowColor = CyanNeon,
            borderColors = listOf(CyanNeon.copy(alpha = 0.7f), BlueGlow.copy(alpha = 0.5f))
        ) {
            Text(
                text = "DOWNLOAD",
                color = TextWhite,
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.5.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
            Text(
                text = "YouTube • Instagram • Facebook • up to 4K",
                color = TextSub,
                fontSize = 11.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = urlInput,
                onValueChange = { urlInput = it; fetchError = null },
                placeholder = { Text("Paste video URL here...", color = TextSub, fontSize = 13.sp) },
                singleLine = true,
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 6.dp)) {
                        if (urlInput.isNotEmpty()) {
                            IconButton(onClick = { urlInput = "" }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear", tint = TextSub, modifier = Modifier.size(18.dp))
                            }
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(CyanNeon.copy(alpha = 0.16f))
                                .border(1.dp, CyanNeon.copy(alpha = 0.8f), RoundedCornerShape(14.dp))
                                .clickable { pasteFromClipboard(autoFetch = false) }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text("PASTE", color = CyanNeon, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CyanNeon,
                    unfocusedBorderColor = CardBorder,
                    focusedTextColor = TextWhite,
                    unfocusedTextColor = TextWhite,
                    focusedContainerColor = BgDeep,
                    unfocusedContainerColor = BgDeep,
                    cursorColor = CyanNeon
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            fetchError?.let { err ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(err, color = RedAlert, fontSize = 11.sp)
            }

            Spacer(modifier = Modifier.height(14.dp))

            NeonGradientButton(
                text = if (isFetching) "FETCHING QUALITIES..." else "FETCH & DOWNLOAD",
                enabled = !isFetching,
                onClick = { startFetch() }
            )

            if (isFetching) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = CyanNeon)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Live formats check ho rahe hain (4K / Audio)...", color = CyanNeon, fontSize = 11.sp)
                }
            }
        }

        val platforms = listOf(
            Triple("YouTube", Color(0xFFFF2D2D), "https://youtube.com"),
            Triple("Instagram", Color(0xFFE1306C), "https://instagram.com"),
            Triple("Facebook", Color(0xFF1877F2), "https://facebook.com"),
            Triple("Shorts", Color(0xFFFF4B2B), "https://youtube.com/shorts"),
            Triple("X / Web", Color(0xFF38BDF8), "https://x.com")
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(platforms) { (name, col, _) ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable {
                        Toast.makeText(context, "$name ka public link Share ya Paste karo!", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(Brush.radialGradient(listOf(col, col.copy(alpha = 0.55f))))
                            .border(1.4.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = name.take(2).uppercase(Locale.US),
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Spacer(modifier = Modifier.height(5.dp))
                    Text(name, color = TextSub, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        activeDownload?.let { dl ->
            GlassNeonCard(
                modifier = Modifier.fillMaxWidth(),
                glowColor = if (dl.state == DownloadStatus.COMPLETED) MintGlow else BlueGlow,
                borderColors = when (dl.state) {
                    DownloadStatus.COMPLETED -> listOf(MintGlow, CyanNeon)
                    DownloadStatus.FAILED -> listOf(RedAlert, AmberNeon)
                    else -> listOf(CyanNeon, BlueGlow)
                }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!dl.thumbnail.isNullOrBlank()) {
                        AsyncImage(
                            model = dl.thumbnail,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(64.dp).clip(RoundedCornerShape(12.dp))
                        )
                    } else {
                        Box(
                            modifier = Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)).background(BgDeep),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                if (dl.isAudio) Icons.Filled.MusicNote else Icons.Filled.Videocam,
                                contentDescription = null,
                                tint = CyanNeon
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            dl.title,
                            color = TextWhite,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            QualityBadge(dl.qualityLabel, if (dl.qualityLabel.contains("4K")) AmberNeon else CyanNeon)
                            if (fastMode) QualityBadge("FAST", MintGlow)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(9.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(BgDeep)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(dl.progress.coerceIn(0.03f, 1f))
                            .height(9.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(Brush.horizontalGradient(listOf(MintGlow, CyanNeon, BlueGlow)))
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        "${dl.speedText} • ${dl.sizeText} • ${dl.etaText}",
                        color = TextSub,
                        fontSize = 11.sp
                    )
                    Text(
                        "${(dl.progress * 100).toInt()}%",
                        color = CyanNeon,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    when (dl.state) {
                        DownloadStatus.COMPLETED -> {
                            NeonGradientButton(
                                text = "PLAY NOW",
                                onClick = {
                                    dl.outputPath?.let { p ->
                                        DownloadBus.selectedPlayItem.value =
                                            DownloadBus.localFiles.value.firstOrNull { it.path == p }
                                    }
                                    onOpenPlayer()
                                }
                            )
                        }
                        DownloadStatus.FAILED -> {
                            SmallActionBtn("RETRY", CyanNeon, Modifier.weight(1f)) {
                                sendServiceAction(context, DownloadEngineService.ACTION_RESUME)
                            }
                            SmallActionBtn("CLOSE", RedAlert, Modifier.weight(1f)) {
                                sendServiceAction(context, DownloadEngineService.ACTION_CANCEL)
                            }
                        }
                        else -> {
                            val isPaused = dl.state == DownloadStatus.PAUSED
                            SmallActionBtn(
                                text = if (isPaused) "RESUME" else "PAUSE",
                                color = CyanNeon,
                                modifier = Modifier.weight(1f)
                            ) {
                                sendServiceAction(
                                    context,
                                    if (isPaused) DownloadEngineService.ACTION_RESUME else DownloadEngineService.ACTION_PAUSE
                                )
                            }
                            SmallActionBtn("CANCEL", RedAlert, Modifier.weight(1f)) {
                                sendServiceAction(context, DownloadEngineService.ACTION_CANCEL)
                            }
                        }
                    }
                }
            }
        }

        GlassNeonCard(
            modifier = Modifier.fillMaxWidth(),
            borderColors = listOf(if (engineReady) MintGlow.copy(alpha = 0.6f) else AmberNeon, CardBorder),
            cornerRadius = 14.dp
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (engineReady) Icons.Filled.CheckCircle else Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = if (engineReady) MintGlow else AmberNeon,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(engineStatus, color = TextWhite, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Icon(Icons.Filled.Bolt, contentDescription = null, tint = if (fastMode) AmberNeon else TextSub, modifier = Modifier.size(18.dp))
            }
        }
    }

    fetchedInfo?.let { info ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { fetchedInfo = null },
            sheetState = sheetState,
            containerColor = BgDark
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!info.thumbnail.isNullOrBlank()) {
                        AsyncImage(
                            model = info.thumbnail,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(68.dp).clip(RoundedCornerShape(12.dp))
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(info.title, color = TextWhite, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            "${info.uploader} • ${MediaStorageHelper.formatDuration(info.durationSec)}",
                            color = TextSub,
                            fontSize = 11.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(BgDeep)
                        .padding(4.dp)
                ) {
                    listOf(false to "VIDEO (UP TO 4K)", true to "MUSIC / AUDIO").forEach { (isAudio, label) ->
                        val active = sheetIsAudioTab == isAudio
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) (if (isAudio) AmberNeon.copy(alpha = 0.22f) else CyanNeon.copy(alpha = 0.22f)) else Color.Transparent)
                                .border(
                                    if (active) 1.3.dp else 0.dp,
                                    if (active) (if (isAudio) AmberNeon else CyanNeon) else Color.Transparent,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { sheetIsAudioTab = isAudio }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                label,
                                color = if (active) TextWhite else TextSub,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                val options = if (sheetIsAudioTab) info.audioFormats else info.videoFormats
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().height(270.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(options, key = { it.id }) { opt ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(CardTop)
                                .border(
                                    1.dp,
                                    if (opt.badge == "4K") AmberNeon.copy(alpha = 0.8f) else CardBorder,
                                    RoundedCornerShape(14.dp)
                                )
                                .clickable {
                                    fetchedInfo = null
                                    val startIntent = Intent(context, DownloadEngineService::class.java).apply {
                                        action = DownloadEngineService.ACTION_START
                                        putExtra(DownloadEngineService.EXTRA_URL, info.url)
                                        putExtra(DownloadEngineService.EXTRA_TITLE, info.title)
                                        putExtra(DownloadEngineService.EXTRA_THUMB, info.thumbnail)
                                        putExtra(DownloadEngineService.EXTRA_QUALITY, opt.label)
                                        putExtra(DownloadEngineService.EXTRA_FORMAT_ARG, opt.formatArg)
                                        putExtra(DownloadEngineService.EXTRA_MERGE_EXT, opt.ext)
                                        putExtra(DownloadEngineService.EXTRA_IS_AUDIO, opt.isAudio)
                                        putExtra(DownloadEngineService.EXTRA_CLIENT_ARG, info.clientArg)
                                    }
                                    ContextCompat.startForegroundService(context, startIntent)
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(opt.label, color = TextWhite, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    QualityBadge(opt.badge, if (opt.badge == "4K") AmberNeon else if (opt.isAudio) MintGlow else CyanNeon)
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(opt.subLabel, color = TextSub, fontSize = 11.sp)
                            }
                            Icon(Icons.Filled.Download, contentDescription = "Download", tint = CyanNeon)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SmallActionBtn(text: String, color: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(color.copy(alpha = 0.14f))
            .border(1.3.dp, color, RoundedCornerShape(12.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = color, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp)
    }
}

@Composable
fun HistoryTabScreen(onPlayItem: (String) -> Unit, onRetryUrl: (String) -> Unit) {
    val context = LocalContext.current
    val history by DownloadBus.historyList.collectAsState()
    val df = remember { SimpleDateFormat("dd MMM • hh:mm a", Locale.getDefault()) }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                KryptxLogoBox(size = 38.dp)
                Spacer(modifier = Modifier.width(10.dp))
                Text("HISTORY", color = TextWhite, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.5.sp)
            }
            if (history.isNotEmpty()) {
                Text(
                    "CLEAR ALL",
                    color = RedAlert,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.clickable { PrefsRepo.clearHistory(context) }
                )
            }
        }
        Spacer(modifier = Modifier.height(14.dp))

        if (history.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Abhi download history khaali hai", color = TextSub, fontSize = 13.sp)
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(history, key = { it.id }) { item ->
                    val ok = item.status == "Completed"
                    val fileExists = item.filePath?.let { File(it).exists() } == true
                    GlassNeonCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 16.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (ok) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
                                contentDescription = null,
                                tint = if (ok) MintGlow else RedAlert,
                                modifier = Modifier.size(26.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, color = TextWhite, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${item.qualityLabel} • ${item.status} • ${df.format(Date(item.timestampMs))}",
                                    color = if (ok) CyanNeon else AmberNeon,
                                    fontSize = 10.sp
                                )
                            }
                            if (ok && fileExists && item.filePath != null) {
                                IconButton(onClick = { onPlayItem(item.filePath) }) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = "Play", tint = CyanNeon)
                                }
                            } else {
                                IconButton(onClick = { onRetryUrl(item.url) }) {
                                    Icon(Icons.Filled.Refresh, contentDescription = "Retry", tint = AmberNeon)
                                }
                            }
                            IconButton(onClick = { PrefsRepo.deleteHistoryItem(context, item.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Remove", tint = TextSub, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsTabScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val fastMode by DownloadBus.fastMode.collectAsState()
    val useAria2c by DownloadBus.useAria2c.collectAsState()
    val engineStatus by DownloadBus.engineStatus.collectAsState()
    val aria2cReady by DownloadBus.aria2cReady.collectAsState()
    var updating by remember { mutableStateOf(false) }
    var showSignInDialog by remember { mutableStateOf(false) }
    var cookiesSaved by remember { mutableStateOf(YoutubeCookieHelper.hasCookies(context)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            KryptxLogoBox(size = 40.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Text("SETTINGS", color = TextWhite, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.8.sp)
        }

        Text("YOUTUBE SIGN-IN (FIX BOT ERROR)", color = CyanNeon, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp)
        GlassNeonCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = if (cookiesSaved) "Status: Connected (Cookies Active)" else "Status: Not Signed In",
                color = if (cookiesSaved) MintGlow else AmberNeon,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Agar YouTube 'Please sign in' bole toh yahan login karke SAVE daba do.",
                color = TextSub,
                fontSize = 11.sp
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                SmallActionBtn("YOUTUBE SIGN-IN", CyanNeon, Modifier.weight(1f)) {
                    showSignInDialog = true
                }
                if (cookiesSaved) {
                    SmallActionBtn("CLEAR", RedAlert, Modifier.width(86.dp)) {
                        YoutubeCookieHelper.clearCookies(context)
                        cookiesSaved = false
                        Toast.makeText(context, "Cookies cleared", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }

        Text("YT-DLP UPDATES", color = CyanNeon, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp)
        GlassNeonCard(modifier = Modifier.fillMaxWidth()) {
            Text(engineStatus, color = MintGlow, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(12.dp))
            NeonGradientButton(
                text = if (updating) "UPDATING NIGHTLY..." else "UPDATE YT-DLP (NIGHTLY)",
                enabled = !updating,
                onClick = {
                    updating = true
                    scope.launch {
                        val msg = withContext(Dispatchers.IO) {
                            try {
                                val status = YoutubeDL.getInstance().updateYoutubeDL(context, YoutubeDL.UpdateChannel.NIGHTLY)
                                val ver = YoutubeDL.getInstance().version(context) ?: "Latest"
                                DownloadBus.engineStatus.value = "yt-dlp $ver • Nightly"
                                "Updated: $status ($ver)"
                            } catch (e: Throwable) {
                                "Update failed: ${e.message ?: "Error"}"
                            }
                        }
                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        updating = false
                    }
                }
            )
        }

        Text("SPEED & ENGINE", color = CyanNeon, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp)
        GlassNeonCard(modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("FAST MODE (-N 8)", color = TextWhite, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text("Parallel fragment high-speed download", color = TextSub, fontSize = 11.sp)
                }
                Switch(
                    checked = fastMode,
                    onCheckedChange = { PrefsRepo.setFastMode(context, it) },
                    colors = SwitchDefaults.colors(checkedThumbColor = BgDeep, checkedTrackColor = CyanNeon)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = CardBorder)
            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("ARIA2C MULTI-CONNECTION", color = TextWhite, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text(
                        if (aria2cReady) "Experimental 8-connection boost" else "Unavailable on this build",
                        color = TextSub,
                        fontSize = 11.sp
                    )
                }
                Switch(
                    checked = useAria2c,
                    enabled = aria2cReady,
                    onCheckedChange = { PrefsRepo.setUseAria2c(context, it) },
                    colors = SwitchDefaults.colors(checkedThumbColor = BgDeep, checkedTrackColor = AmberNeon)
                )
            }
        }

        GlassNeonCard(modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("CLEAN TEMP FILES", color = TextWhite, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text("Remove leftover .part / .ytdl files", color = TextSub, fontSize = 11.sp)
                }
                SmallActionBtn("CLEAN", AmberNeon, Modifier.width(86.dp)) {
                    val count = MediaStorageHelper.cleanupTempFiles(context)
                    Toast.makeText(context, "Removed $count temp files", Toast.LENGTH_SHORT).show()
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = CardBorder)
            Spacer(modifier = Modifier.height(10.dp))
            Text("Saved Folder: Downloads/KRYPTX (plus in-app Player library)", color = TextSub, fontSize = 11.sp)
        }
    }

    if (showSignInDialog) {
        YoutubeSignInDialog(
            onSaved = { count ->
                showSignInDialog = false
                cookiesSaved = YoutubeCookieHelper.hasCookies(context)
                Toast.makeText(
                    context,
                    if (count > 0) "Saved $count YouTube cookies!" else "No cookies found, pehle login karo",
                    Toast.LENGTH_LONG
                ).show()
            },
            onDismiss = { showSignInDialog = false }
        )
    }
}

private fun sendServiceAction(context: Context, action: String) {
    val intent = Intent(context, DownloadEngineService::class.java).apply { this.action = action }
    context.startService(intent)
}
