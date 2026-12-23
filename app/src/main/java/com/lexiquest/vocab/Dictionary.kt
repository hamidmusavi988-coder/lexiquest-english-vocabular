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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/* ───────────────────── Online dictionary model ───────────────────── */

private data class OnlineDef(
    val definition: String,
    val example: String?,
    val synonyms: List<String>
)

private data class OnlineMeaning(
    val partOfSpeech: String,
    val definitions: List<OnlineDef>
)

private data class OnlineEntry(
    val word: String,
    val phonetic: String?,
    val meanings: List<OnlineMeaning>
)

/** Fetches from the free Dictionary API. Returns null when not found (404). */
private fun fetchOnlineEntry(word: String): OnlineEntry? {
    val encoded = URLEncoder.encode(word, "UTF-8").replace("+", "%20")
    val url = URL("https://api.dictionaryapi.dev/api/v2/entries/en/$encoded")
    val conn = url.openConnection() as HttpURLConnection
    try {
        conn.requestMethod = "GET"
        conn.connectTimeout = 8000
        conn.readTimeout = 8000
        conn.setRequestProperty("Accept", "application/json")
        conn.setRequestProperty("User-Agent", "LexiBeacon Android")
        if (conn.responseCode == HttpURLConnection.HTTP_NOT_FOUND) return null
        if (conn.responseCode !in 200..299) {
            throw IllegalStateException("HTTP ${conn.responseCode}")
        }
        val body = conn.inputStream.bufferedReader(Charsets.UTF_8).readText()
        val entries = JSONArray(body)
        if (entries.length() == 0) return null
        val first = entries.getJSONObject(0)

        var phonetic = first.optString("phonetic").takeIf { it.isNotBlank() }
        if (phonetic == null) {
            val phonetics = first.optJSONArray("phonetics")
            if (phonetics != null) {
                for (i in 0 until phonetics.length()) {
                    val text = phonetics.optJSONObject(i)?.optString("text")
                    if (!text.isNullOrBlank()) {
                        phonetic = text
                        break
                    }
                }
            }
        }

        val meanings = mutableListOf<OnlineMeaning>()
        val meaningsJson = first.optJSONArray("meanings")
        if (meaningsJson != null) {
            for (i in 0 until meaningsJson.length()) {
                val m = meaningsJson.optJSONObject(i) ?: continue
                val meaningSynonyms = mutableListOf<String>()
                m.optJSONArray("synonyms")?.let { arr ->
                    for (j in 0 until arr.length()) {
                        arr.optString(j).takeIf { it.isNotBlank() }?.let { meaningSynonyms.add(it) }
                    }
                }
                val defs = mutableListOf<OnlineDef>()
                val defsJson = m.optJSONArray("definitions")
                if (defsJson != null) {
                    for (j in 0 until defsJson.length()) {
                        val d = defsJson.optJSONObject(j) ?: continue
                        val definition = d.optString("definition")
                        if (definition.isBlank()) continue
                        val synonyms = mutableListOf<String>()
                        d.optJSONArray("synonyms")?.let { arr ->
                            for (k in 0 until arr.length()) {
                                arr.optString(k).takeIf { it.isNotBlank() }?.let { synonyms.add(it) }
                            }
                        }
                        defs.add(
                            OnlineDef(
                                definition = definition,
                                example = d.optString("example").takeIf { it.isNotBlank() },
                                synonyms = (synonyms + meaningSynonyms).distinct().take(6)
                            )
                        )
                    }
                }
                if (defs.isNotEmpty()) {
                    meanings.add(
                        OnlineMeaning(
                            partOfSpeech = m.optString("partOfSpeech").ifBlank { "word" },
                            definitions = defs.take(4)
                        )
                    )
                }
            }
        }
        if (meanings.isEmpty()) return null
        return OnlineEntry(
            word = first.optString("word").ifBlank { word },
            phonetic = phonetic,
            meanings = meanings
        )
    } finally {
        conn.disconnect()
    }
}

