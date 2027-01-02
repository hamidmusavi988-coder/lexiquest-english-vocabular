package com.lexiquest.vocab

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
fun StatsScreen(store: Store, onRetakePlacement: () -> Unit = {}) {
    val p = LocalPalette.current
    @Suppress("UNUSED_EXPRESSION") store.version
    val counts = store.counts()
    val accuracy = if (store.quizAnswered == 0) 0
    else store.quizCorrect * 100 / store.quizAnswered
    var resetArmed by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    var reminderPermissionDenied by remember { mutableStateOf(false) }
    val requestReminderPermission = rememberNotificationPermission { granted ->
        reminderPermissionDenied = !granted
    }
    fun applyReminder() {
        Reminders.schedule(
            context, store.reminderEnabled, store.reminderHour, store.reminderMinute
        )
    }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 24.dp)
    ) {
        Eyebrow("chart", "YOUR PROGRESS")
        Spacer(Modifier.height(16.dp))
        DisplayTitle("Numbers don't", "lie.", small = true)
        Spacer(Modifier.height(22.dp))

        val cards = listOf(
            Triple("star", "${store.xp}", "XP · ${store.rank().first}"),
            Triple("flame", "${store.streakCount}", "Day streak"),
            Triple("check", "${counts.mastered}", "Words mastered"),
            Triple("clock", "${counts.learning}", "Learning · ${counts.due} due"),
            Triple("layers", "${store.totalReviews}", "Total reviews"),
            Triple("zap", "$accuracy%", "Quiz accuracy")
        )
        Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
            cards.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                    pair.forEach { (icon, number, label) ->
                        CardBox(Modifier.weight(1f)) {
                            Column(Modifier.padding(19.dp)) {
                                LqIcon(icon, p.accent, 21.dp)
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    number, color = p.text, fontSize = 30.sp, lineHeight = 33.sp,
                                    fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.8).sp
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    label.uppercase(), color = p.muted, fontFamily = Mono,
                                    fontSize = 10.5.sp, fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.1.sp, lineHeight = 16.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        /* Learning insights derived from real progress records. */
        CardBox(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp)) {
                Text(
                    "LEARNING INSIGHTS", color = p.accent, fontFamily = Mono,
                    fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp
                )
                Spacer(Modifier.height(12.dp))
                val reviewedWords = counts.mastered + counts.learning
                val masteryPct = if (reviewedWords == 0) 0
                    else counts.mastered * 100 / reviewedWords
                val strongest = Words.levels.maxByOrNull { store.levelCounts(it).mastered }
                val nextAchievement = ACHIEVEMENTS.firstOrNull { it.id !in store.achievements }
                InsightRow(
                    "Mastery rate",
                    if (reviewedWords == 0) "Review a word to begin"
                    else "$masteryPct% of $reviewedWords studied words mastered"
                )
                InsightRow(
                    "Strongest level",
                    if (strongest == null || store.levelCounts(strongest).mastered == 0)
                        "No mastered words yet"
                    else "$strongest · ${store.levelCounts(strongest).mastered} mastered"
                )
                InsightRow(
                    "Daily challenges",
                    "${store.challengesCompleted} completed" +
                        if (store.dailyChallengeClaimed()) " · today's claimed"
                        else if (store.dailyChallengeDone()) " · today's bonus waiting on Home"
                        else " · ${store.todayReviews}/${store.goal} reviews today"
                )
                InsightRow(
                    "Next achievement",
                    nextAchievement?.let { "${it.title} — ${it.desc}" }
                        ?: "Every achievement unlocked"
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        CardBox(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(15.dp)) {
                Words.levels.forEach { lv ->
                    val lc = store.levelCounts(lv)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            lv, color = LevelColors[lv] ?: p.text, fontSize = 14.5.sp,
                            fontWeight = FontWeight.ExtraBold, modifier = Modifier.width(36.dp)
                        )
                        Box(Modifier.weight(1f)) {
                            LqProgress(
                                if (lc.total == 0) 0f else lc.mastered.toFloat() / lc.total,
                                LevelColors[lv] ?: p.accent, p.border
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(
                            "${lc.mastered}/${lc.total}",
                            color = p.muted, fontFamily = Mono, fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        CardBox(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp)) {
                Text("Reviews — last 7 days", color = p.text, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(16.dp))
                WeekChart(store)
            }
        }

        SectionTitle("01", "Personalization")
        CardBox(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
                Column(Modifier.padding(vertical = 16.dp)) {
                    Text("Your level", color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Study, quizzes, and your home feed start here.",
                        color = p.muted, fontSize = 13.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Words.levels.forEach { lv ->
                            LqChip(lv, store.userLevel == lv) {
                                store.userLevel = lv
                                store.touch()
                                store.toast = "Level set to $lv"
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    LqButton(
                        "Retake placement test", BtnKind.Ghost, icon = "target",
                        modifier = Modifier.fillMaxWidth()
                    ) { onRetakePlacement() }
                }
                Divider()
                Column(Modifier.padding(vertical = 16.dp)) {
                    Text("Main goal", color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(12.dp))
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GOAL_OPTIONS.forEach { (name, _, _) ->
                            LqChip(name, store.userGoal == name) {
                                store.userGoal = name
                                store.touch()
                            }
                        }
                    }
                }
                Divider()
                SettingRow("Daily reminder") {
                    LqToggle(store.reminderEnabled) { on ->
                        store.reminderEnabled = on
                        store.touch()
                        applyReminder()
                        if (on) requestReminderPermission()
                        store.toast = if (on)
                            "Reminder daily at " +
                                formatReminderTime(store.reminderHour, store.reminderMinute)
                        else "Reminder off"
                    }
                }
                if (store.reminderEnabled) {
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            formatReminderTime(store.reminderHour, store.reminderMinute),
                            color = p.text, fontFamily = Mono, fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            LqChip("-1h", false) {
                                store.reminderHour = (store.reminderHour + 23) % 24
                                store.touch(); applyReminder()
                            }
                            LqChip("+1h", false) {
                                store.reminderHour = (store.reminderHour + 1) % 24
                                store.touch(); applyReminder()
                            }
                            LqChip("+15m", false) {
                                val total = (store.reminderHour * 60 +
                                    store.reminderMinute + 15) % (24 * 60)
                                store.reminderHour = total / 60
                                store.reminderMinute = total % 60
                                store.touch(); applyReminder()
                            }
                        }
                    }
                    if (reminderPermissionDenied) {
                        Text(
                            "Notifications are off for LexiBeacon, so the " +
                                "reminder can't appear yet. Allow notifications " +
                                "in your phone Settings to switch it on.",
                            color = p.warn, fontSize = 13.5.sp, lineHeight = 20.sp,
                            modifier = Modifier.padding(bottom = 16.dp)
                        )
                    }
                }
            }
        }

        SectionTitle("02", "Appearance")
        CardBox(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
                SettingRow("Theme") {
                    SegControl(
                        options = listOf("light" to "Light", "dark" to "Dark"),
                        selected = store.theme
                    ) { store.theme = it; store.touch() }
                }
                Divider()
                SettingRow("Accent") {
                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        listOf(
                            "indigo" to Color(0xFFF04E36), "teal" to Color(0xFF1D9BBF),
                            "sunset" to Color(0xFFF07D18), "rose" to Color(0xFFD6336C),
                            "violet" to Color(0xFF7048C9)
                        ).forEach { (name, color) ->
                            Box(
                                Modifier.size(30.dp).clip(RoundedCornerShape(5.dp))
                                    .background(color)
                                    .border(
                                        2.dp,
                                        if (store.accent == name) p.ink else Color.Transparent,
                                        RoundedCornerShape(5.dp)
                                    )
                                    .clickable { store.accent = name; store.touch() }
                            )
                        }
                    }
                }
                Divider()
                SettingRow("Daily goal") {
                    SegControl(
                        options = listOf(10, 20, 30, 50).map { it.toString() to it.toString() },
                        selected = store.goal.toString()
                    ) {
                        store.goal = it.toInt()
                        store.touch()
                        store.toast = "Daily goal: ${store.goal} reviews"
                    }
                }
            }
        }

        SectionTitle("03", "Data")
        CardBox(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp)) {
                LqButton(
                    if (resetArmed) "Tap again to erase everything" else "Reset all progress",
                    BtnKind.Danger, modifier = Modifier.fillMaxWidth()
                ) {
                    if (!resetArmed) {
                        resetArmed = true
                    } else {
                        store.resetAll()
                        resetArmed = false
                        store.toast = "Progress reset. Fresh quest."
                    }
                }
                Spacer(Modifier.height(12.dp))
                val uriHandler = LocalUriHandler.current
                LqButton(
                    "Privacy policy", BtnKind.Ghost, modifier = Modifier.fillMaxWidth()
                ) {
                    uriHandler.openUri("https://hamidmusavi988-coder.github.io/lexiquest-english-vocabular/privacy.html")
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    "Progress is saved on this device. Installing a newer LexiBeacon APK over this one keeps everything.",
                    color = p.muted, fontSize = 13.sp, lineHeight = 20.sp
                )
            }
        }

        SectionTitle("04", "Achievements (${store.achievements.size}/${ACHIEVEMENTS.size})")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(ACHIEVEMENTS) { a ->
                AchievementTile(a, a.id in store.achievements)
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun InsightRow(label: String, value: String) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().padding(vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label.uppercase(), color = p.muted, fontFamily = Mono,
            fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp,
            modifier = Modifier.weight(0.42f)
        )
        Text(
            value, color = p.text, fontSize = 14.sp, lineHeight = 19.sp,
            fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(0.58f)
        )
    }
}

