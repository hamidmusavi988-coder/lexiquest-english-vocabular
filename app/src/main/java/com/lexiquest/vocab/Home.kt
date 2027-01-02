package com.lexiquest.vocab

import android.app.Activity

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar

@Composable
fun HomeScreen(
    store: Store,
    goStudy: (String) -> Unit,
    goQuiz: () -> Unit,
    openWord: (Word) -> Unit,
    speak: (String, Float) -> Unit
) {
    val p = LocalPalette.current
    @Suppress("UNUSED_EXPRESSION") store.version
    val activity = LocalContext.current as? Activity
    LaunchedEffect(Unit) { activity?.let { AdsManager.ensureLoaded(it) } }
    val counts = store.counts()
    val (rankName, nextRank) = store.rank()
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val greeting = when {
        hour < 12 -> "Good morning. "
        hour < 18 -> "Good afternoon. "
        else -> "Good evening. "
    }
    val lede = greeting + if (counts.due > 0)
        "You have ${counts.due} word${if (counts.due > 1) "s" else ""} due for review — a few minutes is all it takes."
    else
        "All reviews are done. Learn something new, or test yourself with a quiz."

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 24.dp)
    ) {
        Eyebrow("scan", "ENGLISH VOCABULARY, MADE MEMORABLE")
        Spacer(Modifier.height(16.dp))
        DisplayTitle("Words in.", "Fluency out.")
        Spacer(Modifier.height(18.dp))
        Text(lede, color = p.muted, fontSize = 17.5.sp, lineHeight = 27.sp)
        Spacer(Modifier.height(26.dp))

        /* Black hero panel */
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                .background(p.panel).padding(22.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "YOUR RANK", color = Yellow, fontFamily = Mono,
                        fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.4.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        rankName, color = p.panelText, fontSize = 28.sp,
                        fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.7).sp, lineHeight = 31.sp
                    )
                    Spacer(Modifier.height(16.dp))
                    LqProgress(store.rankProgress(), Yellow, androidx.compose.ui.graphics.Color(0xFF35342C), 8.dp)
                    Spacer(Modifier.height(9.dp))
                    Text(
                        if (nextRank != null) "${store.xp} XP · ${nextRank - store.xp} to next rank"
                        else "${store.xp} XP · top rank",
                        color = p.panelMuted, fontFamily = Mono, fontSize = 12.5.sp
                    )
                }
                Spacer(Modifier.width(16.dp))
                GoalRing(store.todayReviews, store.goal)
            }
            Spacer(Modifier.height(22.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                LqButton(
                    "Study now", BtnKind.Primary,
                    badge = "${counts.due} due",
                    modifier = Modifier.weight(1.2f)
                ) { goStudy(store.userLevel.ifEmpty { "ALL" }) }
                LqButton("Quick quiz", BtnKind.OutlineLight, modifier = Modifier.weight(1f)) { goQuiz() }
            }
        }

        Spacer(Modifier.height(22.dp))
        /* Stat strip */
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min)
                .clip(RoundedCornerShape(8.dp)).background(p.card)
                .border(1.dp, p.border, RoundedCornerShape(8.dp))
        ) {
            StatMini("${counts.total}", "Words", Modifier.weight(1f))
            StatDivider()
            StatMini("${counts.mastered}", "Mastered", Modifier.weight(1f))
            StatDivider()
            StatMini("${counts.learning}", "Learning", Modifier.weight(1f))
            StatDivider()
            StatMini("${counts.due}", "Due now", Modifier.weight(1f))
        }

        Spacer(Modifier.height(14.dp))
        /* Daily challenge: earned XP only, claimed once per day. */
        CardBox(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(44.dp).clip(RoundedCornerShape(8.dp))
                            .background(Yellow),
                        contentAlignment = Alignment.Center
                    ) { LqIcon("target", androidx.compose.ui.graphics.Color(0xFF0A1730), 23.dp) }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "DAILY CHALLENGE", color = p.accent, fontFamily = Mono,
                            fontSize = 10.5.sp, fontWeight = FontWeight.Bold,
                            letterSpacing = 1.8.sp
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            "Review ${store.goal} words today",
                            color = p.text, fontSize = 19.sp,
                            fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.4).sp
                        )
                    }
                    Text(
                        "+${Store.DAILY_CHALLENGE_XP} XP", color = p.accent,
                        fontFamily = Mono, fontSize = 13.sp, fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(14.dp))
                LqProgress(
                    (store.todayReviews.toFloat() / store.goal.coerceAtLeast(1))
                        .coerceIn(0f, 1f),
                    Yellow, p.border, 8.dp
                )
                Spacer(Modifier.height(9.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${store.todayReviews} / ${store.goal} reviewed today",
                        color = p.muted, fontFamily = Mono, fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    when {
                        store.dailyChallengeClaimed() -> Text(
                            "CLAIMED ✓", color = p.accent, fontFamily = Mono,
                            fontSize = 12.sp, fontWeight = FontWeight.Bold
                        )
                        store.dailyChallengeDone() -> LqButton(
                            "Claim +${Store.DAILY_CHALLENGE_XP} XP", BtnKind.Primary
                        ) {
                            if (store.claimDailyChallenge()) {
                                store.confettiTick++
                                store.toast = "Daily challenge complete: +${Store.DAILY_CHALLENGE_XP} XP"
                            }
                        }
                        else -> Text(
                            "${store.goal - store.todayReviews} TO GO",
                            color = p.muted, fontFamily = Mono, fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        if (store.userLevel.isNotEmpty()) {
            SectionTitle("01", "For you")
            Row(verticalAlignment = Alignment.CenterVertically) {
                LevelBadge(store.userLevel)
                Spacer(Modifier.width(10.dp))
                Text(
                    listOf(
                        Words.levelNames[store.userLevel] ?: store.userLevel,
                        store.userGoal
                    ).filter { it.isNotEmpty() }.joinToString(" · ").uppercase(),
                    color = p.muted, fontFamily = Mono, fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp
                )
            }
            Spacer(Modifier.height(14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                store.recommended(4).forEach { w ->
                    CardBox(Modifier.fillMaxWidth(), onClick = { openWord(w) }) {
                        Row(
                            Modifier.padding(horizontal = 18.dp, vertical = 15.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            DashedEmoji(w.emoji, 54.dp, 28)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        w.word, color = p.text, fontSize = 19.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = (-0.4).sp
                                    )
                                    Spacer(Modifier.width(9.dp))
                                    Text(
                                        when {
                                            store.isDue(w) -> "DUE"
                                            store.prog(w) == null -> "NEW"
                                            else -> "LEARNING"
                                        },
                                        color = if (store.isDue(w)) p.warn else p.accent,
                                        fontFamily = Mono, fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold, letterSpacing = 1.sp
                                    )
                                }
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    w.def, color = p.muted, fontSize = 14.sp,
                                    lineHeight = 20.sp, maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Box(
                                Modifier.size(40.dp).clip(RoundedCornerShape(6.dp))
                                    .background(p.ink)
                                    .clickable { speak(w.word, 1f) },
                                contentAlignment = Alignment.Center
                            ) { LqIcon("volume", p.bg, 18.dp) }
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            LqButton(
                "Study ${store.userLevel} words", BtnKind.Ghost, icon = "layers",
                modifier = Modifier.fillMaxWidth()
            ) { goStudy(store.userLevel) }
        }

        SectionTitle(if (store.userLevel.isNotEmpty()) "02" else "01", "Word of the day")
        val wotd = store.wordOfTheDay()
        CardBox(Modifier.fillMaxWidth(), onClick = { openWord(wotd) }) {
            Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                DashedEmoji(wotd.emoji, 92.dp, 48)
                Spacer(Modifier.width(18.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            wotd.word, color = p.text, fontSize = 27.sp,
                            fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp
                        )
                        Spacer(Modifier.width(10.dp))
                        LevelBadge(wotd.level)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(wotd.def, color = p.muted, fontSize = 15.5.sp, lineHeight = 23.sp)
                    wotd.ex.firstOrNull { it.isNotBlank() }?.let { example ->
                        Spacer(Modifier.height(9.dp))
                        Text(
                            "USE IT TODAY · “$example”",
                            color = p.accent, fontSize = 13.5.sp, lineHeight = 19.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable { speak(example, 0.9f) }
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier.size(46.dp).clip(RoundedCornerShape(6.dp))
                        .background(p.ink).clickable { speak(wotd.word, 1f) },
                    contentAlignment = Alignment.Center
                ) { LqIcon("volume", p.bg, 20.dp) }
            }
        }

        SectionTitle(if (store.userLevel.isNotEmpty()) "03" else "02", "Choose your level")
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Words.levels.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    pair.forEach { lv ->
                        LevelCard(store, lv, Modifier.weight(1f)) { goStudy(lv) }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }

        SectionTitle(if (store.userLevel.isNotEmpty()) "04" else "03", "Achievements")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(ACHIEVEMENTS) { a ->
                AchievementTile(a, a.id in store.achievements)
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun GoalRing(done: Int, goal: Int) {
    val p = LocalPalette.current
    val fraction = (done.toFloat() / goal.coerceAtLeast(1)).coerceIn(0f, 1f)
    Box(Modifier.size(104.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(104.dp)) {
            val stroke = 9.dp.toPx()
            val inset = stroke / 2
            drawArc(
                color = androidx.compose.ui.graphics.Color(0xFF35342C),
                startAngle = 0f, sweepAngle = 360f, useCenter = false,
                topLeft = Offset(inset, inset),
                size = Size(size.width - stroke, size.height - stroke),
                style = Stroke(width = stroke)
            )
            drawArc(
                color = Yellow,
                startAngle = -90f, sweepAngle = 360f * fraction, useCenter = false,
                topLeft = Offset(inset, inset),
                size = Size(size.width - stroke, size.height - stroke),
                style = Stroke(width = stroke, cap = StrokeCap.Butt)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$done/$goal", color = p.panelText, fontFamily = Mono, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Text(
                "TODAY", color = p.panelMuted, fontFamily = Mono,
                fontSize = 9.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp
            )
        }
    }
}

@Composable
private fun StatMini(number: String, label: String, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Column(
        modifier.padding(vertical = 16.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(number, color = p.text, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp)
        Spacer(Modifier.height(4.dp))
        Text(
            label.uppercase(), color = p.muted, fontFamily = Mono,
            fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp
        )
    }
}

@Composable
private fun StatDivider() {
    val p = LocalPalette.current
    Box(Modifier.width(1.dp).fillMaxHeight().background(p.border))
}

@Composable
private fun LevelCard(store: Store, level: String, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    val lc = store.levelCounts(level)
    val color = LevelColors[level] ?: p.accent
    val pct = if (lc.total == 0) 0 else lc.mastered * 100 / lc.total
    CardBox(modifier, onClick = onClick) {
        Column {
            Box(Modifier.fillMaxWidth().height(4.dp).background(color))
            Column(Modifier.padding(18.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Text(level, color = color, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.9).sp)
                    Text("$pct%", color = p.muted, fontFamily = Mono, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Text(Words.levelNames[level] ?: level, color = p.text, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(3.dp))
                Text(
                    "${lc.mastered} mastered · ${lc.learning} learning",
                    color = p.muted, fontSize = 13.sp
                )
                Spacer(Modifier.height(14.dp))
                LqProgress(
                    if (lc.total == 0) 0f else lc.mastered.toFloat() / lc.total,
                    color, p.border
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    if (lc.due > 0) "${lc.due} DUE FOR REVIEW" else "NOTHING DUE",
                    color = if (lc.due > 0) p.warn else p.muted,
                    fontFamily = Mono, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp
                )
            }
        }
    }
}

@Composable
fun AchievementTile(a: Achievement, unlocked: Boolean) {
    val p = LocalPalette.current
    Column(
        Modifier.width(112.dp).clip(RoundedCornerShape(8.dp)).background(p.card)
            .border(1.dp, if (unlocked) p.ink else p.border, RoundedCornerShape(8.dp))
            .padding(14.dp)
    ) {
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(5.dp))
                .background(if (unlocked) Yellow else androidx.compose.ui.graphics.Color.Transparent)
                .border(
                    1.5.dp, if (unlocked) Yellow else p.border, RoundedCornerShape(5.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            LqIcon(a.icon, if (unlocked) androidx.compose.ui.graphics.Color(0xFF16150F) else p.muted, 20.dp)
        }
        Spacer(Modifier.height(11.dp))
        Text(a.title, color = p.text, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 17.sp)
        Spacer(Modifier.height(4.dp))
        Text(a.desc, color = p.muted, fontSize = 11.5.sp, lineHeight = 16.sp)
    }
}
