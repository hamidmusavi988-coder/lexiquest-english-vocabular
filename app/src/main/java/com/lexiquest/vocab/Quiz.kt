package com.lexiquest.vocab

import android.app.Activity

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.random.Random

data class QuizMode(val id: String, val icon: String, val title: String, val desc: String)

val QUIZ_MODES = listOf(
    QuizMode("mixed", "shuffle", "Mixed Quest", "A bit of everything"),
    QuizMode("meaning", "bulb", "Meaning Match", "Pick the right definition"),
    QuizMode("listening", "headphones", "Listening", "Hear it, choose it"),
    QuizMode("blank", "pencil", "Fill the Blank", "Complete the sentence"),
    QuizMode("spelling", "keyboard", "Spelling Bee", "Type the word you hear"),
    QuizMode("speed", "timer", "Speed Round", "60 seconds, go go go")
)

data class Question(val word: Word, val kind: String, val options: List<String>, val answer: String)

class QuizState {
    var phase by mutableStateOf("setup") // setup | playing | result
    var mode by mutableStateOf("mixed")
    var level by mutableStateOf("ALL")
    val questions = mutableStateListOf<Question>()
    var idx by mutableIntStateOf(0)
    var score by mutableIntStateOf(0)
    var combo by mutableIntStateOf(0)
    var bestCombo by mutableIntStateOf(0)
    var xp by mutableIntStateOf(0)
    var picked by mutableStateOf<String?>(null)
    var typed by mutableStateOf("")
    var timeLeft by mutableIntStateOf(60)
    val mistakes = mutableStateListOf<Word>()
    val speed: Boolean get() = mode == "speed"
    val current: Question? get() = questions.getOrNull(idx)
}

/**
 * Words the user has actually reviewed: a progress record earned through
 * study (reps/last/interval set by rating, or mastered). Favorite-only and
 * added-to-study words have a record but no review yet, so they join the
 * quiz pool only after their first review. Includes dictionary words the
 * user added and reviewed (customWords).
 */
private fun reviewedWords(store: Store): List<Word> =
    (Words.all + store.customWords.values).filter { w ->
        val p = store.prog(w) ?: return@filter false
        p.reps > 0 || p.last > 0 || p.interval > 0 || p.status == "mastered"
    }.distinctBy { it.word }

/**
 * Order reviewed words for quizzing: due/learning first, recently reviewed
 * boosted (so a quiz right after a study session covers those words),
 * long-mastered last, with jitter so repeated quizzes vary.
 */
private fun prioritizeReviewed(store: Store, words: List<Word>): List<Word> {
    val now = System.currentTimeMillis()
    val day = 86_400_000L
    return words.map { w ->
        val p = store.prog(w)
        val base = when {
            p == null -> 2.0
            p.status != "mastered" && p.due <= now -> 0.0 // learning & due
            p.status != "mastered" || p.due <= now -> 1.0 // learning, or mastered & due
            else -> 2.0 // mastered, not due
        }
        val age = if (p == null || p.last <= 0) Long.MAX_VALUE else now - p.last
        val recency = when {
            age <= day -> -1.5
            age <= 7 * day -> -0.75
            age <= 30 * day -> -0.25
            else -> 0.0
        }
        w to (base + recency + Random.nextDouble(0.9))
    }.sortedBy { it.second }.map { it.first }
}

private fun makeQuestion(pool: List<Word>, word: Word, kind: String): Question {
    // Distractors may come from the wider level pool; only targets must be
    // reviewed words. Widen to the full course if the pool is too small.
    var distractors = pool.filter { it.word != word.word && it.def != word.def }
        .shuffled().distinctBy { it.def }.take(3)
    if (distractors.size < 3) {
        distractors = (distractors + Words.all.filter {
            it.word != word.word && it.def != word.def
        }.shuffled()).distinctBy { it.word }.distinctBy { it.def }.take(3)
    }
    return when (kind) {
        "meaning" -> Question(
            word, kind,
            (distractors.map { it.def } + word.def).shuffled(), word.def
        )
        else -> Question(
            word, kind,
            (distractors.map { it.word } + word.word).shuffled(), word.word
        )
    }
}

