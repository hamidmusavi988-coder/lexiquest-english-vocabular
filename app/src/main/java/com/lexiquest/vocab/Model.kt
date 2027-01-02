package com.lexiquest.vocab

import android.content.Context
import android.util.JsonReader
import android.util.JsonToken
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.max

/* ───────────────────────── Vocabulary data ───────────────────────── */

data class Word(
    val word: String,
    val level: String,
    val pos: String,
    val ipa: String,
    val def: String,
    val syn: List<String>,
    val ex: List<String>,
    val emoji: String,
    val cat: String
)

object Words {
    var all: List<Word> = emptyList()
        private set
    val byWord: MutableMap<String, Word> = mutableMapOf()
    val levels = listOf("A1", "A2", "B1", "B2", "C1", "C2")
    val levelNames = mapOf(
        "A1" to "Beginner", "A2" to "Elementary", "B1" to "Intermediate",
        "B2" to "Upper-Intermediate", "C1" to "Advanced", "C2" to "Proficient"
    )

    /**
     * Streaming parse of assets/words.json (18,000 entries). JsonReader is
     * several times faster than building a JSONObject tree for a file this
     * size; call from a background thread regardless. Falls back to the
     * org.json parse if the streamed shape ever surprises us.
     */
    fun load(context: Context) {
        if (all.isNotEmpty()) return
        val streamed = runCatching { loadStreaming(context) }.getOrNull()
        if (streamed != null && streamed.size >= 1000) {
            all = streamed
            return
        }
        byWord.clear()
        val text = context.assets.open("words.json").bufferedReader(Charsets.UTF_8).readText()
        val root = JSONObject(text)
        val out = ArrayList<Word>(18000)
        for (lv in levels) {
            val arr = root.optJSONArray(lv) ?: JSONArray()
            for (i in 0 until arr.length()) {
                val e = arr.getJSONArray(i)
                val syn = e.optString(4).split(",").map { it.trim() }.filter { it.isNotEmpty() }
                val w = Word(
                    word = e.getString(0), level = lv, pos = e.getString(1),
                    ipa = e.getString(2), def = e.getString(3), syn = syn,
                    ex = listOf(e.getString(5), e.getString(6)),
                    emoji = e.getString(7), cat = e.getString(8)
                )
                out.add(w)
                byWord[w.word] = w
            }
        }
        all = out
    }

    private fun loadStreaming(context: Context): List<Word> {
        val out = ArrayList<Word>(18000)
        context.assets.open("words.json").bufferedReader(Charsets.UTF_8).use { reader ->
            val json = JsonReader(reader)
            json.beginObject()
            while (json.hasNext()) {
                val level = json.nextName()
                json.beginArray()
                while (json.hasNext()) {
                    json.beginArray()
                    val f = ArrayList<String>(9)
                    while (json.hasNext()) {
                        if (json.peek() == JsonToken.NULL) {
                            json.nextNull(); f.add("")
                        } else {
                            f.add(json.nextString())
                        }
                    }
                    json.endArray()
                    while (f.size < 9) f.add("")
                    val w = Word(
                        word = f[0], level = level, pos = f[1], ipa = f[2],
                        def = f[3],
                        syn = f[4].split(",").map { it.trim() }.filter { it.isNotEmpty() },
                        ex = listOf(f[5], f[6]), emoji = f[7], cat = f[8]
                    )
                    out.add(w)
                    byWord[w.word] = w
                }
                json.endArray()
            }
            json.endObject()
        }
        return out
    }

    fun ofLevel(level: String): List<Word> = all.filter { it.level == level }
}

/* ───────────────── Dictionary-only entries (WordNet) ───────────────── */

/**
 * One dictionary-only entry: searchable in the Dictionary tab but not part
 * of the 18,000-word CEFR course unless the user adds it to study.
 * [lower] and [blob] are precomputed at parse time (background thread) so
 * per-keystroke filtering never re-lowercases 82,000 entries.
 */
