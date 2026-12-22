package com.lexiquest.vocab

import android.annotation.SuppressLint
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.concurrent.thread

/**
 * LexiBeacon — fully native Kotlin / Jetpack Compose.
 *
 * One-time progress migration: the previous version stored progress in a
 * WebView's localStorage. On the first native launch (only if no native
 * state exists yet) a temporary invisible WebView reads that saved JSON so
 * XP, streak and word progress carry over. It is never used again — the
 * entire UI and logic are native.
 */
class MainActivity : ComponentActivity() {

    private lateinit var store: Store
    private lateinit var speaker: Speaker
    private var ready by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Splash first frame immediately; the 18,000-word course file is
        // parsed on a background thread. Parsing it on the main thread
        // used to freeze the system splash for ~5 seconds.
        setContent {
            MaterialTheme(colorScheme = lightColorScheme()) {
                if (ready) {
                    LexiQuestApp(store, speaker)
                } else {
                    Splash()
                }
            }
        }

        thread(name = "lexibeacon-load") {
            Words.load(this)
            store = Store(this)
            speaker = Speaker(this)
            runOnUiThread {
                if (store.isFresh && !store.migrated) {
                    migrateFromWebView()
                } else {
                    showApp()
                }
            }
        }
    }

    private fun showApp() {
        ready = true
        // UMP consent first; MobileAds initializes inside once consent
        // allows. Deferred until after launch so it never blocks startup.
        Handler(Looper.getMainLooper()).postDelayed({
            if (!isFinishing && !isDestroyed) AdsManager.initialize(this)
        }, 800)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun migrateFromWebView() {
        val handler = Handler(Looper.getMainLooper())
        var finished = false
        fun finish() {
            if (finished) return
            finished = true
            store.migrated = true
            store.save()
            showApp()
        }
        try {
            val webView = WebView(this)
            webView.settings.javaScriptEnabled = true
            webView.settings.domStorageEnabled = true
            webView.addJavascriptInterface(object {
                @JavascriptInterface
                fun onData(json: String?) {
                    runOnUiThread {
                        if (!json.isNullOrBlank() && json != "null") {
                            runCatching { store.loadFromJson(json) }
                        }
                        finish()
                    }
                }
            }, "AndroidBridge")
            val html = """
                <script>
                try {
                  var v = localStorage.getItem('lexiquest-v1');
                  AndroidBridge.onData(v);
                } catch (e) {
                  AndroidBridge.onData(null);
                }
                </script>
            """.trimIndent()
            webView.loadDataWithBaseURL(
                "file:///android_asset/www/", html, "text/html", "utf-8", null
            )
            handler.postDelayed({ finish() }, 3000)
        } catch (e: Exception) {
            finish()
        }
    }

    override fun onDestroy() {
        if (::speaker.isInitialized) speaker.shutdown()
        super.onDestroy()
    }
}

/** Designed launch screen, matching the app's editorial cream style. */
@Composable
private fun Splash() {
    val cream = Color(0xFFF6F3EA)
    val ink = Color(0xFF16150F)
    val coral = Color(0xFFF04E36)
    val muted = Color(0xFF6F6A5A)
    Box(
        Modifier.fillMaxSize().background(cream),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(width = 34.dp, height = 8.dp)
                    .clip(RoundedCornerShape(4.dp)).background(coral))
                Box(Modifier.size(width = 34.dp, height = 8.dp)
                    .clip(RoundedCornerShape(4.dp)).background(ink))
                Box(Modifier.size(width = 34.dp, height = 8.dp)
                    .clip(RoundedCornerShape(4.dp)).background(Yellow))
            }
            Spacer(Modifier.height(26.dp))
            Text(
                "LEXIBEACON", color = ink, fontSize = 40.sp,
                fontWeight = FontWeight.Black, letterSpacing = 1.sp
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "ENGLISH WORDS  A1–C2", color = muted, fontSize = 13.sp,
                fontFamily = FontFamily.Monospace, letterSpacing = 3.sp
            )
            Spacer(Modifier.height(14.dp))
            Text(
                "Words in. Fluency out.", color = coral, fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(44.dp))
            CircularProgressIndicator(
                modifier = Modifier.size(30.dp), color = coral, strokeWidth = 3.dp
            )
            Spacer(Modifier.height(16.dp))
            Text(
                "Loading 18,000 words…", color = muted, fontSize = 13.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(horizontal = 24.dp)
            )
        }
    }
}
