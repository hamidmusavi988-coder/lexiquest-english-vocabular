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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun BankScreen(store: Store, openWord: (Word) -> Unit) {
    val p = LocalPalette.current
    @Suppress("UNUSED_EXPRESSION") store.version
    var query by remember { mutableStateOf("") }
    var level by remember { mutableStateOf("ALL") }
    var status by remember { mutableStateOf("ALL") }
    var favOnly by remember { mutableStateOf(false) }
    var shown by remember { mutableIntStateOf(60) }

    val filtered = remember(query, level, status, favOnly, store.version) {
        val q = query.trim().lowercase()
        Words.all.filter { w ->
            (level == "ALL" || w.level == level) &&
                (status == "ALL" || when (status) {
                    "due" -> store.isDue(w)
                    else -> store.status(w) == status
                }) &&
                (!favOnly || store.prog(w)?.fav == true) &&
                (q.isEmpty() || w.word.lowercase().contains(q) ||
                    w.def.lowercase().contains(q) ||
                    w.syn.any { it.lowercase().contains(q) } ||
                    w.cat.lowercase().contains(q))
        }
    }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 24.dp)
    ) {
        Eyebrow("book", "WORD BANK · 18,000 WORDS")
        Spacer(Modifier.height(16.dp))
        DisplayTitle("Every word.", "One place.", small = true)
        Spacer(Modifier.height(22.dp))

        RewardedAdCard(store)
        Spacer(Modifier.height(22.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it; shown = 60 },
                placeholder = { Text("Search words, meanings, topics…", color = p.muted) },
                leadingIcon = { LqIcon("search", p.muted, 18.dp) },
                singleLine = true,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(7.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = p.ink,
                    unfocusedBorderColor = p.border,
                    focusedTextColor = p.text,
                    unfocusedTextColor = p.text,
                    cursorColor = p.accent,
                    focusedContainerColor = p.card,
                    unfocusedContainerColor = p.card
                )
            )
            Box(
                Modifier.size(54.dp).clip(RoundedCornerShape(7.dp))
                    .background(p.card)
                    .border(1.5.dp, if (favOnly) p.ink else p.border, RoundedCornerShape(7.dp))
                    .clickable { favOnly = !favOnly },
                contentAlignment = Alignment.Center
            ) {
                LqIcon("star", if (favOnly) Color(0xFFD9A400) else p.muted, 21.dp)
            }
        }
        Spacer(Modifier.height(14.dp))

        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LqChip("All", level == "ALL") { level = "ALL"; shown = 60 }
            Words.levels.forEach { lv ->
                LqChip(lv, level == lv) { level = lv; shown = 60 }
            }
        }
        Spacer(Modifier.height(9.dp))
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "ALL" to "All", "new" to "New", "learning" to "Learning",
                "mastered" to "Mastered", "due" to "Due"
            ).forEach { (id, label) ->
                LqChip(label, status == id) { status = id; shown = 60 }
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            "${filtered.size} WORDS",
            color = p.muted, fontFamily = Mono, fontSize = 12.sp,
            fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp
        )
        Spacer(Modifier.height(12.dp))

        if (filtered.isEmpty()) {
            EmptyState(
                icon = "search",
                title = "Nothing found.",
                body = "Try a different search or clear the filters."
            ) {
                LqButton("Clear filters", BtnKind.Primary) {
                    query = ""; level = "ALL"; status = "ALL"; favOnly = false
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                filtered.take(shown).forEach { w ->
                    WordRow(store, w) { openWord(w) }
                }
            }
            if (filtered.size > shown) {
                Spacer(Modifier.height(14.dp))
                LqButton(
                    "Show more words (${filtered.size - shown} left)",
                    BtnKind.Ghost, modifier = Modifier.fillMaxWidth()
                ) { shown += 60 }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun WordRow(store: Store, w: Word, onClick: () -> Unit) {
    val p = LocalPalette.current
    val status = store.status(w)
    val dotColor = when (status) {
        "mastered" -> p.good
        "learning" -> Color(0xFFE8930C)
        else -> Color(0xFFA49D8C)
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
            .background(p.card).border(1.dp, p.border, RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 15.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        DashedEmoji(w.emoji, 54.dp, 27)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(w.word, color = p.text, fontSize = 17.5.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.width(9.dp))
                LevelBadge(w.level)
                if (store.prog(w)?.fav == true) {
                    Spacer(Modifier.width(7.dp))
                    LqIcon("star", Color(0xFFD9A400), 15.dp)
                }
            }
            Spacer(Modifier.height(3.dp))
            Text(
                w.def, color = p.muted, fontSize = 13.5.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(10.dp))
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(2.dp)).background(dotColor))
    }
}

/* ───────────────────── Word detail sheet content ───────────────────── */

@Composable
fun WordDetail(
    store: Store,
    word: Word,
    speak: (String, Float) -> Unit,
    studyLevel: (String) -> Unit,
    close: () -> Unit,
    openWord: ((Word) -> Unit)? = null
) {
    val p = LocalPalette.current
    @Suppress("UNUSED_EXPRESSION") store.version
    val prog = store.prog(word)
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 8.dp)
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(
                Modifier.width(44.dp).height(4.dp)
                    .clip(RoundedCornerShape(2.dp)).background(p.border)
            )
        }
        Spacer(Modifier.height(16.dp))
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
            val fav = prog?.fav == true
            Box(
                Modifier.size(38.dp).clickable {
                    val nowFav = store.toggleFav(word)
                    store.toast = if (nowFav) "Saved to favorites" else "Removed from favorites"
                },
                contentAlignment = Alignment.Center
            ) { LqIcon("star", if (fav) Color(0xFFD9A400) else p.muted, 25.dp) }
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            DashedEmoji(word.emoji, 118.dp, 64)
        }
        Spacer(Modifier.height(12.dp))
        Text(
            word.word, color = p.text, fontSize = 40.sp, lineHeight = 44.sp,
            fontWeight = FontWeight.ExtraBold, letterSpacing = (-1.1).sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        WordMeta(word)
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            AudioButton("Listen", main = true) { speak(word.word, 1f) }
            Spacer(Modifier.width(10.dp))
            AudioButton("Slow", main = false) { speak(word.word, 0.55f) }
        }
        Spacer(Modifier.height(20.dp))
        Text(word.def, color = p.text, fontSize = 21.sp, lineHeight = 29.sp, fontWeight = FontWeight.Bold)
        if (word.syn.isNotEmpty()) {
            Spacer(Modifier.height(13.dp))
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                word.syn.forEach { s ->
                    val target = Words.byWord[s.lowercase()]
                        ?: Words.byWord[s.replaceFirstChar { it.uppercase() }]
                    val jumpable = target != null && openWord != null && target.word != word.word
                    var chipModifier = Modifier.clip(RoundedCornerShape(999.dp))
                        .border(
                            1.dp,
                            if (jumpable) p.accent else p.border,
                            RoundedCornerShape(999.dp)
                        )
                    if (jumpable) {
                        chipModifier = chipModifier.clickable { openWord!!(target!!) }
                    }
                    Box(chipModifier.padding(horizontal = 13.dp, vertical = 5.dp)) {
                        Text(
                            s,
                            color = if (jumpable) p.accent else p.muted,
                            fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(p.border))
        Spacer(Modifier.height(14.dp))
        Text(
            "EXAMPLES", color = p.muted, fontFamily = Mono, fontSize = 11.sp,
            fontWeight = FontWeight.Bold, letterSpacing = 2.sp
        )
        word.ex.forEach { ex -> ExampleRow(word, ex) { speak(it, 1f) } }

        Spacer(Modifier.height(14.dp))
        val statusText = when {
            prog == null -> "STATUS: NEW — NOT STUDIED YET"
            store.isDue(word) -> "STATUS: ${prog.status.uppercase()} · DUE NOW"
            else -> {
                val days = ((prog.due - System.currentTimeMillis()) / 86_400_000L).toInt()
                "STATUS: ${prog.status.uppercase()} · NEXT REVIEW IN ${maxOf(1, days)} DAY${if (days == 1) "" else "S"}"
            }
        }
        Text(
            statusText, color = p.muted, fontFamily = Mono, fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp
        )
        Spacer(Modifier.height(18.dp))
        LqButton(
            when {
                prog == null -> "Add to study"
                store.isDue(word) -> "In study · due now"
                prog.status == "mastered" -> "Review again"
                else -> "Study sooner · make due"
            },
            BtnKind.Primary,
            icon = if (prog == null) "plus" else "layers",
            modifier = Modifier.fillMaxWidth()
        ) {
            store.addToStudy(word)
            store.toast = "Added to study — due now"
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LqButton("Study ${word.level}", BtnKind.Ghost, icon = "layers", modifier = Modifier.weight(1f)) {
                close()
                studyLevel(word.level)
            }
            LqButton("Close", BtnKind.Ghost, modifier = Modifier.weight(1f)) { close() }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/**
 * Optional rewarded ad: user taps Watch, watches to completion, earns
 * +50 XP (daily cap in Store). Never shown automatically.
 */
@Composable
private fun RewardedAdCard(store: Store) {
    val p = LocalPalette.current
    @Suppress("UNUSED_EXPRESSION") store.version
    val context = LocalContext.current
    val activity = context as? Activity
    val left = store.rewardedLeft()
    val ready = AdsManager.rewardedReady

    LaunchedEffect(Unit) { AdsManager.ensureRewardedLoaded(context) }

    CardBox(Modifier.fillMaxWidth(), borderColor = p.ink) {
        Column(Modifier.padding(20.dp)) {
            Text(
                "BONUS XP · OPTIONAL AD",
                color = p.muted, fontFamily = Mono, fontSize = 11.sp,
                fontWeight = FontWeight.Bold, letterSpacing = 2.sp
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Watch a short ad, earn +${Store.REWARDED_XP} XP",
                color = p.text, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.4).sp
            )
            Spacer(Modifier.height(6.dp))
            Text(
                when {
                    left <= 0 ->
                        "Daily limit reached — come back tomorrow for more bonus XP."
                    !ready ->
                        "Ad loading… $left of ${Store.REWARDED_DAILY_CAP} bonus ads left today."
                    else ->
                        "$left of ${Store.REWARDED_DAILY_CAP} bonus ads left today. " +
                            "XP is added when the ad finishes."
                },
                color = p.muted, fontSize = 14.sp, lineHeight = 20.sp
            )
            Spacer(Modifier.height(14.dp))
            LqButton(
                when {
                    left <= 0 -> "Limit reached today"
                    ready -> "Watch ad · +${Store.REWARDED_XP} XP"
                    else -> "Ad loading…"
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
                        if (store.grantRewardedXp()) {
                            store.confettiTick++
                            store.toast = "+${Store.REWARDED_XP} XP — bonus earned"
                        }
                    },
                    onUnavailable = {
                        store.toast = "Ad not ready yet — try again in a moment"
                    }
                )
            }
        }
    }
}
