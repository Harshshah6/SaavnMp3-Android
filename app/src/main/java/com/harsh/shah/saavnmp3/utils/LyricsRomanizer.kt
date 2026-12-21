package com.harsh.shah.saavnmp3.utils

/**
 * Offline script-to-Latin (Hinglish) transliterator for synchronized lyrics.
 *
 * Converts Devanagari (Hindi / Marathi) and Gurmukhi (Punjabi) lines into readable Latin
 * pronunciation without network calls so non-native readers can sing along immediately.
 */
object LyricsRomanizer {

    private val DEVANAGARI_RANGE = '\u0900'..'\u097F'
    private val GURMUKHI_RANGE = '\u0A00'..'\u0A7F'
    private const val DEV_VIRAMA = '\u094D'
    private const val GUR_VIRAMA = '\u0A4D'
    private const val GUR_ADDAK = '\u0A71'

    private val devVowels = mapOf(
        '\u0905' to "a", '\u0906' to "aa", '\u0907' to "i", '\u0908' to "ee",
        '\u0909' to "u", '\u090A' to "oo", '\u090B' to "ri", '\u090F' to "e",
        '\u0910' to "ai", '\u0913' to "o", '\u0914' to "au",
        '\u090D' to "ae", '\u0911' to "o", '\u0972' to "a"
    )

    private val devMatras = mapOf(
        '\u093E' to "a", '\u093F' to "i", '\u0940' to "ee", '\u0941' to "u",
        '\u0942' to "oo", '\u0943' to "ri", '\u0947' to "e", '\u0948' to "ai",
        '\u094B' to "o", '\u094C' to "au", '\u0945' to "ae", '\u0949' to "o",
        '\u094A' to "o", '\u0946' to "e"
    )

    private val devConsonants = mapOf(
        '\u0915' to "k", '\u0916' to "kh", '\u0917' to "g", '\u0918' to "gh", '\u0919' to "ng",
        '\u091A' to "ch", '\u091B' to "chh", '\u091C' to "j", '\u091D' to "jh", '\u091E' to "ny",
        '\u091F' to "t", '\u0920' to "th", '\u0921' to "d", '\u0922' to "dh", '\u0923' to "n",
        '\u0924' to "t", '\u0925' to "th", '\u0926' to "d", '\u0927' to "dh", '\u0928' to "n",
        '\u092A' to "p", '\u092B' to "ph", '\u092C' to "b", '\u092D' to "bh", '\u092E' to "m",
        '\u092F' to "y", '\u0930' to "r", '\u0932' to "l", '\u0935' to "v",
        '\u0936' to "sh", '\u0937' to "sh", '\u0938' to "s", '\u0939' to "h",
        '\u0958' to "q", '\u0959' to "kh", '\u095A' to "gh", '\u095B' to "z",
        '\u095C' to "r", '\u095D' to "rh", '\u095E' to "f", '\u095F' to "y",
        '\u0933' to "l"
    )

    private val devNuktaMap = mapOf(
        '\u0915' to "q", '\u0916' to "kh", '\u0917' to "gh", '\u091C' to "z",
        '\u0921' to "r", '\u0922' to "rh", '\u092B' to "f", '\u092F' to "y"
    )

    private val devSigns = mapOf(
        '\u0902' to "n", '\u0901' to "n", '\u0903' to "h", '\u093D' to ""
    )

    private val gurVowels = mapOf(
        '\u0A05' to "a", '\u0A06' to "aa", '\u0A07' to "i", '\u0A08' to "ee",
        '\u0A09' to "u", '\u0A0A' to "oo", '\u0A0F' to "e", '\u0A10' to "ai",
        '\u0A13' to "o", '\u0A14' to "au", '\u0A72' to "i", '\u0A73' to "u"
    )

    private val gurMatras = mapOf(
        '\u0A3E' to "a", '\u0A3F' to "i", '\u0A40' to "ee", '\u0A41' to "u",
        '\u0A42' to "oo", '\u0A47' to "e", '\u0A48' to "ai", '\u0A4B' to "o",
        '\u0A4C' to "au"
    )

    private val gurConsonants = mapOf(
        '\u0A15' to "k", '\u0A16' to "kh", '\u0A17' to "g", '\u0A18' to "gh", '\u0A19' to "ng",
        '\u0A1A' to "ch", '\u0A1B' to "chh", '\u0A1C' to "j", '\u0A1D' to "jh", '\u0A1E' to "ny",
        '\u0A1F' to "t", '\u0A20' to "th", '\u0A21' to "d", '\u0A22' to "dh", '\u0A23' to "n",
        '\u0A24' to "t", '\u0A25' to "th", '\u0A26' to "d", '\u0A27' to "dh", '\u0A28' to "n",
        '\u0A2A' to "p", '\u0A2B' to "ph", '\u0A2C' to "b", '\u0A2D' to "bh", '\u0A2E' to "m",
        '\u0A2F' to "y", '\u0A30' to "r", '\u0A32' to "l", '\u0A35' to "v", '\u0A38' to "s",
        '\u0A39' to "h", '\u0A36' to "sh", '\u0A59' to "kh", '\u0A5A' to "gh",
        '\u0A5B' to "z", '\u0A5C' to "r", '\u0A5E' to "f", '\u0A33' to "l"
    )

