package com.lexiquest.vocab

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/* Editorial paper design: cream grid, ink type, coral accent, yellow
   highlights, monospace labels, hairline rules, flat panels. */

data class Palette(
    val dark: Boolean,
    val accent: Color,
    val bg: Color,
    val paper: Color,
    val card: Color,
    val panel: Color,
    val panel2: Color,
    val panelText: Color,
    val panelMuted: Color,
    val text: Color,
    val muted: Color,
    val border: Color,
    val ink: Color,
    val good: Color,
    val goodBg: Color,
    val bad: Color,
    val badBg: Color,
    val warn: Color,
    val grid: Color
)

val Yellow = Color(0xFFFFD21F)
val BrandBlue = Color(0xFF1D9BBF)
val LevelColors = mapOf(
    "A1" to Color(0xFF177A45), "A2" to Color(0xFF0F7D7E), "B1" to Color(0xFF1D6FC1),
    "B2" to Color(0xFF4F46C8), "C1" to Color(0xFF7C3FBF), "C2" to Color(0xFFD63A2A)
)

fun palette(dark: Boolean, accentName: String): Palette {
    val accent = when (accentName) {
        "teal" -> Color(0xFF1D7FB8)
        "sunset" -> Color(0xFFE86A10)
        "rose" -> Color(0xFFD6336C)
        "violet" -> Color(0xFF7048C9)
        else -> Color(0xFFF04E36)
    }
    return if (!dark) Palette(
        dark = false, accent = accent,
        bg = Color(0xFFF6F3EA), paper = Color(0xFFFBF9F2), card = Color(0xFFFFFDF6),
        panel = Color(0xFF171713), panel2 = Color(0xFF23231E),
        panelText = Color(0xFFF6F3EA), panelMuted = Color(0xFFB3AC99),
        text = Color(0xFF16150F), muted = Color(0xFF6F6A5A),
        border = Color(0xFFDDD5C2), ink = Color(0xFF16150F),
        good = Color(0xFF177A45), goodBg = Color(0xFFE2F2E6),
        bad = Color(0xFFD63A2A), badBg = Color(0xFFFBE7E2),
        warn = Color(0xFFB96F06), grid = Color(0x0E16150F)
    ) else Palette(
        dark = true, accent = accent,
        bg = Color(0xFF131311), paper = Color(0xFF171714), card = Color(0xFF1C1C18),
        panel = Color(0xFF0C0C0A), panel2 = Color(0xFF1E1E19),
        panelText = Color(0xFFF2EFE2), panelMuted = Color(0xFFA29A86),
        text = Color(0xFFF2EFE2), muted = Color(0xFFA29A86),
        border = Color(0xFF35332A), ink = Color(0xFFF2EFE2),
        good = Color(0xFF3CB371), goodBg = Color(0xFF17301F),
        bad = Color(0xFFFF6A55), badBg = Color(0xFF3A1D17),
        warn = Color(0xFFE8A33D), grid = Color(0x0DF2EFE2)
    )
}

val LocalPalette = compositionLocalOf { palette(false, "indigo") }
val Mono = FontFamily.Monospace

@Composable
fun GridBackground(p: Palette) {
    Canvas(Modifier.fillMaxSize()) {
        val step = 54.dp.toPx()
        var x = step
        while (x < size.width) {
            drawLine(p.grid, Offset(x, 0f), Offset(x, size.height), 1f)
            x += step
        }
        var y = step
        while (y < size.height) {
            drawLine(p.grid, Offset(0f, y), Offset(size.width, y), 1f)
            y += step
        }
    }
}

@Composable
fun LogoBars(height: Dp = 24.dp) {
    Canvas(Modifier.size(width = 27.dp, height = height)) {
        val colors = listOf(Color(0xFFF04E36), BrandBlue, Yellow)
        val barW = size.width / 3.6f
        val skew = size.height * 0.22f
        colors.forEachIndexed { i, c ->
            val left = i * (barW + 3.dp.toPx() * 0.6f)
            val path = Path().apply {
                moveTo(left + skew, 0f)
                lineTo(left + skew + barW, 0f)
                lineTo(left + barW, size.height)
                lineTo(left, size.height)
                close()
            }
            drawPath(path, c)
        }
    }
}

@Composable
fun Eyebrow(icon: String, text: String) {
    val p = LocalPalette.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        LqIcon(icon, p.muted, 17.dp)
        Spacer(Modifier.width(9.dp))
        Text(
            text, color = p.muted, fontFamily = Mono, fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold, letterSpacing = 2.2.sp
        )
    }
}