@Composable
private fun WeekChart(store: Store) {
    val p = LocalPalette.current
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val dayFmt = SimpleDateFormat("EEE", Locale.US)
    val days = (6 downTo 0).map { offset ->
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -offset)
        val key = fmt.format(cal.time)
        Triple(key, dayFmt.format(cal.time).take(2), store.history[key] ?: 0)
    }
    val maxVal = maxOf(1, days.maxOf { it.third })
    Row(
        Modifier.fillMaxWidth().height(118.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        days.forEachIndexed { index, (_, label, value) ->
            Column(
                Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom
            ) {
                Text("$value", color = p.text, fontFamily = Mono, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(5.dp))
                Box(
                    Modifier.width(34.dp)
                        .height((8 + 62 * value / maxVal).dp)
                        .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                        .background(if (index == days.lastIndex) p.accent else p.ink)
                )
                Spacer(Modifier.height(7.dp))
                Text(label, color = p.muted, fontFamily = Mono, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SettingRow(label: String, control: @Composable () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().padding(vertical = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        control()
    }
}

@Composable
private fun Divider() {
    val p = LocalPalette.current
    Box(Modifier.fillMaxWidth().height(1.dp).background(p.border))
}

@Composable
private fun SegControl(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit
) {
    val p = LocalPalette.current
    Row(
        Modifier.clip(RoundedCornerShape(6.dp)).background(p.paper)
            .border(1.5.dp, p.border, RoundedCornerShape(6.dp))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        options.forEach { (value, label) ->
            Box(
                Modifier.clip(RoundedCornerShape(4.dp))
                    .background(if (selected == value) p.ink else Color.Transparent)
                    .clickable { onSelect(value) }
                    .padding(horizontal = 13.dp, vertical = 7.dp)
            ) {
                Text(
                    label,
                    color = if (selected == value) p.bg else p.muted,
                    fontFamily = Mono, fontSize = 12.5.sp, fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