    private val gurSigns = mapOf(
        '\u0A02' to "n", '\u0A70' to "n", '\u0A01' to "n", '\u0A03' to "h"
    )

    fun containsIndicScript(text: String): Boolean {
        return text.any { it in DEVANAGARI_RANGE || it in GURMUKHI_RANGE }
    }

    fun hasRomanizableLyrics(lines: List<Pair<Long, String>>): Boolean {
        return lines.any { containsIndicScript(it.second) }
    }

    fun romanize(text: String): String {
        if (!containsIndicScript(text)) return text
        val result = StringBuilder(text.length + 16)
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            when {
                ch in DEVANAGARI_RANGE -> i = appendDevanagari(text, i, result)
                ch in GURMUKHI_RANGE -> i = appendGurmukhi(text, i, result)
                else -> {
                    result.append(ch)
                    i++
                }
            }
        }
        return result.toString()
            .replace(Regex(""" {2,}"""), " ")
            .trim()
    }

    private fun appendDevanagari(text: String, start: Int, out: StringBuilder): Int {
        val ch = text[start]
        if (ch in '\u0966'..'\u096F') {
            out.append(('0'.code + (ch.code - '\u0966'.code)).toChar())
            return start + 1
        }
        devVowels[ch]?.let {
            out.append(it)
            return start + 1
        }
        devSigns[ch]?.let {
            out.append(it)
            return start + 1
        }
        val base = devConsonants[ch]
        if (base != null) {
            var idx = start + 1
            var consonant = base
            if (idx < text.length && text[idx] == '\u093C') {
                consonant = devNuktaMap[ch] ?: base
                idx++
            }
            out.append(consonant)
            return appendTrailingVowel(
                text = text,
                idx = idx,
                virama = DEV_VIRAMA,
                matras = devMatras,
                consonantCheck = { c -> devConsonants.containsKey(c) },
                wordScriptCheck = { c -> c in DEVANAGARI_RANGE },
                out = out
            )
        }
        devMatras[ch]?.let { out.append(it) }
        return start + 1
    }

    private fun appendGurmukhi(text: String, start: Int, out: StringBuilder): Int {
        val ch = text[start]
        if (ch == GUR_ADDAK && start + 1 < text.length) {
            gurConsonants[text[start + 1]]?.let { nextC ->
                out.append(nextC.first())
            }
            return start + 1
        }
        if (ch in '\u0A66'..'\u0A6F') {
            out.append(('0'.code + (ch.code - '\u0A66'.code)).toChar())
            return start + 1
        }
        gurVowels[ch]?.let {
            out.append(it)
            return start + 1
        }
        gurSigns[ch]?.let {
            out.append(it)
            return start + 1
        }
        val base = gurConsonants[ch]
        if (base != null) {
            var idx = start + 1
            var consonant = base
            if (idx < text.length && text[idx] == '\u0A3C') {
                consonant = when (ch) {
                    '\u0A38' -> "sh"
                    '\u0A1C' -> "z"
                    '\u0A2B' -> "f"
                    '\u0A16' -> "kh"
                    '\u0A17' -> "gh"
                    else -> base
                }
                idx++
            }
            out.append(consonant)
            return appendTrailingVowel(
                text = text,
                idx = idx,
                virama = GUR_VIRAMA,
                matras = gurMatras,
                consonantCheck = { c -> gurConsonants.containsKey(c) },
                wordScriptCheck = { c -> c in GURMUKHI_RANGE },
                out = out
            )
        }
        gurMatras[ch]?.let { out.append(it) }
        return start + 1
    }

    private inline fun appendTrailingVowel(
        text: String,
        idx: Int,
        virama: Char,
        matras: Map<Char, String>,
        consonantCheck: (Char) -> Boolean,
        wordScriptCheck: (Char) -> Boolean,
        out: StringBuilder
    ): Int {
        if (idx >= text.length) return idx
        val next = text[idx]
        return when {
            next == virama -> idx + 1
            matras.containsKey(next) -> {
                out.append(matras[next])
                idx + 1
            }
            else -> {
                // Schwa deletion at word ends when the next character is outside the word
                val isWordEnd = !wordScriptCheck(next)
                val nextIsJoinerOrSign = next == '\u0902' || next == '\u0901' || next == '\u0A02' || next == '\u0A70'
                if (!isWordEnd && (consonantCheck(next) || nextIsJoinerOrSign)) {
                    out.append('a')
                }
                idx
            }
        }
    }
}