private fun buildQuestions(store: Store, mode: String, level: String): List<Question> {
    val kinds = listOf("meaning", "listening", "blank", "spelling")
    val count = if (mode == "speed") 60 else 10

    // Targets: reviewed words only. The level chip scopes them; if that
    // scope has no reviewed words yet, fall back to all reviewed words —
    // never to random unseen words while reviewed words exist.
    val reviewed = reviewedWords(store)
    val scoped = when (level) {
        "ALL", "LEARNING" -> reviewed
        else -> reviewed.filter { it.level == level }
    }
    val targetPool = scoped.ifEmpty { reviewed }

    val targets: List<Word> = if (targetPool.isNotEmpty()) {
        val ordered = prioritizeReviewed(store, targetPool)
        if (mode != "speed") {
            // Shorter quiz when few words reviewed; never padded with unseen.
            ordered.take(count)
        } else {
            // Speed round cycles the reviewed pool (reshuffled each cycle,
            // no immediate repeat across the boundary) to fill 60 seconds.
            val out = mutableListOf<Word>()
            while (out.size < count) {
                var cycle = if (out.isEmpty()) ordered else ordered.shuffled()
                if (cycle.size > 1 && out.isNotEmpty() &&
                    cycle.first().word == out.last().word
                ) {
                    cycle = cycle.drop(1) + cycle.first()
                }
                out += cycle
            }
            out.take(count)
        }
    } else {
        // Brand-new user (nothing reviewed yet): level words, as before,
        // with any queued/favorited words first.
        val fallbackPool = when (level) {
            "ALL", "LEARNING" ->
                if (store.userLevel in Words.levels) Words.ofLevel(store.userLevel)
                else Words.all
            else -> Words.ofLevel(level)
        }
        val queued = fallbackPool.filter { store.prog(it) != null }.shuffled()
        (queued + fallbackPool.shuffled()).distinctBy { it.word }.take(count)
    }

    // Distractors keep the level personalization.
    val distractorPool = when (level) {
        "ALL", "LEARNING" ->
            if (store.userLevel in Words.levels) Words.ofLevel(store.userLevel)
            else Words.all
        else -> Words.ofLevel(level)
    }

    return targets.mapIndexed { i, w ->
        var kind = when (mode) {
            "mixed" -> kinds[i % kinds.size]
            "speed" -> listOf("meaning", "listening", "blank")[i % 3]
            else -> mode
        }
        // Fill-in-blank needs an example containing the word (dictionary
        // words added to study may not have one); use Meaning instead.
        if (kind == "blank") {
            val wordRegex = Regex(
                "\\b" + Regex.escape(w.word) + "\\b", RegexOption.IGNORE_CASE
            )
            if (w.ex.none { wordRegex.containsMatchIn(it) }) kind = "meaning"
        }
        makeQuestion(distractorPool, w, kind)
    }
}