data class DictEntry(
    val word: String,
    val pos: String,
    val ipa: String,
    val def: String,
    val syn: List<String>,
    val ex: String
) {
    val lower: String = word.lowercase()
    val blob: String = (def + " " + syn.joinToString(" ")).lowercase()

    /** Course-style Word used when this entry joins the study queue. */
    fun toWord(): Word = Word(
        word = word, level = "DICT", pos = pos, ipa = ipa, def = def, syn = syn,
        ex = listOf(
            ex.ifBlank { "Look up \u201C$word\u201D in the dictionary and say it out loud." }
        ),
        emoji = "\uD83D\uDCD6", cat = "Dictionary"
    )
}

/**
 * Lazily loaded dictionary dataset (assets/dictionary.json, 82,000 entries).
 * [load] blocks, so call it from a background dispatcher; results are cached
 * in memory for the rest of the process.
 */
object DictionaryData {
    @Volatile
    var entries: List<DictEntry> = emptyList()
        private set
    val byWord: MutableMap<String, DictEntry> = mutableMapOf()
    val loaded: Boolean get() = entries.isNotEmpty()

    @Synchronized
    fun load(context: Context): List<DictEntry> {
        if (entries.isNotEmpty()) return entries
        val text = context.assets.open("dictionary.json")
            .bufferedReader(Charsets.UTF_8).readText()
        val arr = JSONArray(text)
        val out = ArrayList<DictEntry>(arr.length())
        for (i in 0 until arr.length()) {
            val e = arr.getJSONArray(i)
            val entry = DictEntry(
                word = e.getString(0), pos = e.getString(1),
                ipa = e.optString(2), def = e.getString(3),
                syn = e.optString(4).split(",").map { it.trim() }
                    .filter { it.isNotEmpty() },
                ex = e.optString(5)
            )
            out.add(entry)
            byWord[entry.lower] = entry
        }
        out.sortBy { it.lower }
        entries = out
        return out
    }
}

/* ───────────────────────── Ranks & achievements ───────────────────────── */

val RANKS = listOf(
    0 to "Word Explorer", 200 to "Vocabulary Scout", 600 to "Word Warrior",
    1500 to "Lexicon Knight", 3500 to "Language Wizard", 7000 to "Word Master",
    12000 to "Lexical Legend", 20000 to "Grand Leximancer"
)

data class Achievement(
    val id: String, val icon: String, val title: String, val desc: String,
    val test: (Store) -> Boolean
)

val ACHIEVEMENTS = listOf(
    Achievement("first", "footprints", "First Steps", "Review your first word") { it.totalReviews >= 1 },
    Achievement("fifty", "book", "Bookworm", "Review 50 words") { it.totalReviews >= 50 },
    Achievement("fivehundred", "owl", "Night Owl", "Review 500 words") { it.totalReviews >= 500 },
    Achievement("master10", "sprout", "Sprout", "Master 10 words") { it.counts().mastered >= 10 },
    Achievement("master100", "tree", "Word Tree", "Master 100 words") { it.counts().mastered >= 100 },
    Achievement("master500", "mountain", "Summit", "Master 500 words") { it.counts().mastered >= 500 },
    Achievement("streak3", "flame", "On Fire", "3-day streak") { it.streakCount >= 3 },
    Achievement("streak7", "comet", "Comet", "7-day streak") { it.streakCount >= 7 },
    Achievement("quiz10", "zap", "Quiz Whiz", "Answer 10 quiz questions") { it.quizAnswered >= 10 },
    Achievement("perfect", "star", "Perfectionist", "Score 100% on a quiz") { it.bestQuiz >= 100 },
    Achievement("fav10", "heart", "Collector", "Favorite 10 words") { it.counts().favorites >= 10 },
    Achievement("allLevels", "globe", "Globetrotter", "Study every level") { s ->
        Words.levels.all { lv -> Words.ofLevel(lv).any { s.prog(it) != null } }
    },
    Achievement("streak14", "shield", "Two-Week Guardian", "14-day streak") { it.streakCount >= 14 },
    Achievement("reviews1000", "crown", "Thousand Words", "Review 1,000 words") { it.totalReviews >= 1000 },
    Achievement("quiz100", "target", "Sharpshooter", "Answer 100 quiz questions") { it.quizAnswered >= 100 },
    Achievement("challenge1", "flag", "Challenge Accepted", "Complete a daily challenge") { it.challengesCompleted >= 1 }
)

