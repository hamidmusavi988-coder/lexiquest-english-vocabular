package com.lexiquest.vocab

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import java.util.Locale

/** All ML Kit on-device languages except English, sorted by display name. */
fun translateLanguages(): List<Pair<String, String>> =
    TranslateLanguage.getAllLanguages()
        .filter { it != TranslateLanguage.ENGLISH }
        .map { code ->
            val name = Locale(code).getDisplayLanguage(Locale.ENGLISH)
                .replaceFirstChar { it.uppercase() }
            code to name.ifEmpty { code }
        }
        .sortedBy { it.second }

fun languageName(code: String): String =
    Locale(code).getDisplayLanguage(Locale.ENGLISH)
        .replaceFirstChar { it.uppercase() }.ifEmpty { code }

/**
 * Translate a word's meaning into the user's language with ML Kit
 * on-device translation. First use per language downloads a ~30 MB
 * language pack (needs internet once); after that it works offline.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TranslateMeaning(store: Store, definition: String, example: String) {
    val p = LocalPalette.current
    @Suppress("UNUSED_EXPRESSION") store.version
    var picking by remember { mutableStateOf(false) }
    var status by remember(definition) { mutableStateOf("") } // "" | loading | error
    var translatedDef by remember(definition) { mutableStateOf<String?>(null) }
    var translatedEx by remember(definition) { mutableStateOf<String?>(null) }
    val lang = store.translateLang

    fun runTranslate(code: String) {
        status = "loading"
        translatedDef = null
        translatedEx = null
        val options = TranslatorOptions.Builder()
            .setSourceLanguage(TranslateLanguage.ENGLISH)
            .setTargetLanguage(code)
            .build()
        val translator = Translation.getClient(options)
        translator.downloadModelIfNeeded(DownloadConditions.Builder().build())
            .addOnSuccessListener {
                translator.translate(definition)
                    .addOnSuccessListener { def ->
                        translatedDef = def
                        status = ""
                        if (example.isNotBlank()) {
                            translator.translate(example)
                                .addOnSuccessListener { ex -> translatedEx = ex }
                        }
                    }
                    .addOnFailureListener { status = "error" }
            }
            .addOnFailureListener { status = "error" }
    }

    Column(Modifier.fillMaxWidth()) {
        LqButton(
            when {
                status == "loading" -> "Translating…"
                lang.isEmpty() -> "Translate meaning"
                translatedDef != null -> "Translated to ${languageName(lang)}"
                else -> "Translate to ${languageName(lang)}"
            },
            BtnKind.Ghost,
            icon = "globe",
            modifier = Modifier.fillMaxWidth()
        ) {
            if (lang.isEmpty()) picking = !picking
            else if (status != "loading") runTranslate(lang)
        }
        if (lang.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(
                "Change language",
                color = p.accent, fontFamily = Mono, fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { picking = !picking }.padding(vertical = 4.dp)
            )
        }
        if (picking) {
            Spacer(Modifier.height(8.dp))
            Text(
                "YOUR LANGUAGE · FIRST USE DOWNLOADS A SMALL PACK, THEN WORKS OFFLINE",
                color = p.muted, fontFamily = Mono, fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold, letterSpacing = 1.sp
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                translateLanguages().forEach { (code, name) ->
                    val selected = code == lang
                    Box(
                        Modifier.clip(RoundedCornerShape(999.dp))
                            .border(1.dp, if (selected) p.accent else p.border, RoundedCornerShape(999.dp))
                            .clickable {
                                store.translateLang = code
                                store.touch()
                                picking = false
                                runTranslate(code)
                            }
                            .padding(horizontal = 13.dp, vertical = 6.dp)
                    ) {
                        Text(
                            name,
                            color = if (selected) p.accent else p.text,
                            fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
        if (status == "error") {
            Spacer(Modifier.height(8.dp))
            Text(
                "Translation failed — check your internet for the first download, then try again.",
                color = p.bad, fontSize = 13.5.sp, lineHeight = 19.sp
            )
        }
        translatedDef?.let { def ->
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                    .border(1.dp, p.border, RoundedCornerShape(8.dp))
                    .padding(14.dp)
            ) {
                Column {
                    Text(
                        languageName(lang).uppercase(),
                        color = p.muted, fontFamily = Mono, fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(def, color = p.text, fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
                    translatedEx?.let { ex ->
                        Spacer(Modifier.height(8.dp))
                        Text(ex, color = p.muted, fontSize = 14.5.sp, lineHeight = 21.sp)
                    }
                }
            }
        }
    }
}
