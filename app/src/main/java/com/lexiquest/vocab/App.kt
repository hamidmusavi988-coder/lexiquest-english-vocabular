package com.lexiquest.vocab

import android.content.Context
import android.speech.tts.TextToSpeech
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/* Native text-to-speech */
class Speaker(context: Context) {
    private var ready = false
    private val tts = TextToSpeech(context.applicationContext) { status ->
        if (status == TextToSpeech.SUCCESS) ready = true
    }

    init {
        tts.language = Locale.US
    }

    fun speak(text: String, rate: Float = 1f) {
        if (!ready) {
            tts.language = Locale.US
        }
        tts.setSpeechRate(rate)
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "lexiquest")
    }

    fun shutdown() = tts.shutdown()
}

private data class NavItem(val id: String, val icon: String, val label: String)

private val NAV = listOf(
    NavItem("home", "home", "HOME"),
    NavItem("study", "layers", "STUDY"),
    NavItem("quiz", "zap", "QUIZ"),
    NavItem("bank", "book", "WORDS"),
    NavItem("dict", "dict", "DICT"),
    NavItem("stats", "chart", "STATS")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LexiQuestApp(store: Store, speaker: Speaker) {
    @Suppress("UNUSED_EXPRESSION") store.version
    val palette = palette(store.theme == "dark", store.accent)
    var view by remember { mutableStateOf("home") }
    // Study defaults to the user's level once personalization is set.
    var studyFilter by remember {
        mutableStateOf(store.userLevel.ifEmpty { "ALL" })
    }
    var sheetWord by remember { mutableStateOf<Word?>(null) }
    // Home "Quick quiz": start a Mixed Quest immediately, no mode picker.
    // Consumed by QuizScreen once it has started the quiz, so later visits
    // to the Quiz tab show the mode picker as usual.
    var quickQuizPending by remember { mutableStateOf(false) }
    var showPlacement by remember { mutableStateOf(false) }
    // Hearts gate: entering Study/Quiz needs at least 1 heart. Once inside,
    // the session can finish even if hearts hit 0; the gate applies again
    // on the next entry.
    var practiceAllowed by remember { mutableStateOf(false) }
    LaunchedEffect(view) {
        practiceAllowed = if (view == "study" || view == "quiz") store.canPractice() else false
    }
    val context = androidx.compose.ui.platform.LocalContext.current

    // Keep the daily reminder alarm in step with saved settings.
    LaunchedEffect(Unit) {
        if (store.onboarded) Reminders.rescheduleFromPrefs(context)
    }
    val speak: (String, Float) -> Unit = { text, rate -> speaker.speak(text, rate) }

    CompositionLocalProvider(LocalPalette provides palette) {
        val p = palette
        Box(Modifier.fillMaxSize().background(p.bg)) {
            GridBackground(p)
            if (!store.onboarded) {
                OnboardingScreen(store) {
                    studyFilter = store.userLevel.ifEmpty { "ALL" }
                    view = "home"
                }
                ToastOverlay(store)
                return@CompositionLocalProvider
            }
            if (showPlacement) {
                Column(
                    Modifier.fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 20.dp)
                ) {
                    PlacementTest(
                        onComplete = { level, score, total ->
                            store.userLevel = level
                            store.touch()
                            studyFilter = level
                            showPlacement = false
                            store.toast = "Level set to $level (score $score/$total)"
                        },
                        onCancel = { showPlacement = false }
                    )
                }
                ToastOverlay(store)
                return@CompositionLocalProvider
            }
            Column(Modifier.fillMaxSize()) {
                TopBar(store) {
                    store.theme = if (store.theme == "dark") "light" else "dark"
                    store.touch()
                }
                Box(Modifier.weight(1f)) {
                  if ((view == "study" || view == "quiz") && !practiceAllowed && !store.canPractice()) {
                    HeartsGate(store) { view = "home" }
                  } else {
                    when (view) {
                        "home" -> HomeScreen(
                            store,
                            goStudy = { studyFilter = it; view = "study" },
                            goQuiz = { quickQuizPending = true; view = "quiz" },
                            openWord = { sheetWord = it },
                            speak = speak
                        )
                        "study" -> StudyScreen(
                            store, studyFilter,
                            setFilter = { studyFilter = it },
                            goQuiz = { view = "quiz" },
                            speak = speak
                        )
                        "quiz" -> QuizScreen(
                            store, speak,
                            autoStart = quickQuizPending,
                            onAutoStartConsumed = { quickQuizPending = false }
                        )
                        "bank" -> BankScreen(store) { sheetWord = it }
                        "dict" -> DictionaryScreen(store, speak) { sheetWord = it }
                        else -> StatsScreen(store) { showPlacement = true }
                    }
                  }
                }
                BottomNav(store, view) { view = it }
            }

            ConfettiOverlay(store.confettiTick)
            ToastOverlay(store)

            val word = sheetWord
            if (word != null) {
                ModalBottomSheet(
                    onDismissRequest = { sheetWord = null },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    containerColor = p.card,
                    contentColor = p.text,
                    dragHandle = null
                ) {
                    androidx.compose.runtime.key(word.word) {
                        WordDetail(
                            store, word, speak,
                            studyLevel = { studyFilter = it; view = "study" },
                            close = { sheetWord = null },
                            openWord = { sheetWord = it }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TopBar(store: Store, toggleTheme: () -> Unit) {
    val p = LocalPalette.current
    Column {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LogoBars()
                Spacer(Modifier.width(11.dp))
                Text(
                    "LEXIBEACON", color = p.text, fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold, letterSpacing = 0.2.sp
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Pill("flame", p.accent, "${store.streakCount}")
                Pill("heart", Color(0xFFE0245E), "${store.currentHearts()}")
                Pill("star", Color(0xFFD9A400), "${store.xp}")
                Box(
                    Modifier.size(38.dp).clip(RoundedCornerShape(4.dp))
                        .background(p.card).border(1.dp, p.border, RoundedCornerShape(4.dp))
                        .clickable { toggleTheme() },
                    contentAlignment = Alignment.Center
                ) {
                    LqIcon(if (store.theme == "dark") "sun" else "moon", p.text, 18.dp)
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(p.border))
    }
}

@Composable
private fun Pill(icon: String, iconColor: Color, text: String) {
    val p = LocalPalette.current
    Row(
        Modifier.clip(RoundedCornerShape(4.dp)).background(p.card)
            .border(1.dp, p.border, RoundedCornerShape(4.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LqIcon(icon, iconColor, 15.dp)
        Spacer(Modifier.width(6.dp))
        Text(text, color = p.text, fontFamily = Mono, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun BottomNav(store: Store, view: String, setView: (String) -> Unit) {
    val p = LocalPalette.current
    val due = store.counts().due
    Box(
        Modifier.fillMaxWidth().navigationBarsPadding()
            .padding(horizontal = 8.dp, vertical = 10.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                .background(p.panel).padding(7.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            NAV.forEach { item ->
                val active = view == item.id
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(6.dp))
                        .background(if (active) p.panel2 else Color.Transparent)
                        .clickable { setView(item.id) }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(contentAlignment = Alignment.TopEnd) {
                        LqIcon(
                            item.icon,
                            if (active) Yellow else Color(0xFF9D9684),
                            21.dp
                        )
                        if (item.id == "study" && due > 0) {
                            Box(
                                Modifier.size(8.dp).clip(RoundedCornerShape(2.dp))
                                    .background(p.accent)
                            )
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        item.label,
                        color = if (active) Yellow else Color(0xFF9D9684),
                        fontFamily = Mono, fontSize = 9.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun ToastOverlay(store: Store) {
    val p = LocalPalette.current
    val toast = store.toast
    LaunchedEffect(toast) {
        if (toast != null) {
            delay(2600)
            if (store.toast == toast) store.toast = null
        }
    }
    Box(Modifier.fillMaxSize().padding(bottom = 104.dp), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(visible = toast != null, enter = fadeIn(), exit = fadeOut()) {
            Box(
                Modifier.clip(RoundedCornerShape(6.dp)).background(p.panel)
                    .padding(horizontal = 20.dp, vertical = 13.dp)
            ) {
                Text(
                    toast ?: "", color = p.panelText, fontFamily = Mono,
                    fontSize = 13.sp, fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

private class Particle(
    var x: Float, var y: Float, var vx: Float, var vy: Float,
    val size: Float, val color: Color, var rotation: Float, val spin: Float
)

@Composable
private fun ConfettiOverlay(tick: Int) {
    var particles by remember { mutableStateOf<List<Particle>>(emptyList()) }
    var progress by remember { mutableStateOf(1f) }

    LaunchedEffect(tick) {
        if (tick == 0) return@LaunchedEffect
        val colors = listOf(
            Color(0xFFF04E36), Yellow, BrandBlue,
            Color(0xFF16150F), Color(0xFF177A45)
        )
        val rnd = Random(tick * 7919)
        particles = List(90) {
            val angle = rnd.nextFloat() * Math.PI.toFloat() * 2
            val speed = 260f + rnd.nextFloat() * 520f
            Particle(
                x = 0.5f, y = 0.32f,
                vx = cos(angle) * speed, vy = sin(angle) * speed - 420f,
                size = 7f + rnd.nextFloat() * 8f,
                color = colors[rnd.nextInt(colors.size)],
                rotation = rnd.nextFloat() * 360f,
                spin = (rnd.nextFloat() - 0.5f) * 720f
            )
        }
        progress = 0f
        var last = withFrameNanos { it }
        while (progress < 1f) {
            val now = withFrameNanos { it }
            val dt = ((now - last) / 1_000_000_000f).coerceAtMost(0.05f)
            last = now
            progress += dt / 1.6f
            for (pt in particles) {
                pt.vy += 980f * dt
                pt.vx *= (1f - 0.9f * dt)
                pt.x += pt.vx * dt / 1080f
                pt.y += pt.vy * dt / 1920f
                pt.rotation += pt.spin * dt
            }
        }
        particles = emptyList()
    }

    if (particles.isNotEmpty()) {
        Canvas(Modifier.fillMaxSize()) {
            val alpha = (1f - progress).coerceIn(0f, 1f)
            for (pt in particles) {
                drawRect(
                    color = pt.color.copy(alpha = alpha),
                    topLeft = Offset(pt.x * size.width, pt.y * size.height),
                    size = Size(pt.size, pt.size * 0.62f)
                )
            }
        }
    }
}

/**
 * Shown when hearts are 0 and the user tries to practice (Duolingo-style):
 * watch a rewarded ad to refill all hearts, or wait for the timed refill.
 * Browsing Words/Dictionary/Stats stays free — only practice is gated.
 */
@Composable
private fun HeartsGate(store: Store, goHome: () -> Unit) {
    val p = LocalPalette.current
    @Suppress("UNUSED_EXPRESSION") store.version
    val context = androidx.compose.ui.platform.LocalContext.current
    val activity = context as? android.app.Activity
    val left = store.rewardedLeft()
    val ready = AdsManager.rewardedReady
    val waitMs = store.millisToNextHeart()
    val waitText = run {
        val mins = (waitMs / 60_000L).toInt()
        if (mins >= 60) "${mins / 60}h ${mins % 60}m" else "${maxOf(mins, 1)}m"
    }
    LaunchedEffect(Unit) { AdsManager.ensureRewardedLoaded(context) }
    Column(
        Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(Store.MAX_HEARTS) {
                LqIcon("heart", p.muted, 30.dp)
            }
        }
        Spacer(Modifier.height(18.dp))
        Text(
            "Out of hearts",
            color = p.text, fontFamily = Serif, fontSize = 30.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "Practice needs hearts. A wrong answer or \u201CAgain\u201D costs one. " +
                "Watch a short ad to refill all ${Store.MAX_HEARTS} hearts and earn " +
                "+${Store.REWARDED_XP} XP, or wait $waitText for the next free heart.",
            color = p.muted, fontSize = 15.sp, lineHeight = 22.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        Spacer(Modifier.height(22.dp))
        LqButton(
            when {
                left <= 0 -> "Ad limit reached today"
                ready -> "Watch ad · refill hearts"
                else -> "Ad loading\u2026"
            },
            if (left > 0 && ready) BtnKind.Primary else BtnKind.Ghost,
            icon = "play",
            modifier = Modifier.fillMaxWidth()
        ) {
            if (left <= 0 || activity == null) return@LqButton
            if (!ready) {
                AdsManager.ensureRewardedLoaded(context)
                store.toast = "Ad is still loading — try again in a moment"
                return@LqButton
            }
            AdsManager.showRewarded(
                activity,
                onReward = {
                    if (store.grantRewardedRefill()) {
                        store.confettiTick++
                        store.toast = "Hearts refilled · +${Store.REWARDED_XP} XP"
                    }
                },
                onUnavailable = {
                    store.toast = "Ad not ready yet — try again in a moment"
                }
            )
        }
        Spacer(Modifier.height(10.dp))
        LqButton("Back to Home", BtnKind.Ghost, modifier = Modifier.fillMaxWidth()) { goHome() }
        Spacer(Modifier.height(12.dp))
        Text(
            "Words and Dictionary stay free to browse.",
            color = p.muted, fontFamily = Mono, fontSize = 11.sp
        )
    }
}
