package com.lexiquest.vocab

import android.app.Activity

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class StudySession {
    val queue = mutableStateListOf<Word>()
    var idx by mutableIntStateOf(0)
    var done by mutableIntStateOf(0)
    var xp by mutableIntStateOf(0)
    var flipped by mutableStateOf(false)
    var started by mutableStateOf(false)
    val current: Word? get() = queue.getOrNull(idx)
    val finished: Boolean get() = started && idx >= queue.size
}

fun buildQueue(store: Store, filter: String): List<Word> {
    // Dictionary-only words the user added live in store.customWords (level
    // "DICT"); they join All/Due/Favorites and their own DICT filter.
    val custom = store.customWords.values.toList()
    val pool = when (filter) {
        "ALL" -> Words.all + custom
        "DUE" -> (Words.all + custom).filter { store.isDue(it) }
        "FAV" -> (Words.all + custom).filter { store.prog(it)?.fav == true }
        "DICT" -> custom
        else -> Words.ofLevel(filter)
    }
    val due = pool.filter { store.isDue(it) }.shuffled()
    val fresh = pool.filter { store.prog(it) == null }.shuffled()
    val learning = pool.filter {
        val p = store.prog(it)
        p != null && p.status != "mastered" && !store.isDue(it)
    }.shuffled()
    val mastered = pool.filter { store.prog(it)?.status == "mastered" && !store.isDue(it) }.shuffled()
    return (due + fresh + learning + mastered).take(20)
}