/* ───────────────────── Dictionary screen ───────────────────── */

/**
 * One searchable dictionary row: either a course word ([course] set, CEFR
 * badge) or a dictionary-only entry ([dict] set, DICT badge). [lower] and
 * [blob] are precomputed so filtering never re-lowercases per keystroke.
 */
private class DictHit(
    val course: Word?,
    val dict: DictEntry?,
    val lower: String,
    val blob: String
) {
    val displayWord: String get() = course?.word ?: dict!!.word
    val pos: String get() = course?.pos ?: dict!!.pos
    val ipa: String get() = course?.ipa ?: dict!!.ipa
    val def: String get() = course?.def ?: dict!!.def
    val badge: String get() = course?.level ?: "DICT"
}

/** First index in [hits] (sorted by lower) whose lower >= [key]. */
private fun lowerBound(hits: List<DictHit>, key: String): Int {
    var lo = 0
    var hi = hits.size
    while (lo < hi) {
        val mid = (lo + hi) ushr 1
        if (hits[mid].lower < key) lo = mid + 1 else hi = mid
    }
    return lo
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DictionaryScreen(
    store: Store,
    speak: (String, Float) -> Unit,
    openWord: (Word) -> Unit
) {
    val p = LocalPalette.current
    @Suppress("UNUSED_EXPRESSION") store.version
    var query by remember { mutableStateOf("") }
    var letter by remember { mutableStateOf<Char?>(null) }
    var shown by remember { mutableIntStateOf(60) }

    var onlineFor by remember { mutableStateOf<String?>(null) }
    var onlineLoading by remember { mutableStateOf(false) }
    var onlineEntry by remember { mutableStateOf<OnlineEntry?>(null) }
    var onlineError by remember { mutableStateOf<String?>(null) }
    var onlineJob by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    // Dictionary-only dataset (82,000 entries) loads lazily in the
    // background the first time this tab opens; course search works meanwhile.
    var dictEntries by remember { mutableStateOf(DictionaryData.entries) }
    var dictLoading by remember { mutableStateOf(!DictionaryData.loaded) }
    var dictDetail by remember { mutableStateOf<DictEntry?>(null) }
    LaunchedEffect(Unit) {
        if (!DictionaryData.loaded) {
            dictLoading = true
            dictEntries = withContext(Dispatchers.IO) {
                runCatching { DictionaryData.load(context) }.getOrDefault(emptyList())
            }
            dictLoading = false
        }
    }

    fun lookupOnline(raw: String) {
        val word = raw.trim().lowercase()
        if (word.isEmpty()) return
        onlineJob?.cancel()
        onlineFor = word
        onlineLoading = true
        onlineEntry = null
        onlineError = null
        onlineJob = scope.launch {
            try {
                val result = withContext(Dispatchers.IO) { fetchOnlineEntry(word) }
                if (onlineFor == word) {
                    onlineEntry = result
                    if (result == null) {
                        onlineError = "No online definition found for “$word”."
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (onlineFor == word) {
                    onlineError = "Couldn't reach the online dictionary. Check your connection and try again."
                }
            } finally {
                if (onlineFor == word) onlineLoading = false
            }
        }
    }

    fun clearOnline() {
        onlineJob?.cancel()
        onlineFor = null
        onlineLoading = false
        onlineEntry = null
        onlineError = null
    }

    // Combined index over course + dictionary entries, sorted A–Z. Course
    // hits are built once; dictionary hits reuse the entries' precomputed
    // lower/blob, then the two sorted lists are merged in O(n).
    val courseIndex = remember {
        Words.all.map { w ->
            DictHit(
                course = w, dict = null,
                lower = w.word.lowercase(),
                blob = (w.def + " " + w.syn.joinToString(" ") + " " + w.cat).lowercase()
            )
        }.sortedBy { it.lower }
    }
    val index = remember(dictEntries) {
        if (dictEntries.isEmpty()) {
            courseIndex
        } else {
            val dictHits = dictEntries.map { e ->
                DictHit(course = null, dict = e, lower = e.lower, blob = e.blob)
            }
            val merged = ArrayList<DictHit>(courseIndex.size + dictHits.size)
            var i = 0
            var j = 0
            while (i < courseIndex.size && j < dictHits.size) {
                if (courseIndex[i].lower <= dictHits[j].lower) merged.add(courseIndex[i++])
                else merged.add(dictHits[j++])
            }
            while (i < courseIndex.size) merged.add(courseIndex[i++])
            while (j < dictHits.size) merged.add(dictHits[j++])
            merged
        }
    }

    val q = query.trim().lowercase()
    val filtered = remember(index, q, letter) {
        // Letter browse and prefix matches use binary-search ranges over the
        // sorted index; only contains/definition matches need a scan.
        val rangeStart: Int
        val rangeEnd: Int
        when {
            q.isNotEmpty() -> {
                rangeStart = lowerBound(index, q)
                rangeEnd = lowerBound(index, q + "\uFFFF")
            }
            letter != null -> {
                val key = letter!!.lowercase()
                rangeStart = lowerBound(index, key)
                rangeEnd = lowerBound(index, key + "\uFFFF")
            }
            else -> {
                rangeStart = 0
                rangeEnd = index.size
            }
        }
        if (q.isEmpty()) {
            index.subList(rangeStart, rangeEnd)
        } else {
            val prefix = index.subList(rangeStart, rangeEnd)
            val contains = mutableListOf<DictHit>()
            val other = mutableListOf<DictHit>()
            for (k in index.indices) {
                if (k in rangeStart until rangeEnd) continue
                val hit = index[k]
                when {
                    hit.lower.contains(q) -> contains.add(hit)
                    hit.blob.contains(q) -> other.add(hit)
                }
            }
            prefix + contains + other
        }
    }
    val exactCourse = remember(q) {
        if (q.isEmpty()) null
        else Words.byWord[q] ?: Words.all.firstOrNull { it.word.equals(q, ignoreCase = true) }
    }
    val exactDict = remember(q, dictEntries) {
        if (q.isEmpty()) null else DictionaryData.byWord[q]
    }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 24.dp)
    ) {
        Eyebrow("dict", "DICTIONARY · 100,000 WORDS")
        Spacer(Modifier.height(16.dp))
        DisplayTitle("Every word.", "Defined.", small = true)
        Spacer(Modifier.height(22.dp))

        OutlinedTextField(
            value = query,
            onValueChange = {
                query = it
                shown = 60
                if (onlineFor != null && onlineFor != it.trim().lowercase()) clearOnline()
            },
            placeholder = { Text("Search 100,000 words…", color = p.muted) },
            leadingIcon = { LqIcon("search", p.muted, 18.dp) },
            trailingIcon = if (query.isNotEmpty()) {
                {
                    Box(
                        Modifier.size(36.dp).clickable {
                            query = ""
                            shown = 60
                            clearOnline()
                        },
                        contentAlignment = Alignment.Center
                    ) { LqIcon("x", p.muted, 17.dp) }
                }
            } else null,
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                when {
                    exactCourse != null -> openWord(exactCourse)
                    exactDict != null -> dictDetail = exactDict
                    else -> lookupOnline(query)
                }
            }),
            modifier = Modifier.fillMaxWidth(),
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
        Spacer(Modifier.height(14.dp))

        // A–Z browse index
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            LqChip("ALL", letter == null) {
                letter = null
                shown = 60
            }
            ('A'..'Z').forEach { ch ->
                LqChip(ch.toString(), letter == ch) {
                    letter = ch
                    query = ""
                    shown = 60
                    clearOnline()
                }
            }
        }
        Spacer(Modifier.height(14.dp))

        // Dictionary dataset still loading in the background
        if (dictLoading) {
            CardBox(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 15.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        color = p.accent,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "LOADING 82,000 DICTIONARY WORDS…",
                        color = p.muted, fontFamily = Mono, fontSize = 12.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        // Online fallback for words in neither dataset
        if (q.isNotEmpty() && exactCourse == null && exactDict == null && !dictLoading) {
            when {
                onlineLoading && onlineFor == q -> {
                    CardBox(Modifier.fillMaxWidth()) {
                        Row(
                            Modifier.padding(horizontal = 16.dp, vertical = 15.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                color = p.accent,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                "LOOKING UP “${q.uppercase()}” ONLINE…",
                                color = p.muted, fontFamily = Mono, fontSize = 12.sp,
                                fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                }
                onlineEntry != null && onlineFor == q -> {
                    OnlineEntryCard(
                        entry = onlineEntry!!,
                        speak = speak,
                        onSynonym = { syn ->
                            val local = Words.byWord[syn.lowercase()]
                            val dictSyn = DictionaryData.byWord[syn.lowercase()]
                            when {
                                local != null -> openWord(local)
                                dictSyn != null -> dictDetail = dictSyn
                                else -> {
                                    query = syn
                                    shown = 60
                                    lookupOnline(syn)
                                }
                            }
                        }
                    )
                    Spacer(Modifier.height(14.dp))
                }
                onlineError != null && onlineFor == q -> {
                    CardBox(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 15.dp)) {
                            Text(
                                onlineError!!, color = p.text,
                                fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(12.dp))
                            LqButton("Try again", BtnKind.Ghost, icon = "rotate") {
                                lookupOnline(q)
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                }
                else -> {
                    CardBox(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 15.dp)) {
                            Text(
                                "“${query.trim()}” isn't in the 100,000 words.",
                                color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Look it up in the online dictionary instead. Needs internet.",
                                color = p.muted, fontSize = 13.5.sp, lineHeight = 20.sp
                            )
                            Spacer(Modifier.height(12.dp))
                            LqButton("Look up online", BtnKind.Accent, icon = "globe") {
                                lookupOnline(query)
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                }
            }
        }

        Text(
            when {
                q.isNotEmpty() -> "${filtered.size} RESULTS"
                letter != null -> "${filtered.size} WORDS · $letter"
                else -> "${filtered.size} WORDS · A–Z"
            },
            color = p.muted, fontFamily = Mono, fontSize = 12.sp,
            fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp
        )
        Spacer(Modifier.height(12.dp))

        if (filtered.isEmpty()) {
            EmptyState(
                icon = "search",
                title = "Nothing found.",
                body = if (q.isNotEmpty())
                    "No word matches “${query.trim()}”. Try the online lookup above."
                else
                    "No words start with this letter yet."
            ) {
                LqButton("Clear search", BtnKind.Primary) {
                    query = ""
                    letter = null
                    shown = 60
                    clearOnline()
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                filtered.take(shown).forEach { hit ->
                    DictRow(store, hit) {
                        val course = hit.course
                        if (course != null) openWord(course) else dictDetail = hit.dict
                    }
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
        Spacer(Modifier.height(20.dp))
        Text(
            "Dictionary data: WordNet, Princeton University; Open English WordNet (CC BY 4.0)",
            color = p.muted, fontFamily = Mono, fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp
        )
        Spacer(Modifier.height(16.dp))
    }

    val detail = dictDetail
    if (detail != null) {
        ModalBottomSheet(
            onDismissRequest = { dictDetail = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = p.card,
            contentColor = p.text,
            dragHandle = null
        ) {
            androidx.compose.runtime.key(detail.word) {
                DictDetail(
                    store = store,
                    entry = detail,
                    speak = speak,
                    close = { dictDetail = null },
                    onSynonym = { syn ->
                        val local = Words.byWord[syn.lowercase()]
                        val dictSyn = DictionaryData.byWord[syn.lowercase()]
                        when {
                            local != null -> {
                                dictDetail = null
                                openWord(local)
                            }
                            dictSyn != null -> dictDetail = dictSyn
                            else -> {
                                dictDetail = null
                                query = syn
                                shown = 60
                                lookupOnline(syn)
                            }
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun DictRow(store: Store, hit: DictHit, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
            .background(p.card).border(1.dp, p.border, RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 15.dp, vertical = 13.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            Modifier.width(4.dp).height(54.dp).clip(RoundedCornerShape(2.dp))
                .background(LevelColors[hit.badge] ?: Color.Gray)
        )
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    hit.displayWord, color = p.text, fontSize = 17.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(Modifier.width(9.dp))
                LevelBadge(hit.badge)
                if (store.progress[hit.displayWord]?.fav == true) {
                    Spacer(Modifier.width(7.dp))
                    LqIcon("star", Color(0xFFD9A400), 15.dp)
                }
            }
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(hit.pos, color = p.muted, fontStyle = FontStyle.Italic, fontSize = 13.5.sp)
                if (hit.ipa.isNotBlank()) {
                    Spacer(Modifier.width(9.dp))
                    Text(
                        hit.ipa, color = p.accent, fontFamily = Mono,
                        fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Spacer(Modifier.height(3.dp))
            Text(
                hit.def, color = p.muted, fontSize = 13.5.sp, lineHeight = 19.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/* ───────────────── Dictionary-only entry detail sheet ───────────────── */

@Composable
private fun DictDetail(
    store: Store,
    entry: DictEntry,
    speak: (String, Float) -> Unit,
    close: () -> Unit,
    onSynonym: (String) -> Unit
) {
    val p = LocalPalette.current
    @Suppress("UNUSED_EXPRESSION") store.version
    val prog = store.progress[entry.word]
    val asWord = remember(entry.word) { entry.toWord() }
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
                LevelBadge("DICT")
                Spacer(Modifier.width(10.dp))
                Text(
                    "DICTIONARY", color = p.muted, fontFamily = Mono,
                    fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp
                )
            }
            val fav = prog?.fav == true
            Box(
                Modifier.size(38.dp).clickable {
                    val nowFav = store.toggleDictFav(entry)
                    store.toast = if (nowFav) "Saved to favorites" else "Removed from favorites"
                },
                contentAlignment = Alignment.Center
            ) { LqIcon("star", if (fav) Color(0xFFD9A400) else p.muted, 25.dp) }
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            DashedEmoji(asWord.emoji, 118.dp, 64)
        }
        Spacer(Modifier.height(12.dp))
        Text(
            entry.word, color = p.text, fontSize = 40.sp, lineHeight = 44.sp,
            fontWeight = FontWeight.ExtraBold, letterSpacing = (-1.1).sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(entry.pos, color = p.muted, fontStyle = FontStyle.Italic, fontSize = 14.5.sp)
            if (entry.ipa.isNotBlank()) {
                Spacer(Modifier.width(11.dp))
                Text(
                    entry.ipa, color = p.accent, fontFamily = Mono,
                    fontSize = 15.sp, fontWeight = FontWeight.SemiBold
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            AudioButton("Listen", main = true) { speak(entry.word, 1f) }
            Spacer(Modifier.width(10.dp))
            AudioButton("Slow", main = false) { speak(entry.word, 0.55f) }
        }
        Spacer(Modifier.height(20.dp))
        Text(entry.def, color = p.text, fontSize = 21.sp, lineHeight = 29.sp, fontWeight = FontWeight.Bold)
        if (entry.syn.isNotEmpty()) {
            Spacer(Modifier.height(13.dp))
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                entry.syn.forEach { s ->
                    SynonymChip(s) { onSynonym(s) }
                }
            }
        }
        if (entry.ex.isNotBlank()) {
            Spacer(Modifier.height(18.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(p.border))
            Spacer(Modifier.height(14.dp))
            Text(
                "EXAMPLE", color = p.muted, fontFamily = Mono, fontSize = 11.sp,
                fontWeight = FontWeight.Bold, letterSpacing = 2.sp
            )
            ExampleRow(asWord, entry.ex) { speak(it, 1f) }
        }
        Spacer(Modifier.height(14.dp))
        val statusText = when {
            prog == null -> "STATUS: DICTIONARY WORD — NOT IN STUDY YET"
            prog.due <= System.currentTimeMillis() -> "STATUS: ${prog.status.uppercase()} · DUE NOW"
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
                prog.due <= System.currentTimeMillis() -> "In study · due now"
                prog.status == "mastered" -> "Review again"
                else -> "Study sooner · make due"
            },
            BtnKind.Primary,
            icon = if (prog == null) "plus" else "layers",
            modifier = Modifier.fillMaxWidth()
        ) {
            store.addDictToStudy(entry)
            store.toast = "Added to study — due now"
        }
        Spacer(Modifier.height(10.dp))
        LqButton("Close", BtnKind.Ghost, modifier = Modifier.fillMaxWidth()) { close() }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun OnlineEntryCard(
    entry: OnlineEntry,
    speak: (String, Float) -> Unit,
    onSynonym: (String) -> Unit
) {
    val p = LocalPalette.current
    CardBox(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LqIcon("globe", p.muted, 15.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    "ONLINE DICTIONARY", color = p.muted, fontFamily = Mono,
                    fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                entry.word, color = p.text, fontSize = 32.sp, lineHeight = 36.sp,
                fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.8).sp
            )
            if (!entry.phonetic.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    entry.phonetic, color = p.accent, fontFamily = Mono,
                    fontSize = 15.sp, fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.height(14.dp))
            Row {
                AudioButton("Listen", main = true) { speak(entry.word, 1f) }
                Spacer(Modifier.width(10.dp))
                AudioButton("Slow", main = false) { speak(entry.word, 0.55f) }
            }

            entry.meanings.forEach { meaning ->
                Spacer(Modifier.height(18.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(p.border))
                Spacer(Modifier.height(12.dp))
                Text(
                    meaning.partOfSpeech.uppercase(), color = p.accent, fontFamily = Mono,
                    fontSize = 11.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp
                )
                meaning.definitions.forEachIndexed { i, def ->
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.Top) {
                        Text(
                            "${i + 1}.", color = p.muted, fontFamily = Mono,
                            fontSize = 14.sp, fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                def.definition, color = p.text,
                                fontSize = 16.sp, lineHeight = 23.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (!def.example.isNullOrBlank()) {
                                Spacer(Modifier.height(5.dp))
                                Row(verticalAlignment = Alignment.Top) {
                                    Box(
                                        Modifier.size(30.dp).clip(RoundedCornerShape(5.dp))
                                            .background(p.card)
                                            .border(1.5.dp, p.border, RoundedCornerShape(5.dp))
                                            .clickable { speak(def.example, 1f) },
                                        contentAlignment = Alignment.Center
                                    ) { LqIcon("volume", p.text, 14.dp) }
                                    Spacer(Modifier.width(9.dp))
                                    Text(
                                        "“${def.example}”", color = p.muted,
                                        fontSize = 14.5.sp, lineHeight = 21.sp,
                                        fontStyle = FontStyle.Italic
                                    )
                                }
                            }
                            if (def.synonyms.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    def.synonyms.forEach { syn ->
                                        SynonymChip(syn) { onSynonym(syn) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SynonymChip(text: String, onClick: (() -> Unit)?) {
    val p = LocalPalette.current
    var modifier = Modifier.clip(RoundedCornerShape(999.dp))
        .border(1.dp, if (onClick != null) p.accent else p.border, RoundedCornerShape(999.dp))
    if (onClick != null) modifier = modifier.clickable { onClick() }
    Box(modifier.padding(horizontal = 13.dp, vertical = 5.dp)) {
        Text(
            text,
            color = if (onClick != null) p.accent else p.muted,
            fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold
        )
    }
}
