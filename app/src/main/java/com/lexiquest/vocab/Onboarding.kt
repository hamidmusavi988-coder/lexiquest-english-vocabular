package com.lexiquest.vocab

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

/* ───────────────── Onboarding & placement test ───────────────── */

val LEVEL_DESCRIPTIONS = mapOf(
    "A1" to "Basic words and simple phrases",
    "A2" to "Everyday conversations and routines",
    "B1" to "Travel, work basics, opinions",
    "B2" to "Fluent discussion, abstract topics",
    "C1" to "Academic and professional English",
    "C2" to "Near-native precision and nuance"
)

val GOAL_OPTIONS = listOf(
    Triple("Travel", "compass", "Airports, hotels, getting around"),
    Triple("Work", "briefcase", "Meetings, email, career growth"),
    Triple("School & exams", "graduation", "Classes, tests, academic reading"),
    Triple("Everyday life", "home", "Conversations, media, daily life")
)

/** Daily minutes → daily goal in words (existing Store.goal setting). */
val DAILY_TIME_OPTIONS = listOf(5 to 10, 10 to 20, 20 to 30, 30 to 50)

/*
 * Adaptive placement test (v2.5.3). The old test — 12 definition→word
 * questions, 2 per level, total-score bands — put people at C2 far too
 * easily: random same-level distractors could be eliminated without
 * knowing the word, there was no "I don't know" so guessing paid, and
 * 11–12/12 was enough for the top level.
 *
 * Now: 20 questions that adapt to the answers (start at B1; a running
 * ability rating moves up/down after each answer and picks the next
 * question's level, Elo-style). Three formats rotate — definition→word,
 * word→definition, and fill-the-blank in a real sentence — distractors
 * share the part of speech and a similar length, and "I don't know"
 * counts as wrong so honest answers beat lucky guesses. The C2 band is
 * deliberately strict: studying slightly below your level beats being
 * dropped into words you don't know.
 */
const val PLACEMENT_QUESTIONS = 20
const val PLACEMENT_IDK = "__idk__"

fun levelForRating(rating: Double): String = when {
    rating < 1.75 -> "A1"
    rating < 2.75 -> "A2"
    rating < 3.75 -> "B1"
    rating < 4.75 -> "B2"
    rating < 5.60 -> "C1"
    else -> "C2"
}

data class PlacementQuestion(
    val word: Word,
    val kind: Int, // 0 definition→word, 1 word→definition, 2 cloze
    val prompt: String,
    val options: List<String>,
    val answer: String
)

fun buildPlacementQuestion(
    levelIndex: Int,
    kind: Int,
    used: Set<String>
): PlacementQuestion? {
    val lv = Words.levels[levelIndex.coerceIn(0, Words.levels.lastIndex)]
    val pool = Words.ofLevel(lv).filter {
        it.word !in used && !it.def.lowercase().contains(it.word.lowercase())
    }
    if (pool.isEmpty()) return null
    val w = pool.random()
    // Plausible distractors: same part of speech first, similar length,
    // so the answer can't be found by elimination alone.
    val distractors = pool
        .filter { it.word != w.word }
        .sortedWith(
            compareByDescending<Word> { it.pos == w.pos }
                .thenBy { abs(it.word.length - w.word.length) }
        )
        .take(24).shuffled().take(3)
    if (distractors.size < 3) return null
    return when (kind % 3) {
        1 -> PlacementQuestion(
            w, 1, w.word,
            (distractors.map { it.def } + w.def).shuffled(), w.def
        )
        2 -> {
            val sentence = w.ex.firstOrNull {
                Regex("\\b${Regex.escape(w.word)}\\b", RegexOption.IGNORE_CASE)
                    .containsMatchIn(it)
            }
            if (sentence == null) {
                PlacementQuestion(
                    w, 0, w.def,
                    (distractors.map { it.word } + w.word).shuffled(), w.word
                )
            } else {
                val blanked = Regex(
                    "\\b${Regex.escape(w.word)}\\b", RegexOption.IGNORE_CASE
                ).replace(sentence, "______")
                PlacementQuestion(
                    w, 2, blanked,
                    (distractors.map { it.word } + w.word).shuffled(), w.word
                )
            }
        }
        else -> PlacementQuestion(
            w, 0, w.def,
            (distractors.map { it.word } + w.word).shuffled(), w.word
        )
    }
}