@Composable
fun DisplayTitle(line1: String, line2: String, small: Boolean = false) {
    val p = LocalPalette.current
    Column {
        Text(
            line1, color = p.text, fontSize = if (small) 42.sp else 56.sp,
            lineHeight = if (small) 44.sp else 57.sp,
            fontWeight = FontWeight.ExtraBold, letterSpacing = (-1.4).sp
        )
        Text(
            line2, color = p.accent, fontSize = if (small) 42.sp else 56.sp,
            lineHeight = if (small) 44.sp else 57.sp,
            fontWeight = FontWeight.ExtraBold, letterSpacing = (-1.4).sp
        )
    }
}

/**
 * Big display word that auto-shrinks to fit its width on one line, so long
 * words ("groundbreaking") are never clipped at the card edge. Measures the
 * text at [maxFontSize] and scales down proportionally; only if that would
 * go below [minFontSize] (very long phrases) does it wrap to two lines.
 */
@Composable
fun FitWordText(
    text: String,
    maxFontSize: TextUnit,
    color: Color,
    modifier: Modifier = Modifier,
    textAlign: TextAlign = TextAlign.Center,
    minFontSize: TextUnit = 17.sp
) {
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier) {
        val maxWidthPx = constraints.maxWidth
        val measuredWidth = remember(text, maxFontSize) {
            measurer.measure(
                text = text,
                style = TextStyle(
                    fontSize = maxFontSize,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (maxFontSize.value * -0.028f).sp
                ),
                softWrap = false,
                maxLines = 1
            ).size.width
        }
        val scale = if (measuredWidth > 0 && maxWidthPx > 0) {
            minOf(1f, maxWidthPx.toFloat() / measuredWidth)
        } else 1f
        val fitted = maxFontSize.value * scale
        val wrap = fitted < minFontSize.value
        val size = if (wrap) minFontSize else fitted.sp
        Text(
            text,
            color = color,
            fontSize = size,
            lineHeight = (size.value * 1.1f).sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (size.value * -0.028f).sp,
            textAlign = textAlign,
            maxLines = if (wrap) 2 else 1,
            softWrap = wrap,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun SectionTitle(no: String, title: String) {
    val p = LocalPalette.current
    Column(Modifier.padding(top = 30.dp, bottom = 14.dp)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(p.border))
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(no, color = p.accent, fontFamily = Mono, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(12.dp))
            Text(title, color = p.text, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.4).sp)
        }
    }
}

enum class BtnKind { Primary, Accent, Ghost, OutlineLight, Danger, Ink }

