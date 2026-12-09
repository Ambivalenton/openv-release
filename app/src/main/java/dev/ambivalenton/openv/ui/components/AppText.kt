// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * Ordinary app text keeps the theme's full size. In a narrow cell, fit a short word whole before
 * Android falls back to breaking it between letters. Long compounds and intentional ellipses
 * retain the surrounding layout's wrapping and overflow policy.
 */
@Composable
fun AppText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    autoSize: TextAutoSize? = null,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
    style: TextStyle = LocalTextStyle.current,
) {
    val fitting = autoSize ?: wordAutoSize(text, fontSize, style, softWrap, maxLines)
    Text(text, modifier, color, fitting, fontSize, fontStyle, fontWeight, fontFamily, letterSpacing,
        textDecoration, textAlign, lineHeight, overflow, softWrap, maxLines, minLines,
        onTextLayout = onTextLayout, style = style.copy(hyphens = Hyphens.None))
}

/** Styled passages, inline clocks and linked annotations keep Material's inline-content handling. */
@Composable
fun AppText(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    autoSize: TextAutoSize? = null,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    inlineContent: Map<String, InlineTextContent> = emptyMap(),
    onTextLayout: (TextLayoutResult) -> Unit = {},
    style: TextStyle = LocalTextStyle.current,
) {
    val fitting = autoSize ?: wordAutoSize(text.text, fontSize, style, softWrap, maxLines)
        .takeIf { inlineContent.isEmpty() && text.spanStyles.none { it.item.fontSize != TextUnit.Unspecified } }
    Text(text, modifier, color, fitting, fontSize, fontStyle, fontWeight, fontFamily, letterSpacing,
        textDecoration, textAlign, lineHeight, overflow, softWrap, maxLines, minLines,
        inlineContent, onTextLayout, style.copy(hyphens = Hyphens.None))
}

private fun wordAutoSize(text: String, fontSize: TextUnit, style: TextStyle, softWrap: Boolean, maxLines: Int): TextAutoSize? {
    val size = fontSize.takeIf { it.isSp } ?: style.fontSize.takeIf { it.isSp } ?: return null
    val singleWord = text.length <= SHORT_WORD_LIMIT && text.any(Char::isLetterOrDigit) && text.none(Char::isWhitespace)
    return if (singleWord || softWrap && maxLines > 1) KeepWordsTogether(size.value, singleWord) else null
}

private const val SHORT_WORD_LIMIT = 18

private data class KeepWordsTogether(val preferred: Float, val singleWord: Boolean) : TextAutoSize {
    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit {
        fun fits(sp: Float): Boolean {
            val layout = performLayout(constraints, text, sp.sp)
            if (singleWord) return layout.lineCount <= 1 && !layout.hasVisualOverflow && !layout.isLineEllipsized(0)
            return breaksOnlyBetweenWords(layout, SHORT_WORD_LIMIT)
        }
        if (!constraints.hasBoundedWidth || fits(preferred)) return preferred.sp
        val floor = minOf(preferred, maxOf(8f, preferred * .62f))
        if (!fits(floor)) return preferred.sp
        var low = 0
        var high = ((preferred - floor) * 4).toInt()
        while (low < high) {
            val middle = (low + high + 1) / 2
            if (fits(floor + middle / 4f)) low = middle else high = middle - 1
        }
        return (floor + low / 4f).sp
    }
}