/**
 * Returns a function that requests POST_NOTIFICATIONS when needed
 * (Android 13+) and reports whether notifications may be posted.
 */
@Composable
fun rememberNotificationPermission(onResult: (Boolean) -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> onResult(granted) }
    return {
        when {
            Build.VERSION.SDK_INT < 33 -> onResult(true)
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED -> onResult(true)
            else -> launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

@Composable
private fun OptionCard(
    title: String,
    desc: String,
    icon: String?,
    selected: Boolean,
    badgeLevel: String? = null,
    onClick: () -> Unit
) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(p.card)
            .border(
                if (selected) 2.dp else 1.dp,
                if (selected) p.ink else p.border,
                RoundedCornerShape(8.dp)
            )
            .clickable { onClick() }
            .padding(17.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (badgeLevel != null) {
            LevelBadge(badgeLevel)
            Spacer(Modifier.width(13.dp))
        } else if (icon != null) {
            Box(
                Modifier.size(42.dp).clip(RoundedCornerShape(6.dp))
                    .background(if (selected) Yellow else Color.Transparent)
                    .border(
                        1.5.dp, if (selected) Yellow else p.border,
                        RoundedCornerShape(6.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                LqIcon(icon, if (selected) Color(0xFF16150F) else p.muted, 21.dp)
            }
            Spacer(Modifier.width(13.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = p.text, fontSize = 16.5.sp, fontWeight = FontWeight.ExtraBold)
            if (desc.isNotEmpty()) {
                Spacer(Modifier.height(3.dp))
                Text(desc, color = p.muted, fontSize = 13.5.sp, lineHeight = 19.sp)
            }
        }
        if (selected) {
            Spacer(Modifier.width(10.dp))
            LqIcon("check", p.accent, 20.dp)
        }
    }
}

/**
 * Standalone adaptive placement test (20 questions). Used inside
 * onboarding and for retakes from Settings. Reports the estimated
 * level, raw score and question count.
 */
@Composable
fun PlacementTest(
    onComplete: (level: String, score: Int, total: Int) -> Unit,
    onCancel: () -> Unit
) {
    val p = LocalPalette.current
    var idx by remember { mutableIntStateOf(0) }
    var picked by remember { mutableStateOf<String?>(null) }
    var score by remember { mutableIntStateOf(0) }
    // Ability rating on the 1..6 (A1..C2) scale; starts at B1.
    var rating by remember { mutableDoubleStateOf(3.0) }
    val used = remember { mutableSetOf<String>() }
    var q by remember {
        mutableStateOf(buildPlacementQuestion(2, 0, used))
    }
    val scrollState = rememberScrollState()
    // Each new question starts at the top.
    LaunchedEffect(idx) { scrollState.scrollTo(0) }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Eyebrow("target", "PLACEMENT TEST")
            Box(
                Modifier.size(38.dp).clip(RoundedCornerShape(4.dp))
                    .background(p.card).border(1.dp, p.border, RoundedCornerShape(4.dp))
                    .clickable { onCancel() },
                contentAlignment = Alignment.Center
            ) { LqIcon("x", p.text, 18.dp) }
        }
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                LqProgress(
                    idx.toFloat() / PLACEMENT_QUESTIONS,
                    p.accent, p.border
                )
            }
            Spacer(Modifier.width(13.dp))
            Text(
                "Q ${idx + 1} / $PLACEMENT_QUESTIONS",
                color = p.muted, fontFamily = Mono,
                fontSize = 12.5.sp, fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(22.dp))

        val question = q
        if (question == null) {
            Text(
                "No questions available.",
                color = p.muted, fontSize = 16.sp
            )
            return@Column
        }

        // Scrollable question area: on small screens (or with a
        // long prompt / definition options) the content scrolls
        // while the Next button below stays pinned and visible.
        Column(
            Modifier.weight(1f).verticalScroll(scrollState)
        ) {
            Text(
                when (question.kind) {
                    1 -> "What does this word mean?"
                    2 -> "Which word completes the sentence?"
                    else -> "Which word means…"
                },
                color = p.muted, fontFamily = Mono, fontSize = 12.sp,
                fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp
            )
            Spacer(Modifier.height(12.dp))
            CardBox(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(22.dp)) {
                    Text(
                        question.prompt, color = p.text, fontSize = 21.sp,
                        lineHeight = 30.sp, fontWeight = FontWeight.Bold
                    )
                    if (question.kind != 1) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            question.word.pos, color = p.muted, fontSize = 14.sp,
                            fontStyle = androidx.compose.ui.text.font.FontStyle.Italic
                        )
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                question.options.forEach { option ->
                    OptionCard(
                        title = option, desc = "", icon = null,
                        selected = picked == option
                    ) { picked = option }
                }
                OptionCard(
                    title = "I don't know", desc = "", icon = null,
                    selected = picked == PLACEMENT_IDK
                ) { picked = PLACEMENT_IDK }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "Questions adapt to your answers. \"I don't know\" is an " +
                    "honest answer — it makes your level more accurate.",
                color = p.muted, fontSize = 13.sp, lineHeight = 18.sp
            )
            Spacer(Modifier.height(12.dp))
        }
        Spacer(Modifier.height(14.dp))
        LqButton(
            if (idx == PLACEMENT_QUESTIONS - 1) "See my level" else "Next",
            BtnKind.Primary, icon = "arrow",
            modifier = Modifier.fillMaxWidth()
        ) {
            val choice = picked ?: return@LqButton
            val correct = choice == question.answer
            val newScore = score + if (correct) 1 else 0
            score = newScore
            picked = null
            used.add(question.word.word)
            // Elo-style update: beating a hard question moves the
            // rating more than beating an easy one, and the step
            // shrinks as the estimate settles.
            val difficulty = Words.levels.indexOf(question.word.level) + 1.0
            val expected = 1.0 / (1.0 + exp(-(rating - difficulty)))
            val step = 0.9 - 0.5 * idx / (PLACEMENT_QUESTIONS - 1)
            rating += step * ((if (correct) 1.0 else 0.0) - expected)
            if (idx == PLACEMENT_QUESTIONS - 1) {
                onComplete(levelForRating(rating), newScore, PLACEMENT_QUESTIONS)
            } else {
                idx++
                val nextLevel = (rating.roundToInt() - 1).coerceIn(0, 5)
                q = buildPlacementQuestion(nextLevel, idx, used)
                    ?: buildPlacementQuestion(2, idx, used)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnboardingScreen(store: Store, onDone: () -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    var step by remember { mutableStateOf("welcome") }
    var selectedLevel by remember {
        mutableStateOf(store.userLevel.ifEmpty { "" })
    }
    var estimatedLevel by remember { mutableStateOf("") }
    var testScore by remember { mutableIntStateOf(0) }
    var testTotal by remember { mutableIntStateOf(PLACEMENT_QUESTIONS) }
    var goal by remember {
        mutableStateOf(store.userGoal.ifEmpty { "Everyday life" })
    }
    var dailyMinutes by remember {
        mutableIntStateOf(
            DAILY_TIME_OPTIONS.firstOrNull { it.second == store.goal }?.first ?: 10
        )
    }
    var reminderOn by remember { mutableStateOf(store.reminderEnabled) }
    var reminderHour by remember { mutableIntStateOf(store.reminderHour) }
    var reminderMinute by remember { mutableIntStateOf(store.reminderMinute) }
    var permissionDenied by remember { mutableStateOf(false) }

    val requestPermission = rememberNotificationPermission { granted ->
        permissionDenied = !granted
    }

    fun finish() {
        store.userLevel = selectedLevel.ifEmpty { "A1" }
        store.userGoal = goal
        store.goal = DAILY_TIME_OPTIONS.firstOrNull { it.first == dailyMinutes }?.second ?: 20
        store.reminderEnabled = reminderOn
        store.reminderHour = reminderHour
        store.reminderMinute = reminderMinute
        store.onboarded = true
        store.touch()
        Reminders.schedule(context, reminderOn, reminderHour, reminderMinute)
        onDone()
    }

    fun skip() {
        if (store.userLevel.isEmpty()) store.userLevel = "A1"
        if (store.userGoal.isEmpty()) store.userGoal = "Everyday life"
        store.onboarded = true
        store.touch()
        Reminders.schedule(
            context, store.reminderEnabled, store.reminderHour, store.reminderMinute
        )
        onDone()
    }

    val stepIndex = when (step) {
        "welcome" -> 0
        "level", "test", "result" -> 1
        "personalize" -> 2
        "reminder" -> 3
        else -> 4
    }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 20.dp)
    ) {
        if (step != "test") {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (step == "welcome") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LogoBars()
                        Spacer(Modifier.width(11.dp))
                        Text(
                            "LEXIBEACON", color = p.text, fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold, letterSpacing = 0.2.sp
                        )
                    }
                } else {
                    Box(
                        Modifier.size(38.dp).clip(RoundedCornerShape(4.dp))
                            .background(p.card)
                            .border(1.dp, p.border, RoundedCornerShape(4.dp))
                            .clickable {
                                step = when (step) {
                                    "level" -> "welcome"
                                    "result" -> "level"
                                    "personalize" -> "level"
                                    "reminder" -> "personalize"
                                    else -> "reminder"
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) { LqIcon("back", p.text, 18.dp) }
                }
                Box(
                    Modifier.clip(RoundedCornerShape(4.dp))
                        .clickable { skip() }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Text(
                        "SKIP", color = p.muted, fontFamily = Mono,
                        fontSize = 12.5.sp, fontWeight = FontWeight.Bold,
                        letterSpacing = 1.4.sp
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            LqProgress((stepIndex + 1) / 5f, p.accent, p.border)
            Spacer(Modifier.height(24.dp))
        }

        Box(Modifier.weight(1f)) {
            when (step) {
                "welcome" -> Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                ) {
                    Eyebrow("scan", "ENGLISH VOCABULARY, MADE MEMORABLE")
                    Spacer(Modifier.height(16.dp))
                    DisplayTitle("Words in.", "Fluency out.")
                    Spacer(Modifier.height(18.dp))
                    Text(
                        "Tell us where you are and where you're headed. " +
                            "LexiBeacon will bring the right words to your feed, " +
                            "your study queue, and your quizzes.",
                        color = p.muted, fontSize = 17.sp, lineHeight = 26.sp
                    )
                    Spacer(Modifier.height(26.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                        OptionCard(
                            "18,000 course words", "CEFR levels A1 to C2, flashcards with spaced repetition",
                            "layers", selected = false
                        ) {}
                        OptionCard(
                            "100,000-word dictionary", "Search any word, hear it, add it to study",
                            "dict", selected = false
                        ) {}
                        OptionCard(
                            "Daily reminders", "A gentle nudge at the time you choose",
                            "bell", selected = false
                        ) {}
                    }
                }

                "level" -> Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                ) {
                    Eyebrow("target", "YOUR LEVEL")
                    Spacer(Modifier.height(16.dp))
                    DisplayTitle("What's your", "level?", small = true)
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "Pick the level that sounds like you, or take the " +
                            "3-minute adaptive placement test and we'll estimate it.",
                        color = p.muted, fontSize = 16.sp, lineHeight = 24.sp
                    )
                    Spacer(Modifier.height(22.dp))
                    LqButton(
                        "Take a quick placement test", BtnKind.Ink,
                        icon = "target", modifier = Modifier.fillMaxWidth()
                    ) { step = "test" }
                    Spacer(Modifier.height(18.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                        Words.levels.forEach { lv ->
                            OptionCard(
                                title = "$lv · ${Words.levelNames[lv]}",
                                desc = LEVEL_DESCRIPTIONS[lv] ?: "",
                                icon = null,
                                selected = selectedLevel == lv,
                                badgeLevel = lv
                            ) { selectedLevel = lv }
                        }
                    }
                }

                "test" -> PlacementTest(
                    onComplete = { level, score, total ->
                        estimatedLevel = level
                        testScore = score
                        testTotal = total
                        step = "result"
                    },
                    onCancel = { step = "level" }
                )

                "result" -> Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                ) {
                    Eyebrow("award", "PLACEMENT RESULT")
                    Spacer(Modifier.height(16.dp))
                    DisplayTitle("You look like", "$estimatedLevel.", small = true)
                    Spacer(Modifier.height(18.dp))
                    CardBox(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(22.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                LevelBadge(estimatedLevel)
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    Words.levelNames[estimatedLevel] ?: estimatedLevel,
                                    color = p.text, fontSize = 20.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                LEVEL_DESCRIPTIONS[estimatedLevel] ?: "",
                                color = p.muted, fontSize = 15.5.sp, lineHeight = 23.sp
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                "SCORE $testScore / $testTotal",
                                color = p.accent, fontFamily = Mono, fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        "Your study feed, quizzes, and word of the day will " +
                            "start from $estimatedLevel. You can change it any " +
                            "time in Settings.",
                        color = p.muted, fontSize = 15.5.sp, lineHeight = 24.sp
                    )
                }

                "personalize" -> Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                ) {
                    Eyebrow("wand", "PERSONALIZE")
                    Spacer(Modifier.height(16.dp))
                    DisplayTitle("Make it", "yours.", small = true)
                    Spacer(Modifier.height(22.dp))
                    Text(
                        "WHAT'S YOUR MAIN GOAL?",
                        color = p.muted, fontFamily = Mono, fontSize = 12.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                        GOAL_OPTIONS.forEach { (name, icon, desc) ->
                            OptionCard(name, desc, icon, selected = goal == name) {
                                goal = name
                            }
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                    Text(
                        "HOW MUCH TIME A DAY?",
                        color = p.muted, fontFamily = Mono, fontSize = 12.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        DAILY_TIME_OPTIONS.forEach { (minutes, words) ->
                            Box(Modifier.weight(1f)) {
                                OptionCard(
                                    "$minutes min", "$words words",
                                    icon = null,
                                    selected = dailyMinutes == minutes
                                ) { dailyMinutes = minutes }
                            }
                        }
                    }
                }

                "reminder" -> Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                ) {
                    Eyebrow("bell", "DAILY REMINDER")
                    Spacer(Modifier.height(16.dp))
                    DisplayTitle("Never miss", "a day.", small = true)
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "One notification a day, at the time you pick, " +
                            "when words are waiting for review.",
                        color = p.muted, fontSize = 16.sp, lineHeight = 24.sp
                    )
                    Spacer(Modifier.height(22.dp))
                    CardBox(Modifier.fillMaxWidth()) {
                        Row(
                            Modifier.padding(20.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LqIcon("bell", p.accent, 22.dp)
                            Spacer(Modifier.width(13.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "Daily reminder", color = p.text,
                                    fontSize = 16.5.sp, fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    if (reminderOn)
                                        "Every day at ${formatReminderTime(reminderHour, reminderMinute)}"
                                    else "Off",
                                    color = p.muted, fontSize = 13.5.sp
                                )
                            }
                            LqToggle(reminderOn) { on ->
                                reminderOn = on
                                if (on) requestPermission()
                            }
                        }
                    }
                    if (reminderOn) {
                        Spacer(Modifier.height(18.dp))
                        val timeState = rememberTimePickerState(
                            initialHour = reminderHour,
                            initialMinute = reminderMinute,
                            is24Hour = false
                        )
                        LaunchedEffect(timeState.hour, timeState.minute) {
                            reminderHour = timeState.hour
                            reminderMinute = timeState.minute
                        }
                        Box(
                            Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) { TimePicker(state = timeState) }
                        if (permissionDenied) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "Notifications are off for LexiBeacon, so the " +
                                    "reminder can't appear yet. Allow notifications " +
                                    "in your phone Settings to switch it on — " +
                                    "your chosen time is saved either way.",
                                color = p.warn, fontSize = 14.sp, lineHeight = 21.sp
                            )
                        }
                    }
                }

                else -> Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                ) {
                    Eyebrow("check", "ALL SET")
                    Spacer(Modifier.height(16.dp))
                    DisplayTitle("Your quest", "starts now.", small = true)
                    Spacer(Modifier.height(22.dp))
                    CardBox(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(22.dp)) {
                            SummaryRow("Level", "$selectedLevel · ${Words.levelNames[selectedLevel] ?: ""}")
                            SummaryDivider()
                            SummaryRow("Goal", goal)
                            SummaryDivider()
                            SummaryRow(
                                "Daily target",
                                "$dailyMinutes min · " +
                                    "${DAILY_TIME_OPTIONS.firstOrNull { it.first == dailyMinutes }?.second ?: 20} words"
                            )
                            SummaryDivider()
                            SummaryRow(
                                "Reminder",
                                if (reminderOn)
                                    "Daily at ${formatReminderTime(reminderHour, reminderMinute)}"
                                else "Off"
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        "Study, quizzes, and your home feed now start from " +
                            "$selectedLevel. Change anything later in Settings " +
                            "(Stats tab).",
                        color = p.muted, fontSize = 15.5.sp, lineHeight = 24.sp
                    )
                }
            }
        }

        if (step != "test") {
            Spacer(Modifier.height(18.dp))
            when (step) {
                "welcome" -> LqButton(
                    "Get started", BtnKind.Primary, icon = "arrow",
                    modifier = Modifier.fillMaxWidth()
                ) { step = "level" }
                "level" -> LqButton(
                    "Continue", BtnKind.Primary, icon = "arrow",
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (selectedLevel.isEmpty()) {
                        store.toast = "Pick a level, or take the placement test"
                    } else step = "personalize"
                }
                "result" -> Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                    LqButton(
                        "Start at $estimatedLevel", BtnKind.Primary, icon = "arrow",
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        selectedLevel = estimatedLevel
                        step = "personalize"
                    }
                    LqButton(
                        "Pick a different level", BtnKind.Ghost,
                        modifier = Modifier.fillMaxWidth()
                    ) { step = "level" }
                }
                "personalize" -> LqButton(
                    "Continue", BtnKind.Primary, icon = "arrow",
                    modifier = Modifier.fillMaxWidth()
                ) { step = "reminder" }
                "reminder" -> LqButton(
                    "Continue", BtnKind.Primary, icon = "arrow",
                    modifier = Modifier.fillMaxWidth()
                ) { step = "summary" }
                else -> LqButton(
                    "Start learning", BtnKind.Primary, icon = "rocket",
                    modifier = Modifier.fillMaxWidth()
                ) { finish() }
            }
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().padding(vertical = 11.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label.uppercase(), color = p.muted, fontFamily = Mono,
            fontSize = 11.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp
        )
        Text(value, color = p.text, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SummaryDivider() {
    val p = LocalPalette.current
    Box(Modifier.fillMaxWidth().height(1.dp).background(p.border))
}
