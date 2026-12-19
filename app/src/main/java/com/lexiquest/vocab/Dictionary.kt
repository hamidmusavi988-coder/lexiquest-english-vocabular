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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
        conn.setRequestProperty("User-Agent", "LexiQuest Android")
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

private data class DictIndex(val word: Word, val lower: String, val blob: String)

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

    // Precomputed lowercase index, sorted A–Z once. Filtering 18,000 short
    // strings per keystroke is fast; rendering is capped incrementally.
    val index = remember {
        Words.all.map { w ->
            DictIndex(
                word = w,
                lower = w.word.lowercase(),
                blob = (w.def + " " + w.syn.joinToString(" ") + " " + w.cat).lowercase()
            )
        }.sortedBy { it.lower }
    }

    val q = query.trim().lowercase()
    val filtered = remember(q, letter) {
        val byLetter = if (letter == null) index
        else index.filter { it.lower.startsWith(letter!!.lowercaseChar()) }
        if (q.isEmpty()) {
            byLetter.map { it.word }
        } else {
            val prefix = mutableListOf<Word>()
            val contains = mutableListOf<Word>()
            val other = mutableListOf<Word>()
            for (entry in byLetter) {
                when {
                    entry.lower.startsWith(q) -> prefix.add(entry.word)
                    entry.lower.contains(q) -> contains.add(entry.word)
                    entry.blob.contains(q) -> other.add(entry.word)
                }
            }
            prefix + contains + other
        }
    }
    val exactMatch = remember(q) {
        if (q.isEmpty()) null
        else Words.byWord[q] ?: Words.all.firstOrNull { it.word.equals(q, ignoreCase = true) }
    }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 24.dp)
    ) {
        Eyebrow("dict", "DICTIONARY · 18,000 WORDS")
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
            placeholder = { Text("Search 18,000 words…", color = p.muted) },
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
                if (exactMatch != null) openWord(exactMatch) else lookupOnline(query)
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

        // Online fallback for words outside the dataset
        if (q.isNotEmpty() && exactMatch == null) {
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
                            if (local != null) {
                                openWord(local)
                            } else {
                                query = syn
                                shown = 60
                                lookupOnline(syn)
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
                                "“${query.trim()}” isn't in LexiQuest.",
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
                    "No LexiQuest word matches “${query.trim()}”. Try the online lookup above."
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
                filtered.take(shown).forEach { w ->
                    DictRow(store, w) { openWord(w) }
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
private fun DictRow(store: Store, w: Word, onClick: () -> Unit) {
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
                .background(LevelColors[w.level] ?: Color.Gray)
        )
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    w.word, color = p.text, fontSize = 17.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(Modifier.width(9.dp))
                LevelBadge(w.level)
                if (store.prog(w)?.fav == true) {
                    Spacer(Modifier.width(7.dp))
                    LqIcon("star", Color(0xFFD9A400), 15.dp)
                }
            }
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(w.pos, color = p.muted, fontStyle = FontStyle.Italic, fontSize = 13.5.sp)
                Spacer(Modifier.width(9.dp))
                Text(
                    w.ipa, color = p.accent, fontFamily = Mono,
                    fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.height(3.dp))
            Text(
                w.def, color = p.muted, fontSize = 13.5.sp, lineHeight = 19.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
        }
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
