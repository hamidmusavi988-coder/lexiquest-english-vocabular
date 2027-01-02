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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

class StudySession {
    val queue = mutableStateListOf<Word>()
    var idx by mutableIntStateOf(0)
    /** Every rating counts as a review, including "Again" repeats. */
    var rated by mutableIntStateOf(0)
    var againCount by mutableIntStateOf(0)
    var hardCount by mutableIntStateOf(0)
    var goodCount by mutableIntStateOf(0)
    var easyCount by mutableIntStateOf(0)
    /** Skips are not reviews and never inflate the reviewed count. */
    var skipped by mutableIntStateOf(0)
    var masteredThisSession by mutableIntStateOf(0)
    var combo by mutableIntStateOf(0)
    var bestCombo by mutableIntStateOf(0)
    val uniqueWords = mutableSetOf<String>()
    var xp by mutableIntStateOf(0)
    var flipped by mutableStateOf(false)
    var started by mutableStateOf(false)
    val current: Word? get() = queue.getOrNull(idx)
    val finished: Boolean get() = started && idx >= queue.size
    /** Share of ratings recalled strongly (Good or Easy), 0..100. */
    val strongRecallPct: Int
        get() = if (rated == 0) 0 else (goodCount + easyCount) * 100 / rated

    fun reset(words: List<Word>) {
        queue.clear()
        queue.addAll(words)
        idx = 0
        rated = 0
        againCount = 0
        hardCount = 0
        goodCount = 0
        easyCount = 0
        skipped = 0
        masteredThisSession = 0
        combo = 0
        bestCombo = 0
        uniqueWords.clear()
        xp = 0
        flipped = false
        started = true
    }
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
    // Mix: at most half the session is due repeats (Again/Hard from before),
    // the rest is new words — so a session never feels like yesterday again.
    val duePart = due.take(10)
    val rest = (fresh + learning + mastered + due.drop(10)).take(20 - duePart.size)
    return (duePart + rest).shuffled()
}