@Composable
fun QuizScreen(
    store: Store,
    speak: (String, Float) -> Unit,
    autoStart: Boolean = false,
    onAutoStartConsumed: () -> Unit = {}
) {
    val p = LocalPalette.current
    @Suppress("UNUSED_EXPRESSION") store.version
    // Quiz targets reviewed words across all levels by default (recent/due
    // first); level chips scope the reviewed pool per session.
    val quiz = remember { QuizState() }
    val haptics = LocalHapticFeedback.current
    val activity = LocalContext.current as? Activity

    fun start() {
        quiz.questions.clear()
        quiz.questions.addAll(buildQuestions(store, quiz.mode, quiz.level))
        quiz.idx = 0; quiz.score = 0; quiz.combo = 0; quiz.bestCombo = 0
        quiz.xp = 0; quiz.picked = null; quiz.typed = ""; quiz.timeLeft = 60
        quiz.mistakes.clear()
        quiz.phase = "playing"
    }

    // Home "Quick quiz": jump straight into a Mixed Quest (10 questions
    // from reviewed words, all levels) without the mode picker. The flag
    // is consumed immediately so it fires exactly once per tap.
    LaunchedEffect(autoStart) {
        if (autoStart) {
            quiz.mode = "mixed"
            quiz.level = "ALL"
            start()
            onAutoStartConsumed()
        }
    }

    fun finish() {
        if (quiz.phase == "result") return
        if (quiz.speed) {
            if (quiz.score > store.bestSpeed) store.bestSpeed = quiz.score
        } else {
            val pct = if (quiz.questions.isEmpty()) 0
            else quiz.score * 100 / quiz.questions.size
            if (pct > store.bestQuiz) store.bestQuiz = pct
            if (pct >= 70) store.confettiTick++
        }
        store.checkAchievements()
        store.touch()
        quiz.phase = "result"
        // Natural break: (capped) interstitial ad after a real quiz.
        if (quiz.questions.isNotEmpty()) {
            activity?.let { AdsManager.maybeShowInterstitial(it, store) }
        }
    }

    fun answer(choice: String) {
        val q = quiz.current ?: return
        if (quiz.picked != null) return
        quiz.picked = choice
        val correct = choice.trim().equals(q.answer.trim(), ignoreCase = true)
        store.quizAnswered++
        if (correct) {
            store.quizCorrect++
            quiz.score++
            quiz.combo++
            quiz.bestCombo = maxOf(quiz.bestCombo, quiz.combo)
            val gained = 8 + if (quiz.combo >= 3) 4 else 0
            quiz.xp += gained
            store.addXp(gained)
        } else {
            quiz.combo = 0
            quiz.mistakes.add(q.word)
            store.markQuizMiss(q.word)
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        store.checkAchievements()
        store.touch()
    }

    fun next() {
        quiz.picked = null
        quiz.typed = ""
        quiz.idx++
        if (!quiz.speed && quiz.idx >= quiz.questions.size) finish()
        if (quiz.speed && quiz.idx >= quiz.questions.size) finish()
    }

    // Speed timer
    LaunchedEffect(quiz.phase, quiz.mode) {
        if (quiz.phase == "playing" && quiz.speed) {
            while (quiz.timeLeft > 0 && quiz.phase == "playing") {
                delay(1000)
                quiz.timeLeft--
            }
            if (quiz.phase == "playing") finish()
        }
    }

    // Auto-play listening / spelling questions
    val currentQ = quiz.current
    LaunchedEffect(quiz.phase, quiz.idx) {
        if (quiz.phase == "playing" && currentQ != null &&
            (currentQ.kind == "listening" || currentQ.kind == "spelling")
        ) {
            delay(350)
            speak(currentQ.word.word, 1f)
        }
    }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 24.dp)
    ) {
        Eyebrow("zap", "QUIZ QUEST")
        Spacer(Modifier.height(16.dp))
        DisplayTitle("Test it.", "Prove it.", small = true)
        Spacer(Modifier.height(22.dp))

        when (quiz.phase) {
            "setup" -> QuizSetup(store, quiz, onStart = { start() })
            "playing" -> {
                val q = quiz.current
                if (q == null) {
                    LaunchedEffect(Unit) { finish() }
                } else {
                    QuizPlaying(
                        store, quiz, q,
                        onAnswer = { answer(it) },
                        onNext = { next() },
                        speak = speak
                    )
                }
            }
            else -> QuizResult(quiz, onAgain = { start() }, onSetup = { quiz.phase = "setup" })
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun QuizSetup(store: Store, quiz: QuizState, onStart: () -> Unit) {
    val p = LocalPalette.current
    CardBox(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(22.dp)) {
            Text("Choose your quest", color = p.text, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp)
            Spacer(Modifier.height(8.dp))
            val reviewedCount = remember(store.version) { reviewedWords(store).size }
            val scopedCount = remember(store.version, quiz.level) {
                val reviewed = reviewedWords(store)
                when (quiz.level) {
                    "ALL", "LEARNING" -> reviewed.size
                    else -> reviewed.count { it.level == quiz.level }
                }
            }
            val effectiveCount = if (scopedCount > 0) scopedCount else reviewedCount
            Text(
                when {
                    effectiveCount > 0 -> {
                        val amount = if (quiz.mode == "speed") "60 seconds of questions"
                        else "${minOf(10, effectiveCount)} questions"
                        "$amount from your reviewed words — recent, due and " +
                            "learning words first. Missed words go straight " +
                            "into your review queue." +
                            if (scopedCount == 0 && quiz.level !in listOf("ALL", "LEARNING"))
                                " No reviewed ${quiz.level} words yet, so all " +
                                    "your reviewed words are used."
                            else ""
                    }
                    else -> "10 questions, instant feedback, combo bonuses. " +
                        "Study some words first and your quizzes will be " +
                        "built from the words you reviewed."
                },
                color = p.muted, fontSize = 15.5.sp, lineHeight = 24.sp
            )
            Spacer(Modifier.height(18.dp))
            Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                QUIZ_MODES.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                        pair.forEach { m ->
                            ModeCard(m, quiz.mode == m.id, Modifier.weight(1f)) { quiz.mode = m.id }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LqChip("All levels", quiz.level == "ALL") { quiz.level = "ALL" }
                Words.levels.forEach { lv ->
                    LqChip(lv, quiz.level == lv) { quiz.level = lv }
                }
            }
            Spacer(Modifier.height(20.dp))
            LqButton("Start quiz", BtnKind.Primary, icon = "arrow", modifier = Modifier.fillMaxWidth()) { onStart() }
            if (store.bestQuiz > 0 || store.bestSpeed > 0) {
                Spacer(Modifier.height(14.dp))
                Text(
                    "BEST QUIZ ${store.bestQuiz}% · BEST SPEED ${store.bestSpeed}",
                    color = p.muted, fontFamily = Mono, fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun ModeCard(mode: QuizMode, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    Column(
        modifier.clip(RoundedCornerShape(8.dp)).background(p.card)
            .border(1.5.dp, if (active) p.ink else p.border, RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(17.dp)
    ) {
        Box(
            Modifier.size(42.dp).clip(RoundedCornerShape(6.dp))
                .background(if (active) Yellow else Color.Transparent)
                .border(1.5.dp, if (active) Yellow else p.border, RoundedCornerShape(6.dp)),
            contentAlignment = Alignment.Center
        ) {
            LqIcon(mode.icon, if (active) Color(0xFF16150F) else p.muted, 21.dp)
        }
        Spacer(Modifier.height(12.dp))
        Text(mode.title, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(4.dp))
        Text(mode.desc, color = p.muted, fontSize = 12.5.sp, lineHeight = 18.sp)
    }
}

@Composable
private fun QuizPlaying(
    store: Store,
    quiz: QuizState,
    q: Question,
    onAnswer: (String) -> Unit,
    onNext: () -> Unit,
    speak: (String, Float) -> Unit
) {
    val p = LocalPalette.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (quiz.speed) "${quiz.score} correct" else "Q ${quiz.idx + 1} / ${quiz.questions.size}",
            color = p.text, fontFamily = Mono, fontSize = 12.5.sp, fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.width(13.dp))
        Box(Modifier.weight(1f)) {
            LqProgress(
                if (quiz.speed) quiz.timeLeft / 60f
                else quiz.idx.toFloat() / quiz.questions.size.coerceAtLeast(1),
                p.accent, p.border
            )
        }
        Spacer(Modifier.width(13.dp))
        if (quiz.combo >= 2) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LqIcon("flame", p.accent, 15.dp)
                Spacer(Modifier.width(4.dp))
                Text("×${quiz.combo}", color = p.accent, fontFamily = Mono, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(10.dp))
        }
        Text(
            if (quiz.speed) "${quiz.timeLeft}s" else "SCORE ${quiz.score}",
            color = if (quiz.speed && quiz.timeLeft <= 10) p.bad else p.text,
            fontFamily = Mono, fontSize = 12.5.sp, fontWeight = FontWeight.Bold
        )
    }
    Spacer(Modifier.height(16.dp))

    CardBox(Modifier.fillMaxWidth(), borderColor = p.ink) {
        Column(
            Modifier.padding(horizontal = 22.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val (kindIcon, kindLabel) = when (q.kind) {
                "meaning" -> "bulb" to "WHAT DOES IT MEAN?"
                "listening" -> "headphones" to "LISTEN — WHICH WORD IS IT?"
                "blank" -> "pencil" to "FILL IN THE BLANK"
                else -> "keyboard" to "TYPE THE WORD YOU HEAR"
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                LqIcon(kindIcon, p.accent, 16.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    kindLabel, color = p.muted, fontFamily = Mono, fontSize = 11.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 2.sp
                )
            }

            when (q.kind) {
                "meaning" -> {
                    Spacer(Modifier.height(18.dp))
                    DashedEmoji(q.word.emoji, 132.dp, 72)
                    Spacer(Modifier.height(14.dp))
                    Text(
                        q.word.word, color = p.text, fontSize = 42.sp, lineHeight = 46.sp,
                        fontWeight = FontWeight.ExtraBold, letterSpacing = (-1.1).sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(6.dp))
                    WordMeta(q.word)
                    Spacer(Modifier.height(14.dp))
                    AudioButton("Listen", main = false) { speak(q.word.word, 1f) }
                }
                "listening", "spelling" -> {
                    Spacer(Modifier.height(20.dp))
                    Box(
                        Modifier.size(84.dp).clip(RoundedCornerShape(8.dp))
                            .background(Yellow).clickable { speak(q.word.word, 1f) },
                        contentAlignment = Alignment.Center
                    ) { LqIcon("volume", Color(0xFF16150F), 34.dp) }
                    Spacer(Modifier.height(14.dp))
                    AudioButton("Slow replay", main = false) { speak(q.word.word, 0.55f) }
                    if (q.kind == "spelling") {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "Hint: ${q.word.def}",
                            color = p.muted, fontSize = 15.sp, lineHeight = 22.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                "blank" -> {
                    Spacer(Modifier.height(14.dp))
                    val sentence = q.word.ex.first()
                    val blanked = sentence.replace(
                        Regex("\\b" + Regex.escape(q.word.word) + "\\b", RegexOption.IGNORE_CASE),
                        "________"
                    )
                    Text(
                        blanked, color = p.text, fontSize = 22.sp, lineHeight = 34.sp,
                        fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Hint: ${q.word.def}",
                        color = p.muted, fontSize = 15.sp, lineHeight = 22.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            if (q.kind == "spelling") {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = quiz.typed,
                        onValueChange = { quiz.typed = it },
                        placeholder = { Text("Type the word…", color = p.muted) },
                        singleLine = true,
                        enabled = quiz.picked == null,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(7.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = p.ink,
                            unfocusedBorderColor = p.border,
                            focusedTextColor = p.text,
                            unfocusedTextColor = p.text,
                            cursorColor = p.accent
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = {
                            if (quiz.typed.isNotBlank()) onAnswer(quiz.typed)
                        })
                    )
                    LqButton("Check", BtnKind.Accent) {
                        if (quiz.typed.isNotBlank()) onAnswer(quiz.typed)
                    }
                }
            } else {
                Column(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    q.options.forEach { opt ->
                        OptionRow(opt, q, quiz.picked) { onAnswer(opt) }
                    }
                }
            }

            if (quiz.picked != null) {
                val correct = quiz.picked!!.trim().equals(q.answer.trim(), ignoreCase = true)
                Spacer(Modifier.height(18.dp))
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                        .background(if (correct) p.goodBg else p.badBg)
                        .border(1.5.dp, if (correct) p.good else p.bad, RoundedCornerShape(8.dp))
                        .padding(17.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LqIcon(if (correct) "check" else "x", if (correct) p.good else p.bad, 19.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (correct) "Correct." + if (quiz.combo >= 3) " Combo ×${quiz.combo}." else ""
                            else "Not quite.",
                            color = p.text, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "${q.word.word} (${q.word.pos}) — ${q.word.def}",
                        color = p.text, fontSize = 15.5.sp, lineHeight = 23.sp
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        highlighted(q.word.ex.first(), q.word.word, p.accent),
                        color = p.muted, fontSize = 14.5.sp, lineHeight = 21.sp
                    )
                }
                Spacer(Modifier.height(14.dp))
                val last = quiz.idx >= quiz.questions.size - 1
                LqButton(
                    when {
                        quiz.speed -> "Next"
                        last -> "See results"
                        else -> "Next question"
                    },
                    BtnKind.Primary, icon = "arrow",
                    modifier = Modifier.fillMaxWidth()
                ) { onNext() }
            }
        }
    }
}

@Composable
private fun OptionRow(opt: String, q: Question, picked: String?, onClick: () -> Unit) {
    val p = LocalPalette.current
    val isAnswer = opt == q.answer
    val isPicked = opt == picked
    val bg = when {
        picked == null -> p.card
        isAnswer -> p.goodBg
        isPicked -> p.badBg
        else -> p.card
    }
    val borderColor = when {
        picked == null -> p.border
        isAnswer -> p.good
        isPicked -> p.bad
        else -> p.border
    }
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(7.dp))
            .background(bg)
            .border(1.5.dp, borderColor, RoundedCornerShape(7.dp))
            .clickable(enabled = picked == null) { onClick() }
            .padding(horizontal = 17.dp, vertical = 16.dp)
    ) {
        Text(
            opt,
            color = if (picked != null && !isAnswer && !isPicked) p.muted else p.text,
            fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 23.sp
        )
    }
}

@Composable
private fun QuizResult(quiz: QuizState, onAgain: () -> Unit, onSetup: () -> Unit) {
    val p = LocalPalette.current
    val total = quiz.questions.size.coerceAtLeast(1)
    val pct = if (quiz.speed) 0 else quiz.score * 100 / total
    val (icon, headline, msg) = when {
        quiz.speed -> Triple(
            "timer", "Time's up.",
            "You answered ${quiz.score} correctly in 60 seconds."
        )
        pct >= 90 -> Triple("trophy", "Outstanding.", "Nearly perfect — this level is yours.")
        pct >= 70 -> Triple("medal", "Great work.", "Strong recall. Keep the streak alive.")
        pct >= 50 -> Triple("flag", "Good effort.", "The missed words are queued for review.")
        else -> Triple("flag", "Keep going.", "Every miss is now in your review queue — that's how it sticks.")
    }
    CardBox(Modifier.fillMaxWidth(), borderColor = p.ink) {
        Column(Modifier.padding(26.dp)) {
            Box(
                Modifier.size(72.dp).clip(RoundedCornerShape(8.dp)).background(Yellow),
                contentAlignment = Alignment.Center
            ) { LqIcon(icon, Color(0xFF16150F), 36.dp) }
            Spacer(Modifier.height(18.dp))
            Text(headline, color = p.text, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.8).sp)
            Spacer(Modifier.height(6.dp))
            Text(
                if (quiz.speed) "${quiz.score}" else "$pct%",
                color = p.accent, fontSize = 58.sp, lineHeight = 62.sp,
                fontWeight = FontWeight.ExtraBold, letterSpacing = (-1.8).sp
            )
            Text(
                if (quiz.speed) "correct answers" else "${quiz.score} of ${quiz.questions.size} correct",
                color = p.muted, fontFamily = Mono, fontSize = 12.sp,
                fontWeight = FontWeight.Bold, letterSpacing = 1.sp
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "$msg\n+${quiz.xp} XP earned" +
                    if (quiz.bestCombo >= 3) " · best combo ×${quiz.bestCombo}" else "",
                color = p.muted, fontSize = 16.sp, lineHeight = 25.sp
            )

            if (quiz.mistakes.isNotEmpty()) {
                Spacer(Modifier.height(20.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(p.border))
                Spacer(Modifier.height(16.dp))
                Text(
                    "WORDS TO REVIEW — ADDED TO YOUR DUE LIST",
                    color = p.muted, fontFamily = Mono, fontSize = 11.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp
                )
                quiz.mistakes.distinctBy { it.word }.forEach { w ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(w.word, color = p.text, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(14.dp))
                        Text(
                            w.def, color = p.muted, fontSize = 14.sp, lineHeight = 20.sp,
                            textAlign = TextAlign.End, modifier = Modifier.weight(1f)
                        )
                    }
                }
            } else if (!quiz.speed) {
                Spacer(Modifier.height(14.dp))
                Text("Flawless — no mistakes.", color = p.good, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }

            Spacer(Modifier.height(22.dp))
            LqButton("Play again", BtnKind.Primary, icon = "rotate", modifier = Modifier.fillMaxWidth()) { onAgain() }
            Spacer(Modifier.height(10.dp))
            LqButton("Change quest", BtnKind.Ghost, modifier = Modifier.fillMaxWidth()) { onSetup() }
        }
    }
}