@Composable
fun StudyScreen(
    store: Store,
    filter: String,
    setFilter: (String) -> Unit,
    goQuiz: () -> Unit,
    speak: (String, Float) -> Unit
) {
    val p = LocalPalette.current
    @Suppress("UNUSED_EXPRESSION") store.version
    val session = remember { StudySession() }
    var sessionKey by remember { mutableIntStateOf(0) }
    var adShownForSession by remember { mutableIntStateOf(-1) }
    val activity = LocalContext.current as? Activity
    val haptics = LocalHapticFeedback.current

    LaunchedEffect(filter, sessionKey) {
        session.queue.clear()
        session.queue.addAll(buildQueue(store, filter))
        session.idx = 0
        session.done = 0
        session.xp = 0
        session.flipped = false
        session.started = true
    }

    val counts = store.counts()
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 24.dp)
    ) {
        Eyebrow("layers", "FLASHCARDS · SPACED REPETITION")
        Spacer(Modifier.height(16.dp))
        DisplayTitle("Review. Recall.", "Remember.", small = true)
        Spacer(Modifier.height(22.dp))

        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LqChip("All levels", filter == "ALL") { setFilter("ALL") }
            LqChip("Due (${counts.due})", filter == "DUE") { setFilter("DUE") }
            LqChip("Favorites", filter == "FAV") { setFilter("FAV") }
            Words.levels.forEach { lv ->
                LqChip(lv, filter == lv) { setFilter(lv) }
            }
            if (store.customWords.isNotEmpty()) {
                LqChip("DICT", filter == "DICT") { setFilter("DICT") }
            }
        }
        Spacer(Modifier.height(16.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                LqProgress(
                    if (session.queue.isEmpty()) 0f
                    else session.done.toFloat() / session.queue.size,
                    p.accent, p.border
                )
            }
            Spacer(Modifier.width(13.dp))
            Text(
                "${session.done} / ${session.queue.size}",
                color = p.muted, fontFamily = Mono, fontSize = 12.5.sp, fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(16.dp))

        when {
            session.queue.isEmpty() -> {
                val msg = when (filter) {
                    "DUE" -> "No words are due right now. Come back later, or learn new words below."
                    "FAV" -> "No favorites yet. Tap the star on any card to save it here."
                    else -> "Nothing to study here yet."
                }
                EmptyState(
                    icon = "sparkles",
                    title = "All clear.",
                    body = msg
                ) {
                    LqButton("Study all levels", BtnKind.Primary, icon = "globe") { setFilter("ALL") }
                }
            }
            session.finished -> {
                EmptyState(
                    icon = "trophy",
                    title = "Session complete.",
                    body = "You reviewed ${session.done} word${if (session.done == 1) "" else "s"} and earned +${session.xp} XP. " +
                        if (store.todayReviews >= store.goal) "Daily goal reached — excellent work."
                        else "${store.goal - store.todayReviews} more to hit today's goal."
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        LqButton("Study 20 more", BtnKind.Primary, icon = "rotate") { sessionKey++ }
                        LqButton("Take a quiz", BtnKind.Ghost, icon = "zap") { goQuiz() }
                    }
                }
                // Natural break: confetti + (capped) interstitial ad, once
                // per session and only if words were actually reviewed.
                LaunchedEffect(session.finished, sessionKey) {
                    if (session.finished && session.done > 0 &&
                        adShownForSession != sessionKey
                    ) {
                        adShownForSession = sessionKey
                        store.confettiTick++
                        activity?.let { AdsManager.maybeShowInterstitial(it, store) }
                    }
                }
            }
            else -> {
                val w = session.current!!
                FlashCard(
                    store = store,
                    word = w,
                    flipped = session.flipped,
                    onFlip = { session.flipped = !session.flipped },
                    speak = speak
                )
                if (session.flipped) {
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        SrsButton("Again", "10 min", p.accent, Color.White, Modifier.weight(1f)) {
                            val gained = store.rate(w, "again")
                            session.xp += gained
                            // Re-queue later in the same session
                            val insertAt = minOf(session.queue.size, session.idx + 4)
                            session.queue.add(insertAt, w)
                            session.idx++
                            session.flipped = false
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        SrsButton("Hard", "1 day", Yellow, Color(0xFF16150F), Modifier.weight(1f)) {
                            session.xp += store.rate(w, "hard")
                            session.done++; session.idx++; session.flipped = false
                        }
                        SrsButton("Good", "3 days", p.ink, p.bg, Modifier.weight(1f)) {
                            session.xp += store.rate(w, "good")
                            session.done++; session.idx++; session.flipped = false
                        }
                        SrsButton("Easy", "7 days", BrandBlue, Color.White, Modifier.weight(1f)) {
                            session.xp += store.rate(w, "easy")
                            session.done++; session.idx++; session.flipped = false
                        }
                    }
                } else {
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        LqButton("Skip", BtnKind.Ghost, icon = "skip", modifier = Modifier.weight(1f)) {
                            session.idx++
                            session.flipped = false
                        }
                        LqButton("Show meaning", BtnKind.Accent, icon = "eye", modifier = Modifier.weight(1f)) {
                            session.flipped = true
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun SrsButton(
    label: String, sub: String, bg: Color, fg: Color,
    modifier: Modifier, onClick: () -> Unit
) {
    Column(
        modifier.clip(RoundedCornerShape(7.dp)).background(bg)
            .clickable { onClick() }
            .padding(vertical = 13.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, color = fg, fontSize = 15.5.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(3.dp))
        Text(sub, color = fg.copy(alpha = 0.75f), fontFamily = Mono, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun FlashCard(
    store: Store,
    word: Word,
    flipped: Boolean,
    onFlip: () -> Unit,
    speak: (String, Float) -> Unit
) {
    val p = LocalPalette.current
    val rotation by animateFloatAsState(
        targetValue = if (flipped) 180f else 0f,
        animationSpec = tween(550),
        label = "flip"
    )
    val density = LocalDensity.current.density
    val showBack = rotation > 90f

    Box(
        Modifier.fillMaxWidth().heightIn(min = 520.dp)
            .graphicsLayer {
                rotationY = rotation
                cameraDistance = 14f * density
            }
            .clip(RoundedCornerShape(10.dp))
            .background(p.card)
            .border(1.5.dp, p.ink, RoundedCornerShape(10.dp))
            .clickable { onFlip() }
            .padding(24.dp)
    ) {
        if (!showBack) {
            Column(Modifier.fillMaxSize()) {
                FlashTop(store, word)
                Spacer(Modifier.height(24.dp))
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    DashedEmoji(word.emoji, 158.dp, 88)
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    word.word, color = p.text, fontSize = 46.sp, lineHeight = 50.sp,
                    fontWeight = FontWeight.ExtraBold, letterSpacing = (-1.3).sp,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                WordMeta(word)
                Spacer(Modifier.height(22.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    AudioButton("Listen", main = true) { speak(word.word, 1f) }
                    Spacer(Modifier.width(10.dp))
                    AudioButton("Slow", main = false) { speak(word.word, 0.55f) }
                }
                Spacer(Modifier.weight(1f))
                Text(
                    "TAP CARD TO REVEAL MEANING",
                    color = p.muted, fontFamily = Mono, fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
                )
            }
        } else {
            Column(
                Modifier.fillMaxSize().graphicsLayer { rotationY = 180f }
            ) {
                FlashTop(store, word)
                Spacer(Modifier.height(18.dp))
                Text(
                    word.def, color = p.text, fontSize = 24.sp, lineHeight = 32.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp
                )
                if (word.syn.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        word.syn.forEach { s ->
                            Box(
                                Modifier.clip(RoundedCornerShape(999.dp))
                                    .border(1.dp, p.border, RoundedCornerShape(999.dp))
                                    .padding(horizontal = 13.dp, vertical = 5.dp)
                            ) {
                                Text(s, color = p.muted, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                Box(Modifier.fillMaxWidth().height(1.dp).background(p.border))
                Spacer(Modifier.height(14.dp))
                Text(
                    "EXAMPLES", color = p.muted, fontFamily = Mono, fontSize = 11.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 2.sp
                )
                word.ex.forEach { ex ->
                    ExampleRow(word, ex) { speak(it, 1f) }
                }
            }
        }
    }
}

@Composable
private fun FlashTop(store: Store, word: Word) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LevelBadge(word.level)
            Spacer(Modifier.width(10.dp))
            Text(
                word.cat.uppercase(), color = p.muted, fontFamily = Mono,
                fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp
            )
        }
        val fav = store.prog(word)?.fav == true
        Box(
            Modifier.size(38.dp).clickable {
                val nowFav = store.toggleFav(word)
                store.toast = if (nowFav) "Saved to favorites" else "Removed from favorites"
            },
            contentAlignment = Alignment.Center
        ) {
            LqIcon("star", if (fav) Color(0xFFD9A400) else p.muted, 25.dp)
        }
    }
}

@Composable
fun EmptyState(icon: String, title: String, body: String, actions: @Composable () -> Unit) {
    val p = LocalPalette.current
    CardBox(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(30.dp)) {
            Box(
                Modifier.size(64.dp).clip(RoundedCornerShape(8.dp))
                    .border(1.5.dp, p.border, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) { LqIcon(icon, p.accent, 30.dp) }
            Spacer(Modifier.height(18.dp))
            Text(title, color = p.text, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.7).sp)
            Spacer(Modifier.height(9.dp))
            Text(body, color = p.muted, fontSize = 16.sp, lineHeight = 25.sp)
            Spacer(Modifier.height(20.dp))
            actions()
        }
    }
}