/**
 * One-screen Study page: no page scrolling and no big headline (removed at
 * the user's request so the card gets the height). Eyebrow, chips and
 * progress are compact and fixed; the flashcard takes all remaining height
 * via weight; the action buttons are pinned at the bottom. The card back
 * compacts itself on short screens instead of scrolling, so definition,
 * synonyms and both examples stay visible together.
 */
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
        session.reset(buildQueue(store, filter))
    }

    val counts = store.counts()
    Column(
        Modifier.fillMaxSize()
            .padding(horizontal = 18.dp, vertical = 10.dp)
    ) {
        Eyebrow("layers", "FLASHCARDS · SPACED REPETITION")
        // No "Review. Recall. Remember." headline: the user asked to cut it
        // so the flashcard gets ~75dp more height and the card back fits
        // without scrolling/clipping.
        Spacer(Modifier.height(11.dp))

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
        Spacer(Modifier.height(11.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                LqProgress(
                    if (session.queue.isEmpty()) 0f
                    else session.idx.toFloat() / session.queue.size,
                    p.accent, p.border
                )
            }
            Spacer(Modifier.width(13.dp))
            Text(
                "${session.idx} / ${session.queue.size}",
                color = p.muted, fontFamily = Mono, fontSize = 12.5.sp, fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(12.dp))

        when {
            session.queue.isEmpty() -> {
                val msg = when (filter) {
                    "DUE" -> "No words are due right now. Come back later, or learn new words below."
                    "FAV" -> "No favorites yet. Tap the star on any card to save it here."
                    else -> "Nothing to study here yet."
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    EmptyState(
                        icon = "sparkles",
                        title = "All clear.",
                        body = msg
                    ) {
                        LqButton("Study all levels", BtnKind.Primary, icon = "globe") { setFilter("ALL") }
                    }
                }
            }
            session.finished -> {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    CardBox(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(22.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    Modifier.size(52.dp).clip(RoundedCornerShape(8.dp))
                                        .background(Yellow),
                                    contentAlignment = Alignment.Center
                                ) { LqIcon("trophy", Color(0xFF0A1730), 26.dp) }
                                Spacer(Modifier.width(14.dp))
                                Column {
                                    Text(
                                        when {
                                            session.rated == 0 -> "Session ended."
                                            session.againCount == 0 && session.skipped == 0 ->
                                                "Perfect session."
                                            else -> "Session complete."
                                        },
                                        color = p.text, fontSize = 25.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = (-0.7).sp
                                    )
                                    Text(
                                        "+${session.xp} XP this session · total ${store.xp} XP",
                                        color = p.accent, fontFamily = Mono, fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Spacer(Modifier.height(18.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                SessionStat("${session.rated}", "Reviewed", Modifier.weight(1f))
                                SessionStat(
                                    "${session.strongRecallPct}%", "Strong recall",
                                    Modifier.weight(1f)
                                )
                                SessionStat("${session.bestCombo}", "Best combo", Modifier.weight(1f))
                            }
                            Spacer(Modifier.height(14.dp))
                            Text(
                                buildString {
                                    append("${session.uniqueWords.size} unique word")
                                    append(if (session.uniqueWords.size == 1) "" else "s")
                                    if (session.masteredThisSession > 0) {
                                        append(" · ${session.masteredThisSession} newly mastered")
                                    }
                                    if (session.againCount > 0) {
                                        append(" · ${session.againCount} to revisit soon")
                                    }
                                    if (session.skipped > 0) {
                                        append(" · ${session.skipped} skipped (not counted)")
                                    }
                                    append(". ")
                                    append(
                                        if (store.todayReviews >= store.goal)
                                            "Daily goal reached — excellent work."
                                        else "${store.goal - store.todayReviews} more to hit today's goal."
                                    )
                                },
                                color = p.muted, fontSize = 14.5.sp, lineHeight = 21.sp
                            )
                            Spacer(Modifier.height(16.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                LqButton(
                                    "Study 20 more", BtnKind.Primary, icon = "rotate",
                                    modifier = Modifier.fillMaxWidth()
                                ) { sessionKey++ }
                                LqButton(
                                    "Take a quiz", BtnKind.Ghost, icon = "zap",
                                    modifier = Modifier.fillMaxWidth()
                                ) { goQuiz() }
                            }
                        }
                    }
                }
                // Natural break: confetti + (capped) interstitial ad, once
                // per session and only if words were actually reviewed.
                LaunchedEffect(session.finished, sessionKey) {
                    if (session.finished && session.rated > 0 &&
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
                    speak = speak,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.height(12.dp))
                if (session.flipped) {
                    fun handleRating(grade: String) {
                        val wasMastered = store.prog(w)?.status == "mastered"
                        session.xp += store.rate(w, grade)
                        session.rated++
                        session.uniqueWords.add(w.word)
                        if (!wasMastered && store.prog(w)?.status == "mastered") {
                            session.masteredThisSession++
                        }
                        when (grade) {
                            "again" -> {
                                session.againCount++
                                session.combo = 0
                                // Counts as reviewed now, and returns later
                                // in this same session for another try.
                                val insertAt = minOf(session.queue.size, session.idx + 4)
                                session.queue.add(insertAt, w)
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            "hard" -> { session.hardCount++; session.combo = 0 }
                            "good" -> {
                                session.goodCount++
                                session.combo++
                                if (session.combo > session.bestCombo) {
                                    session.bestCombo = session.combo
                                }
                            }
                            else -> {
                                session.easyCount++
                                session.combo++
                                if (session.combo > session.bestCombo) {
                                    session.bestCombo = session.combo
                                }
                            }
                        }
                        session.idx++
                        session.flipped = false
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        SrsButton("Again", "10 min", p.accent, Color.White, Modifier.weight(1f)) {
                            handleRating("again")
                        }
                        SrsButton("Hard", "1 day", Yellow, Color(0xFF16150F), Modifier.weight(1f)) {
                            handleRating("hard")
                        }
                        SrsButton("Good", "3 days", p.ink, p.bg, Modifier.weight(1f)) {
                            handleRating("good")
                        }
                        SrsButton("Easy", "7 days", BrandBlue, Color.White, Modifier.weight(1f)) {
                            handleRating("easy")
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        LqButton("Skip", BtnKind.Ghost, icon = "skip", modifier = Modifier.weight(1f)) {
                            session.skipped++
                            session.combo = 0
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
    }
}

@Composable
private fun SessionStat(number: String, label: String, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Column(
        modifier.clip(RoundedCornerShape(8.dp)).background(p.paper)
            .border(1.dp, p.border, RoundedCornerShape(8.dp))
            .padding(vertical = 12.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            number, color = p.text, fontSize = 22.sp,
            fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp
        )
        Spacer(Modifier.height(3.dp))
        Text(
            label.uppercase(), color = p.muted, fontFamily = Mono,
            fontSize = 9.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp,
            textAlign = TextAlign.Center
        )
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
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, color = fg, fontSize = 15.5.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(2.dp))
        Text(sub, color = fg.copy(alpha = 0.75f), fontFamily = Mono, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
    }
}

/** A tapped synonym shown over the card back for 5 seconds. */
private data class SynPreview(
    val word: String,
    val pos: String = "",
    val ipa: String = "",
    val def: String = "",
    val loading: Boolean = false,
    val found: Boolean = true
)

/**
 * Immediate (no-IO) synonym lookup: course words, then the user's custom
 * dictionary words, then the dictionary dataset if it is already loaded.
 * Returns a loading preview if the dictionary still needs loading, or a
 * not-found preview if it is loaded and has no match.
 */
private fun lookupSynonymLocal(store: Store, raw: String): SynPreview {
    val lower = raw.trim().lowercase()
    val course = Words.byWord[lower]
        ?: Words.byWord[raw.trim()]
        ?: store.customWords[raw.trim()]
        ?: store.customWords.values.firstOrNull { it.word.equals(raw.trim(), ignoreCase = true) }
    if (course != null) {
        return SynPreview(course.word, course.pos, course.ipa, course.def)
    }
    val dict = DictionaryData.byWord[lower]
    if (dict != null) {
        return SynPreview(dict.word, dict.pos, dict.ipa, dict.def)
    }
    return if (DictionaryData.loaded) {
        SynPreview(raw.trim(), found = false)
    } else {
        SynPreview(raw.trim(), loading = true)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FlashCard(
    store: Store,
    word: Word,
    flipped: Boolean,
    onFlip: () -> Unit,
    speak: (String, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val rotation by animateFloatAsState(
        targetValue = if (flipped) 180f else 0f,
        animationSpec = tween(550),
        label = "flip"
    )
    val density = LocalDensity.current.density
    val showBack = rotation > 90f

    // Synonym preview: tapping a synonym chip on the back shows that word
    // for 5 seconds, then returns to the word being studied.
    var hintShown by remember(word.word) { mutableStateOf(false) }
    var preview by remember { mutableStateOf<SynPreview?>(null) }
    var previewNonce by remember { mutableIntStateOf(0) }

    // Flipping or moving to the next word (rating/skip) clears any preview;
    // leaving the screen cancels the effects below with the composition.
    LaunchedEffect(word.word, flipped) { preview = null }

    // 5-second auto-return. Keyed by nonce so re-tapping a synonym (even the
    // same one) restarts the timer; a new tap cancels the previous delay.
    LaunchedEffect(previewNonce) {
        if (preview != null) {
            delay(5_000)
            preview = null
        }
    }

    // If the dictionary dataset was not loaded yet, load it in the
    // background and fill in the preview (unless it already closed/changed).
    LaunchedEffect(previewNonce) {
        val target = preview
        if (target != null && target.loading) {
            withContext(Dispatchers.IO) {
                runCatching { DictionaryData.load(context) }
            }
            if (preview?.word == target.word && preview?.loading == true) {
                preview = lookupSynonymLocal(store, target.word)
            }
        }
    }

    Box(
        modifier.fillMaxWidth()
            .graphicsLayer {
                rotationY = rotation
                cameraDistance = 14f * density
            }
            .clip(RoundedCornerShape(10.dp))
            .background(p.card)
            .border(1.5.dp, p.ink, RoundedCornerShape(10.dp))
            .clickable { onFlip() }
            .padding(18.dp)
    ) {
        if (!showBack) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                // Emoji area shrinks with the card so everything fits.
                val emojiBox = (maxHeight - 215.dp).coerceIn(52.dp, 176.dp)
                Column(Modifier.fillMaxSize()) {
                    FlashTop(store, word)
                    Spacer(Modifier.height(10.dp))
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        DashedEmoji(word.emoji, emojiBox, (emojiBox.value * 0.55f).toInt())
                    }
                    Spacer(Modifier.height(10.dp))
                    // Auto-shrinks: long words are never clipped.
                    FitWordText(word.word, 44.sp, p.text, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(4.dp))
                    WordMeta(word)
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        AudioButton("Listen", main = true) { speak(word.word, 1f) }
                        Spacer(Modifier.width(10.dp))
                        AudioButton("Slow", main = false) { speak(word.word, 0.55f) }
                    }
                    Spacer(Modifier.height(10.dp))
                    val letters = word.word.count { it.isLetter() }
                    Text(
                        if (hintShown)
                            "HINT · STARTS WITH “${word.word.firstOrNull()?.uppercase() ?: ""}” · $letters LETTERS" +
                                if (word.syn.isNotEmpty())
                                    " · CLOSE TO “${word.syn.first().uppercase()}”"
                                else ""
                        else "NEED A HINT? TAP HERE",
                        color = if (hintShown) p.accent else p.muted,
                        fontFamily = Mono, fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                            .clickable { hintShown = !hintShown }
                            .padding(vertical = 6.dp)
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        "TAP CARD TO REVEAL MEANING",
                        color = p.muted, fontFamily = Mono, fontSize = 11.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp,
                        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        } else {
            // Card back: NO internal scrolling (it clipped examples and
            // scrolled the definition away, which looked like overlap).
            // On short cards everything compacts a step so definition,
            // synonyms and both examples fit together.
            BoxWithConstraints(
                Modifier.fillMaxSize().graphicsLayer { rotationY = 180f }
            ) {
                val dense = maxHeight < 340.dp
                Column(Modifier.fillMaxSize()) {
                    FlashTop(store, word)
                    Spacer(Modifier.height(if (dense) 6.dp else 10.dp))
                    Text(
                        word.def, color = p.text,
                        fontSize = if (dense) 18.sp else 20.sp,
                        lineHeight = if (dense) 23.sp else 26.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp
                    )
                    if (word.syn.isNotEmpty()) {
                        Spacer(Modifier.height(if (dense) 8.dp else 11.dp))
                        Text(
                            "SYNONYMS · TAP TO PEEK", color = p.muted, fontFamily = Mono,
                            fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp
                        )
                        Spacer(Modifier.height(if (dense) 5.dp else 7.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(if (dense) 6.dp else 8.dp)
                        ) {
                            word.syn.forEach { s ->
                                Row(
                                    Modifier.clip(RoundedCornerShape(999.dp))
                                        .background(p.paper)
                                        .border(1.5.dp, p.accent, RoundedCornerShape(999.dp))
                                        .clickable {
                                            preview = lookupSynonymLocal(store, s)
                                            previewNonce++
                                        }
                                        .padding(
                                            horizontal = 12.dp,
                                            vertical = if (dense) 4.dp else 6.dp
                                        ),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        s, color = p.text,
                                        fontSize = if (dense) 12.5.sp else 13.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    LqIcon("arrow", p.accent, 13.dp)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(if (dense) 9.dp else 13.dp))
                    Box(Modifier.fillMaxWidth().height(1.dp).background(p.border))
                    Spacer(Modifier.height(if (dense) 7.dp else 10.dp))
                    Text(
                        "EXAMPLES", color = p.muted, fontFamily = Mono, fontSize = 11.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 2.sp
                    )
                    word.ex.forEach { ex ->
                        ExampleRow(word, ex, compact = true, dense = dense) { speak(it, 1f) }
                    }
                    Spacer(Modifier.weight(1f))
                }
            }
        }

        // Synonym preview overlay (counter-rotated: card is showing its back).
        val pv = preview
        if (pv != null) {
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer { rotationY = 180f }
                    .clip(RoundedCornerShape(8.dp))
                    .background(p.paper)
                    .border(1.5.dp, p.accent, RoundedCornerShape(8.dp))
                    .clickable { preview = null }
                    .padding(20.dp)
            ) {
                Column(Modifier.fillMaxSize()) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "SYNONYM", color = p.accent, fontFamily = Mono,
                            fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp
                        )
                        Box(
                            Modifier.size(34.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .border(1.5.dp, p.border, RoundedCornerShape(5.dp))
                                .clickable { preview = null },
                            contentAlignment = Alignment.Center
                        ) { LqIcon("x", p.text, 16.dp) }
                    }
                    Spacer(Modifier.weight(1f))
                    FitWordText(
                        pv.word, 36.sp, p.text, Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Start
                    )
                    if (pv.pos.isNotBlank() || pv.ipa.isNotBlank()) {
                        Spacer(Modifier.height(5.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (pv.pos.isNotBlank()) {
                                Text(
                                    pv.pos, color = p.muted, fontStyle = FontStyle.Italic,
                                    fontSize = 14.5.sp
                                )
                            }
                            if (pv.ipa.isNotBlank()) {
                                Spacer(Modifier.width(11.dp))
                                Text(
                                    pv.ipa, color = p.accent, fontFamily = Mono,
                                    fontSize = 15.sp, fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        when {
                            pv.loading -> "Looking it up…"
                            !pv.found -> "Not in the dictionary."
                            else -> pv.def
                        },
                        color = if (pv.found && !pv.loading) p.text else p.muted,
                        fontSize = 19.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(16.dp))
                    AudioButton("Listen", main = true) { speak(pv.word, 1f) }
                    Spacer(Modifier.weight(1f))
                    Text(
                        "TAP TO CLOSE · BACK TO “${word.word.uppercase()}” IN 5 SECONDS",
                        color = p.muted, fontFamily = Mono, fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp
                    )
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
        Column(Modifier.padding(24.dp)) {
            Box(
                Modifier.size(56.dp).clip(RoundedCornerShape(8.dp))
                    .border(1.5.dp, p.border, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) { LqIcon(icon, p.accent, 27.dp) }
            Spacer(Modifier.height(14.dp))
            Text(title, color = p.text, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.7).sp)
            Spacer(Modifier.height(8.dp))
            Text(body, color = p.muted, fontSize = 15.5.sp, lineHeight = 23.sp)
            Spacer(Modifier.height(16.dp))
            actions()
        }
    }
}