/* ───────────────────────── Progress store ───────────────────────── */

data class Prog(
    var status: String = "learning",   // learning | mastered
    var due: Long = 0L,
    var interval: Int = 0,
    var reps: Int = 0,
    var fav: Boolean = false,
    var last: Long = 0L
)

data class Counts(
    val total: Int, val newCount: Int, val learning: Int,
    val mastered: Int, val due: Int, val favorites: Int
)

private fun dayString(offsetDays: Int = 0): String {
    val cal = Calendar.getInstance()
    cal.add(Calendar.DAY_OF_YEAR, offsetDays)
    return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
}

class Store(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Bumped on every mutation so Compose re-reads state. */
    var version by mutableIntStateOf(0)
        private set

    var xp = 0
    val progress = mutableMapOf<String, Prog>()

    /** Dictionary-only words the user added to study/favorites, by word. */
    val customWords = mutableMapOf<String, Word>()
    var streakCount = 0
    var streakLast = ""
    var todayDate = dayString()
    var todayReviews = 0
    val history = mutableMapOf<String, Int>()
    val achievements = mutableSetOf<String>()
    var theme = "light"
    var accent = "indigo"
    var goal = 20
    var quizAnswered = 0
    var quizCorrect = 0
    var bestQuiz = 0
    var bestSpeed = 0
    var totalReviews = 0
    var migrated = false

    /* ── onboarding & personalization ── */
    var onboarded = false
    var userLevel = ""          // "" until onboarding/placement sets A1..C2
    var userGoal = ""           // Travel | Work | School & exams | Everyday life
    var reminderEnabled = false
    var reminderHour = 19
    var reminderMinute = 0
    var translateLang = ""   // ML Kit language code for meaning translation
    var challengeClaimedDate = ""  // last day the daily-challenge XP was claimed
    var challengesCompleted = 0

    /* ── ads ── */
    /** False until the first study/quiz break completes; no interstitial before that. */
    var firstBreakDone = false
    var rewardedDate = ""
    var rewardedToday = 0

    /* ── hearts (Duolingo-style practice energy) ── */
    var hearts = MAX_HEARTS
    var heartsUpdatedAt = 0L   // when the current refill timer started

    /** Transient UI signals */
    var toast by androidx.compose.runtime.mutableStateOf<String?>(null)
    var confettiTick by mutableIntStateOf(0)

    val isFresh: Boolean get() = prefs.getString(KEY, null) == null

    init {
        prefs.getString(KEY, null)?.let { runCatching { loadFromJson(it) } }
        rolloverDay()
    }

    private fun rolloverDay() {
        val today = dayString()
        if (todayDate != today) {
            todayDate = today
            todayReviews = 0
        }
        if (streakLast != today && streakLast != dayString(-1)) {
            if (streakLast.isNotEmpty()) streakCount = 0
        }
    }

    fun loadFromJson(json: String) {
        val o = JSONObject(json)
        xp = o.optInt("xp", 0)
        totalReviews = o.optInt("totalReviews", 0)
        theme = o.optString("theme", "light")
        accent = o.optString("accent", "indigo")
        goal = o.optInt("goal", 20)
        quizAnswered = o.optInt("quizAnswered", 0)
        quizCorrect = o.optInt("quizCorrect", 0)
        bestQuiz = o.optInt("bestQuiz", 0)
        bestSpeed = o.optInt("bestSpeed", 0)
        migrated = o.optBoolean("migrated", false)
        onboarded = o.optBoolean("onboarded", false)
        userLevel = o.optString("userLevel", "")
        userGoal = o.optString("userGoal", "")
        reminderEnabled = o.optBoolean("reminderEnabled", false)
        reminderHour = o.optInt("reminderHour", 19).coerceIn(0, 23)
        reminderMinute = o.optInt("reminderMinute", 0).coerceIn(0, 59)
        translateLang = o.optString("translateLang", "")
        challengeClaimedDate = o.optString("challengeClaimedDate", "")
        challengesCompleted = o.optInt("challengesCompleted", 0).coerceAtLeast(0)
        firstBreakDone = o.optBoolean("firstBreakDone", false)
        rewardedDate = o.optString("rewardedDate", "")
        rewardedToday = o.optInt("rewardedToday", 0).coerceAtLeast(0)
        hearts = o.optInt("hearts", MAX_HEARTS).coerceIn(0, MAX_HEARTS)
        heartsUpdatedAt = o.optLong("heartsUpdatedAt", 0L)
        o.optJSONObject("streak")?.let {
            streakCount = it.optInt("count", 0)
            streakLast = it.optString("last", "")
        }
        o.optJSONObject("today")?.let {
            todayDate = it.optString("date", dayString())
            todayReviews = it.optInt("reviews", 0)
        }
        o.optJSONObject("history")?.let { h ->
            for (k in h.keys()) history[k] = h.optInt(k, 0)
        }
        o.optJSONArray("achievements")?.let { a ->
            for (i in 0 until a.length()) achievements.add(a.optString(i))
        }
        progress.clear()
        o.optJSONObject("progress")?.let { p ->
            for (k in p.keys()) {
                val v = p.optJSONObject(k) ?: continue
                progress[k] = Prog(
                    status = v.optString("status", "learning"),
                    due = v.optLong("due", 0L),
                    interval = v.optInt("interval", 0),
                    reps = v.optInt("reps", 0),
                    fav = v.optBoolean("fav", false),
                    last = v.optLong("last", 0L)
                )
            }
        }
        customWords.clear()
        o.optJSONArray("custom")?.let { a ->
            for (i in 0 until a.length()) {
                val v = a.optJSONObject(i) ?: continue
                val w = Word(
                    word = v.optString("word"), level = "DICT",
                    pos = v.optString("pos"), ipa = v.optString("ipa"),
                    def = v.optString("def"),
                    syn = v.optJSONArray("syn")?.let { s ->
                        (0 until s.length()).map { s.optString(it) }
                    } ?: emptyList(),
                    ex = v.optJSONArray("ex")?.let { s ->
                        (0 until s.length()).map { s.optString(it) }
                    }?.ifEmpty { listOf("") } ?: listOf(""),
                    emoji = "\uD83D\uDCD6", cat = "Dictionary"
                )
                if (w.word.isNotEmpty()) customWords[w.word] = w
            }
        }
        rolloverDay()
    }

    private fun toJson(): String {
        val o = JSONObject()
        o.put("xp", xp)
        o.put("totalReviews", totalReviews)
        o.put("theme", theme)
        o.put("accent", accent)
        o.put("goal", goal)
        o.put("quizAnswered", quizAnswered)
        o.put("quizCorrect", quizCorrect)
        o.put("bestQuiz", bestQuiz)
        o.put("bestSpeed", bestSpeed)
        o.put("migrated", migrated)
        o.put("onboarded", onboarded)
        o.put("userLevel", userLevel)
        o.put("userGoal", userGoal)
        o.put("reminderEnabled", reminderEnabled)
        o.put("reminderHour", reminderHour)
        o.put("reminderMinute", reminderMinute)
        o.put("translateLang", translateLang)
        o.put("challengeClaimedDate", challengeClaimedDate)
        o.put("challengesCompleted", challengesCompleted)
        o.put("firstBreakDone", firstBreakDone)
        o.put("rewardedDate", rewardedDate)
        o.put("rewardedToday", rewardedToday)
        o.put("hearts", hearts)
        o.put("heartsUpdatedAt", heartsUpdatedAt)
        o.put("designV2", 1)
        o.put("streak", JSONObject().put("count", streakCount).put("last", streakLast))
        o.put("today", JSONObject().put("date", todayDate).put("reviews", todayReviews))
        val h = JSONObject()
        for ((k, v) in history) h.put(k, v)
        o.put("history", h)
        o.put("achievements", JSONArray(achievements.toList()))
        val p = JSONObject()
        for ((k, v) in progress) {
            p.put(
                k, JSONObject()
                    .put("status", v.status).put("due", v.due)
                    .put("interval", v.interval).put("reps", v.reps)
                    .put("fav", v.fav).put("last", v.last)
            )
        }
        o.put("progress", p)
        val custom = JSONArray()
        for ((_, w) in customWords) {
            custom.put(
                JSONObject()
                    .put("word", w.word).put("pos", w.pos).put("ipa", w.ipa)
                    .put("def", w.def)
                    .put("syn", JSONArray(w.syn))
                    .put("ex", JSONArray(w.ex))
            )
        }
        o.put("custom", custom)
        return o.toString()
    }

    fun save() {
        prefs.edit().putString(KEY, toJson()).apply()
    }

    fun touch() {
        save()
        version++
    }

    /* ── queries ── */
    fun prog(w: Word): Prog? = progress[w.word]
    fun status(w: Word): String = prog(w)?.status ?: "new"
    fun isDue(w: Word): Boolean {
        val p = prog(w) ?: return false
        return p.due <= System.currentTimeMillis()
    }

    fun counts(): Counts {
        var newC = 0; var learning = 0; var mastered = 0; var due = 0; var fav = 0
        val now = System.currentTimeMillis()
        for (w in Words.all + customWords.values) {
            val p = progress[w.word]
            if (p == null) newC++
            else {
                if (p.status == "mastered") mastered++ else learning++
                if (p.due <= now) due++
                if (p.fav) fav++
            }
        }
        return Counts(Words.all.size + customWords.size, newC, learning, mastered, due, fav)
    }

    fun levelCounts(level: String): Counts {
        var newC = 0; var learning = 0; var mastered = 0; var due = 0; var fav = 0
        val now = System.currentTimeMillis()
        val words = Words.ofLevel(level)
        for (w in words) {
            val p = progress[w.word]
            if (p == null) newC++
            else {
                if (p.status == "mastered") mastered++ else learning++
                if (p.due <= now) due++
                if (p.fav) fav++
            }
        }
        return Counts(words.size, newC, learning, mastered, due, fav)
    }

    fun rank(): Pair<String, Int?> {
        var current = RANKS[0]
        var next: Int? = null
        for (i in RANKS.indices) {
            if (xp >= RANKS[i].first) {
                current = RANKS[i]
                next = RANKS.getOrNull(i + 1)?.first
            }
        }
        return current.second to next
    }

    fun rankProgress(): Float {
        val (_, next) = rank()
        if (next == null) return 1f
        var floor = 0
        for ((need, _) in RANKS) if (xp >= need) floor = need
        return ((xp - floor).toFloat() / max(1, next - floor)).coerceIn(0f, 1f)
    }

    fun wordOfTheDay(): Word {
        val cal = Calendar.getInstance()
        val seed = cal.get(Calendar.YEAR) * 372 + cal.get(Calendar.DAY_OF_YEAR)
        // Personalized: draw from the user's level when one is set.
        val pool = if (userLevel in Words.levels) Words.ofLevel(userLevel) else Words.all
        return pool[seed % pool.size]
    }

    /** Recommended words for Home: due first, then new, from the user's level. */
    fun recommended(limit: Int = 4): List<Word> {
        val pool = if (userLevel in Words.levels) Words.ofLevel(userLevel) else Words.all
        val due = pool.filter { isDue(it) }
        val fresh = pool.filter { prog(it) == null }
        val learning = pool.filter {
            val p = prog(it)
            p != null && p.status != "mastered" && !isDue(it)
        }
        return (due + fresh + learning).distinctBy { it.word }.take(limit)
    }

    /* ── mutations ── */
    fun addXp(n: Int) {
        xp += n
    }

    /* ── rewarded ads (optional, Words tab) ── */
    private fun rollRewardedDay() {
        val today = dayString()
        if (rewardedDate != today) {
            rewardedDate = today
            rewardedToday = 0
        }
    }

    /** Rewarded ads still available today (daily cap [REWARDED_DAILY_CAP]). */
    fun rewardedLeft(): Int {
        rollRewardedDay()
        return (REWARDED_DAILY_CAP - rewardedToday).coerceAtLeast(0)
    }

    /**
     * Grant the rewarded-ad XP. Call ONLY from the ad reward callback
     * (user watched to completion). Returns false if the daily cap is hit.
     */
    fun grantRewardedXp(): Boolean {
        if (rewardedLeft() <= 0) return false
        rewardedToday++
        addXp(REWARDED_XP)
        checkAchievements()
        touch()
        return true
    }

    /** Hearts right now, applying time-based refill (+1 per [HEART_REFILL_MS]). */
    fun currentHearts(): Int {
        if (hearts >= MAX_HEARTS) return MAX_HEARTS
        if (heartsUpdatedAt <= 0L) { heartsUpdatedAt = System.currentTimeMillis(); return hearts }
        val gained = ((System.currentTimeMillis() - heartsUpdatedAt) / HEART_REFILL_MS).toInt()
        if (gained > 0) {
            hearts = (hearts + gained).coerceAtMost(MAX_HEARTS)
            heartsUpdatedAt = if (hearts >= MAX_HEARTS) 0L
                else heartsUpdatedAt + gained * HEART_REFILL_MS
            save()
        }
        return hearts
    }

    fun canPractice(): Boolean = currentHearts() > 0

    /** Milliseconds until the next heart refills (0 when full). */
    fun millisToNextHeart(): Long {
        if (currentHearts() >= MAX_HEARTS) return 0L
        return (heartsUpdatedAt + HEART_REFILL_MS - System.currentTimeMillis()).coerceAtLeast(0L)
    }

    /** Lose one heart (wrong quiz answer / "Again" in Study). */
    fun loseHeart() {
        if (currentHearts() <= 0) return
        if (hearts >= MAX_HEARTS) heartsUpdatedAt = System.currentTimeMillis()
        hearts--
    }

    /**
     * Refill all hearts from a rewarded ad. Call ONLY from the ad reward
     * callback. Shares the daily rewarded cap; also grants the +50 XP the
     * ad unit is configured for. Returns false if the cap is hit.
     */
    fun grantRewardedRefill(): Boolean {
        if (rewardedLeft() <= 0) return false
        rewardedToday++
        hearts = MAX_HEARTS
        heartsUpdatedAt = 0L
        addXp(REWARDED_XP)
        checkAchievements()
        touch()
        return true
    }

    /** Daily challenge: review [goal] words today, claim bonus XP once. */
    fun dailyChallengeDone(): Boolean {
        rolloverDay()
        return todayReviews >= goal
    }

    fun dailyChallengeClaimed(): Boolean {
        rolloverDay()
        return challengeClaimedDate == todayDate
    }

    /** Claim the daily-challenge bonus. Earned by reviewing, never by ads. */
    fun claimDailyChallenge(): Boolean {
        if (!dailyChallengeDone() || dailyChallengeClaimed()) return false
        challengeClaimedDate = todayDate
        challengesCompleted++
        addXp(DAILY_CHALLENGE_XP)
        checkAchievements()
        touch()
        return true
    }

    /** Mark today as an active day for the streak (study or quiz). */
    fun recordActivityDay() {
        rolloverDay()
        if (streakLast != todayDate) {
            streakCount = if (streakLast == dayString(-1)) streakCount + 1 else 1
            streakLast = todayDate
        }
    }

    fun recordReview() {
        rolloverDay()
        totalReviews++
        todayReviews++
        history[todayDate] = (history[todayDate] ?: 0) + 1
        recordActivityDay()
    }

    /** grade: again | hard | good | easy → XP gained */
    fun rate(w: Word, grade: String): Int {
        val now = System.currentTimeMillis()
        val day = 86_400_000L
        val p = progress.getOrPut(w.word) { Prog() }
        p.reps++
        p.last = now
        val gained = when (grade) {
            "again" -> { p.interval = 0; p.due = now + 10 * 60_000L; p.status = "learning"; loseHeart(); 2 }
            "hard" -> { p.interval = 1; p.due = now + day; p.status = "learning"; 6 }
            "good" -> {
                p.interval = 3; p.due = now + 3 * day
                if (p.reps >= 3) p.status = "mastered"
                10
            }
            else -> { // easy
                p.interval = 7; p.due = now + 7 * day; p.status = "mastered"; 12
            }
        }
        addXp(gained)
        recordReview()
        checkAchievements()
        touch()
        return gained
    }

    fun markQuizMiss(w: Word) {
        val p = progress.getOrPut(w.word) { Prog() }
        if (p.status != "mastered") p.status = "learning"
        p.due = System.currentTimeMillis() + 10 * 60_000L
        // Seen in a quiz: counts as reviewed for future quiz targeting.
        p.last = System.currentTimeMillis()
    }

    /** Add a word to the study queue: learning (unless mastered) and due now. */
    fun addToStudy(w: Word) {
        val p = progress.getOrPut(w.word) { Prog() }
        if (p.status != "mastered") p.status = "learning"
        p.due = System.currentTimeMillis()
        touch()
    }

    /**
     * Add a dictionary-only entry to study: its data is persisted as a custom
     * word (level "DICT") so Study can show it without the dictionary dataset.
     */
    fun addDictToStudy(entry: DictEntry): Word {
        val w = entry.toWord()
        customWords[w.word] = w
        val p = progress.getOrPut(w.word) { Prog() }
        if (p.status != "mastered") p.status = "learning"
        p.due = System.currentTimeMillis()
        touch()
        return w
    }

    /** Favorite toggle for a dictionary-only entry; persists it as custom. */
    fun toggleDictFav(entry: DictEntry): Boolean {
        val w = entry.toWord()
        if (w.word !in customWords) customWords[w.word] = w
        val p = progress.getOrPut(w.word) { Prog() }
        p.fav = !p.fav
        checkAchievements()
        touch()
        return p.fav
    }

    fun toggleFav(w: Word): Boolean {
        val p = progress.getOrPut(w.word) { Prog() }
        p.fav = !p.fav
        checkAchievements()
        touch()
        return p.fav
    }

    fun checkAchievements() {
        for (a in ACHIEVEMENTS) {
            if (a.id !in achievements && runCatching { a.test(this) }.getOrDefault(false)) {
                achievements.add(a.id)
                toast = "Achievement unlocked: ${a.title}"
                confettiTick++
            }
        }
    }

    fun resetAll() {
        val keepTheme = theme
        val keepAccent = accent
        val keepGoal = goal
        xp = 0; progress.clear(); customWords.clear(); streakCount = 0; streakLast = ""
        todayReviews = 0; history.clear(); achievements.clear()
        quizAnswered = 0; quizCorrect = 0; bestQuiz = 0; bestSpeed = 0
        totalReviews = 0
        challengeClaimedDate = ""; challengesCompleted = 0
        rewardedDate = ""; rewardedToday = 0
        hearts = MAX_HEARTS; heartsUpdatedAt = 0L
        theme = keepTheme; accent = keepAccent; goal = keepGoal
        touch()
    }

    companion object {
        const val PREFS = "lexiquest"
        const val KEY = "state-v1"
        const val REWARDED_XP = 50
        const val DAILY_CHALLENGE_XP = 25
        const val REWARDED_DAILY_CAP = 5
        const val MAX_HEARTS = 5
        const val HEART_REFILL_MS = 4 * 60 * 60 * 1000L  // +1 heart every 4 hours
    }
}
