package com.kryptx.media

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.io.File

object YoutubeCookieHelper {
    fun cookiesFile(context: Context): File = File(context.filesDir, "yt_cookies.txt")

    fun hasCookies(context: Context): Boolean {
        val f = cookiesFile(context)
        return f.exists() && f.length() > 40
    }

    fun clearCookies(context: Context) {
        cookiesFile(context).delete()
        try {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
        } catch (_: Throwable) {}
    }

    fun saveFromWebView(context: Context): Int {
        val cm = CookieManager.getInstance()
        cm.flush()
        val sources = listOf(
            "https://www.youtube.com" to ".youtube.com",
            "https://m.youtube.com" to ".youtube.com",
            "https://accounts.google.com" to ".google.com"
        )
        val collected = linkedMapOf<Pair<String, String>, String>()
        for ((url, domain) in sources) {
            val raw = cm.getCookie(url).orEmpty()
            raw.split(";").forEach { part ->
                val idx = part.indexOf('=')
                if (idx > 0) {
                    val name = part.substring(0, idx).trim()
                    val value = part.substring(idx + 1).trim()
                    if (name.isNotEmpty()) {
                        collected[domain to name] = value
                    }
                }
            }
        }
        if (collected.isEmpty()) return 0
        val sb = StringBuilder("# Netscape HTTP Cookie File\n")
        for ((key, value) in collected) {
            val (domain, name) = key
            sb.append("$domain\tTRUE\t/\tTRUE\t2147483647\t$name\t$value\n")
        }
        cookiesFile(context).writeText(sb.toString())
        return collected.size
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YoutubeSignInDialog(
    onSaved: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(BgDeep)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(BgDark)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("YOUTUBE SIGN-IN", color = CyanNeon, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Login karke SAVE daba do", color = TextSub, fontSize = 11.sp)
                }
                Row {
                    SmallActionBtn("CLOSE", RedAlert, Modifier.width(72.dp)) { onDismiss() }
                    Spacer(modifier = Modifier.width(8.dp))
                    SmallActionBtn("SAVE", MintGlow, Modifier.width(72.dp)) {
                        val count = YoutubeCookieHelper.saveFromWebView(context)
                        onSaved(count)
                    }
                }
            }
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.userAgentString = settings.userAgentString.replace("; wv", "")
                        webViewClient = WebViewClient()
                        loadUrl("https://m.youtube.com")
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