@Composable
fun LqButton(
    text: String,
    kind: BtnKind = BtnKind.Ghost,
    icon: String? = null,
    modifier: Modifier = Modifier,
    badge: String? = null,
    onClick: () -> Unit
) {
    val p = LocalPalette.current
    val (bg, fg, borderColor) = when (kind) {
        BtnKind.Primary -> Triple(Yellow, Color(0xFF16150F), Yellow)
        BtnKind.Accent -> Triple(p.accent, Color.White, p.accent)
        BtnKind.Ghost -> Triple(p.card, p.text, p.ink)
        BtnKind.OutlineLight -> Triple(Color.Transparent, p.panelText, Color(0xFF55534A))
        BtnKind.Danger -> Triple(Color.Transparent, p.bad, p.bad)
        BtnKind.Ink -> Triple(p.ink, p.bg, p.ink)
    }
    Row(
        modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .border(1.5.dp, borderColor, RoundedCornerShape(6.dp))
            .clickable { onClick() }
            .padding(horizontal = 18.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            LqIcon(icon, fg, 17.dp)
            Spacer(Modifier.width(8.dp))
        }
        Text(text, color = fg, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
        if (badge != null) {
            Spacer(Modifier.width(9.dp))
            Box(
                Modifier.clip(RoundedCornerShape(3.dp)).background(Color(0xFF16150F))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(badge, color = Yellow, fontFamily = Mono, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun LqChip(label: String, active: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(
        Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (active) p.ink else p.card)
            .border(1.5.dp, if (active) p.ink else p.border, RoundedCornerShape(999.dp))
            .clickable { onClick() }
            .padding(horizontal = 15.dp, vertical = 8.dp)
    ) {
        Text(
            label, color = if (active) p.bg else p.text,
            fontFamily = Mono, fontSize = 12.5.sp, fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun LevelBadge(level: String) {
    Box(
        Modifier.clip(RoundedCornerShape(3.dp))
            .background(LevelColors[level] ?: Color.Gray)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(level, color = Color.White, fontFamily = Mono, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
fun DashedEmoji(emoji: String, boxSize: Dp, fontSize: Int) {
    val p = LocalPalette.current
    Box(
        Modifier
            .size(boxSize)
            .clip(RoundedCornerShape(8.dp))
            .background(p.paper)
            .drawBehind {
                drawRoundRect(
                    color = p.border,
                    style = Stroke(
                        width = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 7f))
                    ),
                    cornerRadius = CornerRadius(8.dp.toPx())
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Text(emoji, fontSize = fontSize.sp, textAlign = TextAlign.Center)
    }
}

@Composable
fun LqProgress(fraction: Float, color: Color, track: Color, height: Dp = 7.dp) {
    Box(
        Modifier.fillMaxWidth().height(height)
            .clip(RoundedCornerShape(2.dp)).background(track)
    ) {
        Box(
            Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(height)
                .clip(RoundedCornerShape(2.dp)).background(color)
        )
    }
}

@Composable
fun CardBox(
    modifier: Modifier = Modifier,
    borderColor: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val p = LocalPalette.current
    var m = modifier
        .clip(RoundedCornerShape(8.dp))
        .background(p.card)
        .border(1.dp, borderColor ?: p.border, RoundedCornerShape(8.dp))
    if (onClick != null) m = m.clickable { onClick() }
    Box(m) { content() }
}

@Composable
fun AudioButton(label: String, main: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (main) p.ink else p.card)
            .border(1.5.dp, p.ink, RoundedCornerShape(6.dp))
            .clickable { onClick() }
            .padding(horizontal = 18.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LqIcon(if (main) "volume" else "gauge", if (main) p.bg else p.text, 17.dp)
        Spacer(Modifier.width(8.dp))
        Text(label, color = if (main) p.bg else p.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun WordMeta(w: Word, center: Boolean = true) {
    val p = LocalPalette.current
    Row(
        horizontalArrangement = if (center) Arrangement.Center else Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically,
        modifier = if (center) Modifier.fillMaxWidth() else Modifier
    ) {
        Text(w.pos, color = p.muted, fontStyle = FontStyle.Italic, fontSize = 14.5.sp)
        Spacer(Modifier.width(11.dp))
        Text(w.ipa, color = p.accent, fontFamily = Mono, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun ExampleRow(w: Word, example: String, compact: Boolean = false, dense: Boolean = false, speak: (String) -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.padding(vertical = if (dense) 3.dp else if (compact) 4.dp else 7.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            Modifier.size(if (dense) 24.dp else if (compact) 28.dp else 34.dp).clip(RoundedCornerShape(5.dp))
                .background(p.card).border(1.5.dp, p.border, RoundedCornerShape(5.dp))
                .clickable { speak(example) },
            contentAlignment = Alignment.Center
        ) { LqIcon("volume", p.text, if (compact) 13.dp else 15.dp) }
        Spacer(Modifier.width(if (compact) 9.dp else 11.dp))
        Text(
            highlighted(example, w.word, p.accent),
            color = p.text,
            fontSize = if (dense) 14.sp else if (compact) 15.sp else 16.5.sp,
            lineHeight = if (dense) 18.sp else if (compact) 20.sp else 24.sp
        )
    }
}

fun highlighted(sentence: String, word: String, accent: Color): androidx.compose.ui.text.AnnotatedString {
    val builder = androidx.compose.ui.text.AnnotatedString.Builder()
    val regex = Regex("\\b" + Regex.escape(word) + "\\b", RegexOption.IGNORE_CASE)
    var last = 0
    for (m in regex.findAll(sentence)) {
        builder.append(sentence.substring(last, m.range.first))
        builder.pushStyle(
            androidx.compose.ui.text.SpanStyle(color = accent, fontWeight = FontWeight.ExtraBold)
        )
        builder.append(m.value)
        builder.pop()
        last = m.range.last + 1
    }
    builder.append(sentence.substring(last))
    return builder.toAnnotatedString()
}


/** Editorial toggle switch (ink track, paper knob) matching LqChip style. */
@Composable
fun LqToggle(checked: Boolean, onToggle: (Boolean) -> Unit) {
    val p = LocalPalette.current
    Box(
        Modifier
            .size(width = 56.dp, height = 32.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(if (checked) p.ink else p.card)
            .border(1.5.dp, if (checked) p.ink else p.border, RoundedCornerShape(999.dp))
            .clickable { onToggle(!checked) }
            .padding(3.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(
            Modifier.size(24.dp).clip(RoundedCornerShape(999.dp))
                .background(if (checked) Yellow else p.muted)
        )
    }
}
