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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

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
        Words.load(this)
        store = Store(this)
        speaker = Speaker(this)
        // UMP consent first; MobileAds initializes inside once consent allows.
        AdsManager.initialize(this)

        setContent {
            MaterialTheme(colorScheme = lightColorScheme()) {
                if (ready) {
                    LexiQuestApp(store, speaker)
                } else {
                    Splash()
                }
            }
        }

        if (store.isFresh && !store.migrated) {
            migrateFromWebView()
        } else {
            ready = true
        }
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
            ready = true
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

@Composable
private fun Splash() {
    Box(Modifier.fillMaxSize().background(Color(0xFFF6F3EA)))
}
