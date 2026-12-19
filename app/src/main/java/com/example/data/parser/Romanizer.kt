package com.example.data.parser

import android.icu.text.Transliterator
import android.os.Build
import java.util.Locale

/**
 * Converts non-Latin / foreign-script lyric lines (Korean, Japanese, Chinese, Cyrillic,
 * Greek, Arabic, Hebrew, Hindi/Devanagari, Thai, etc.) into readable Latin romanization.
 *
 * Returns `null` for English and other Latin-script lines so no redundant subtitle is shown.
 */
object Romanizer {

    // Cached Android ICU transliterators (API 29+)
    private val icuAnyLatin: Transliterator? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { Transliterator.getInstance("Any-Latin; Latin-ASCII") }.getOrNull()
                ?: runCatching { Transliterator.getInstance("Any-Latin") }.getOrNull()
        } else null
    }

    private val icuHanLatin: Transliterator? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { Transliterator.getInstance("Han-Latin; Latin-ASCII") }.getOrNull()
                ?: runCatching { Transliterator.getInstance("Han-Latin") }.getOrNull()
        } else null
    }

    // Revised Romanization of Korean Jamo tables
    private val KO_CHOSEONG = arrayOf(
        "g", "kk", "n", "d", "tt", "r", "m", "b", "pp",
        "s", "ss", "", "j", "jj", "ch", "k", "t", "p", "h",
    )
    private val KO_JUNGSEONG = arrayOf(
        "a", "ae", "ya", "yae", "eo", "e", "yeo", "ye", "o", "wa",
        "wae", "oe", "yo", "u", "wo", "we", "wi", "yu", "eu", "ui", "i",
    )
    private val KO_JONGSEONG = arrayOf(
        "", "k", "k", "k", "n", "n", "n", "t", "l", "k", "m", "l",
        "l", "l", "p", "l", "m", "p", "p", "t", "t", "ng", "t", "t", "k", "t", "p", "t",
    )
    // Used when followed by a vowel-initial syllable (ㅇ) for smoother lyric pronunciation
    private val KO_JONGSEONG_LIAISON = arrayOf(
        "", "g", "kk", "gs", "n", "nj", "nh", "d", "r", "rg", "rm", "rb",
        "rs", "rt", "rp", "rh", "m", "b", "bs", "s", "ss", "ng", "j", "ch", "k", "t", "p", "h",
    )

    // Japanese Hiragana / Katakana Hepburn tables (digraphs checked before single chars)
    private val JA_DIGRAPHS = mapOf(
        "きゃ" to "kya", "きゅ" to "kyu", "きょ" to "kyo",
        "しゃ" to "sha", "しゅ" to "shu", "しょ" to "sho",
        "ちゃ" to "cha", "ちゅ" to "chu", "ちょ" to "cho",
        "にゃ" to "nya", "にゅ" to "nyu", "にょ" to "nyo",
        "ひゃ" to "hya", "ひゅ" to "hyu", "ひょ" to "hyo",
        "みゃ" to "mya", "みゅ" to "myu", "みょ" to "myo",
        "りゃ" to "rya", "りゅ" to "ryu", "りょ" to "ryo",
        "ぎゃ" to "gya", "ぎゅ" to "gyu", "ぎょ" to "gyo",
        "じゃ" to "ja", "じゅ" to "ju", "じょ" to "jo",
        "ぢゃ" to "ja", "ぢゅ" to "ju", "ぢょ" to "jo",
        "びゃ" to "bya", "びゅ" to "byu", "びょ" to "byo",
        "ぴゃ" to "pya", "ぴゅ" to "pyu", "ぴょ" to "pyo",
        "ふぁ" to "fa", "ふぃ" to "fi", "ふぇ" to "fe", "ふぉ" to "fo",
        "てぃ" to "ti", "でぃ" to "di", "とぅ" to "tu", "どぅ" to "du",
        "うぃ" to "wi", "うぇ" to "we", "うぉ" to "wo",
        "ゔぁ" to "va", "ゔぃ" to "vi", "ゔぇ" to "ve", "ゔぉ" to "vo",
    )

    private val JA_SINGLES = mapOf(
        'あ' to "a", 'い' to "i", 'う' to "u", 'え' to "e", 'お' to "o",
        'か' to "ka", 'き' to "ki", 'く' to "ku", 'け' to "ke", 'こ' to "ko",
        'さ' to "sa", 'し' to "shi", 'す' to "su", 'せ' to "se", 'そ' to "so",
        'た' to "ta", 'ち' to "chi", 'つ' to "tsu", 'て' to "te", 'と' to "to",
        'な' to "na", 'に' to "ni", 'ぬ' to "nu", 'ね' to "ne", 'の' to "no",
        'は' to "ha", 'ひ' to "hi", 'ふ' to "fu", 'へ' to "he", 'ほ' to "ho",
        'ま' to "ma", 'み' to "mi", 'む' to "mu", 'め' to "me", 'も' to "mo",
        'や' to "ya", 'ゆ' to "yu", 'よ' to "yo",
        'ら' to "ra", 'り' to "ri", 'る' to "ru", 'れ' to "re", 'ろ' to "ro",
        'わ' to "wa", 'ゐ' to "wi", 'ゑ' to "we", 'を' to "o", 'ん' to "n",
        'が' to "ga", 'ぎ' to "gi", 'ぐ' to "gu", 'げ' to "ge", 'ご' to "go",
        'ざ' to "za", 'じ' to "ji", 'ず' to "zu", 'ぜ' to "ze", 'ぞ' to "zo",
        'だ' to "da", 'ぢ' to "ji", 'づ' to "zu", 'で' to "de", 'ど' to "do",
        'ば' to "ba", 'び' to "bi", 'ぶ' to "bu", 'べ' to "be", 'ぼ' to "bo",
        'ぱ' to "pa", 'ぴ' to "pi", 'ぷ' to "pu", 'ぺ' to "pe", 'ぽ' to "po",
        'ゔ' to "vu",
        'ぁ' to "a", 'ぃ' to "i", 'ぅ' to "u", 'ぇ' to "e", 'ぉ' to "o",
        'ゃ' to "ya", 'ゅ' to "yu", 'ょ' to "yo", 'ゎ' to "wa",
        '、' to ", ", '。' to ". ", '・' to " ", '「' to "\"", '」' to "\"",
    )

    private val CYRILLIC_MAP = mapOf(
        'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d", 'е' to "e",
        'ё' to "yo", 'ж' to "zh", 'з' to "z", 'и' to "i", 'й' to "y", 'к' to "k",
        'л' to "l", 'м' to "m", 'н' to "n", 'о' to "o", 'п' to "p", 'р' to "r",
        'с' to "s", 'т' to "t", 'у' to "u", 'ф' to "f", 'х' to "kh", 'ц' to "ts",
        'ч' to "ch", 'ш' to "sh", 'щ' to "shch", 'ъ' to "", 'ы' to "y", 'ь' to "",
        'э' to "e", 'ю' to "yu", 'я' to "ya",
        // Ukrainian / Belarusian / Serbian extras
        'і' to "i", 'ї' to "yi", 'є' to "ye", 'ґ' to "g", 'ў' to "w",
        'ђ' to "dj", 'ј' to "j", 'љ' to "lj", 'њ' to "nj", 'ћ' to "c", 'џ' to "dz",
    )

    private val GREEK_MAP = mapOf(
        'α' to "a", 'ά' to "a", 'β' to "v", 'γ' to "g", 'δ' to "d", 'ε' to "e", 'έ' to "e",
        'ζ' to "z", 'η' to "i", 'ή' to "i", 'θ' to "th", 'ι' to "i", 'ί' to "i", 'ϊ' to "i",
        'κ' to "k", 'λ' to "l", 'μ' to "m", 'ν' to "n", 'ξ' to "x", 'ο' to "o", 'ό' to "o",
        'π' to "p", 'ρ' to "r", 'σ' to "s", 'ς' to "s", 'τ' to "t", 'υ' to "y", 'ύ' to "y",
        'φ' to "f", 'χ' to "ch", 'ψ' to "ps", 'ω' to "o", 'ώ' to "o",
    )

    private val ARABIC_MAP = mapOf(
        'ا' to "a", 'أ' to "a", 'إ' to "i", 'آ' to "aa", 'ء' to "'", 'ؤ' to "u", 'ئ' to "i",
        'ب' to "b", 'ت' to "t", 'ث' to "th", 'ج' to "j", 'ح' to "h", 'خ' to "kh",
        'د' to "d", 'ذ' to "dh", 'ر' to "r", 'ز' to "z", 'س' to "s", 'ش' to "sh",
        'ص' to "s", 'ض' to "d", 'ط' to "t", 'ظ' to "z", 'ع' to "a", 'غ' to "gh",
        'ف' to "f", 'ق' to "q", 'ك' to "k", 'ل' to "l", 'م' to "m", 'ن' to "n",
        'ه' to "h", 'ة' to "a", 'و' to "w", 'ي' to "y", 'ى' to "a", 'پ' to "p",
        'چ' to "ch", 'ژ' to "zh", 'گ' to "g",
        // Harakat (vowel marks)
        'َ' to "a", 'ُ' to "u", 'ِ' to "i", 'ْ' to "", 'ً' to "an", 'ٌ' to "un", 'ٍ' to "in",
    )

    private val HEBREW_MAP = mapOf(
        'א' to "a", 'ב' to "b", 'ג' to "g", 'ד' to "d", 'ה' to "h", 'ו' to "v",
        'ז' to "z", 'ח' to "ch", 'ט' to "t", 'י' to "y", 'כ' to "k", 'ך' to "k",
        'ל' to "l", 'מ' to "m", 'ם' to "m", 'נ' to "n", 'ן' to "n", 'ס' to "s",
        'ע' to "a", 'פ' to "p", 'ף' to "f", 'צ' to "ts", 'ץ' to "ts", 'ק' to "q",
        'ר' to "r", 'ש' to "sh", 'ת' to "t",
    )

    private val DEVANAGARI_CONSONANTS = mapOf(
        'क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'ङ' to "ng",
        'च' to "ch", 'छ' to "chh", 'ज' to "j", 'झ' to "jh", 'ञ' to "ny",
        'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n",
        'त' to "t", 'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n",
        'प' to "p", 'फ' to "ph", 'ब' to "b", 'भ' to "bh", 'म' to "m",
        'य' to "y", 'र' to "r", 'ल' to "l", 'व' to "v",
        'श' to "sh", 'ष' to "sh", 'स' to "s", 'ह' to "h", 'ळ' to "l",
    )
    private val DEVANAGARI_NUKTA_CONSONANTS = mapOf(
        "क़" to "q", "ख़" to "kh", "ग़" to "gh", "ज़" to "z", "फ़" to "f",
    )
    private val DEVANAGARI_VOWELS = mapOf(
        'अ' to "a", 'आ' to "aa", 'इ' to "i", 'ई' to "ee", 'उ' to "u", 'ऊ' to "oo",
        'ऋ' to "ri", 'ए' to "e", 'ऐ' to "ai", 'ओ' to "o", 'औ' to "au",
    )
    private val DEVANAGARI_MATRAS = mapOf(
        'ा' to "aa", 'ि' to "i", 'ी' to "ee", 'ु' to "u", 'ू' to "oo",
        'ृ' to "ri", 'े' to "e", 'ै' to "ai", 'ो' to "o", 'ौ' to "au",
        'ं' to "n", 'ँ' to "n", 'ः' to "h", '्' to "",
    )

    private val MULTI_SPACE_REGEX = Regex("""\s{2,}""")

    /**
     * Returns true if [text] contains any letter from a non-Latin script
     * (Korean, Japanese, Chinese, Cyrillic, Greek, Arabic, Hebrew, Devanagari, Thai, etc.).
     */
    fun containsNonLatinScript(text: String): Boolean {
        for (ch in text) {
            if (!ch.isLetter()) continue
            val block = Character.UnicodeBlock.of(ch) ?: continue
            if (!isLatinBlock(block)) return true
        }
        return false
    }

    private fun isLatinBlock(block: Character.UnicodeBlock): Boolean {
        return block == Character.UnicodeBlock.BASIC_LATIN ||
            block == Character.UnicodeBlock.LATIN_1_SUPPLEMENT ||
            block == Character.UnicodeBlock.LATIN_EXTENDED_A ||
            block == Character.UnicodeBlock.LATIN_EXTENDED_B ||
            block == Character.UnicodeBlock.LATIN_EXTENDED_ADDITIONAL ||
            block == Character.UnicodeBlock.LATIN_EXTENDED_C ||
            block == Character.UnicodeBlock.LATIN_EXTENDED_D ||
            block == Character.UnicodeBlock.LATIN_EXTENDED_E
    }

    /**
     * Returns a Latin romanization for [text] if it contains non-Latin script characters,
     * or `null` if the line is already Latin/English or empty.
     */
    fun romanizeOrNull(text: String): String? {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || trimmed == "♪") return null
        if (!containsNonLatinScript(trimmed)) return null

        val converted = romanizeInternal(trimmed)
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()

        if (converted.isEmpty() || converted.equals(trimmed, ignoreCase = true)) return null
        return converted
    }

    private fun romanizeInternal(input: String): String {
        val out = StringBuilder(input.length * 2)
        var i = 0
        while (i < input.length) {
            val ch = input[i]

            // 1) Korean Hangul syllables (clean Revised Romanization with liaison)
            if (isHangulSyllable(ch)) {
                val start = i
                while (i < input.length && isHangulSyllable(input[i])) i++
                out.append(romanizeKoreanRun(input.substring(start, i)))
                continue
            }

            // 2) Japanese Hiragana / Katakana (clean Hepburn)
            if (isHiragana(ch) || isKatakana(ch)) {
                val start = i
                while (i < input.length && (isHiragana(input[i]) || isKatakana(input[i]) || input[i] == 'ー')) i++
                out.append(romanizeJapaneseKana(input.substring(start, i)))
                continue
            }

            // 3) Devanagari (Hindi / Marathi / Sanskrit)
            if (ch in '\u0900'..'\u097F') {
                val start = i
                while (i < input.length && input[i] in '\u0900'..'\u097F') i++
                out.append(romanizeDevanagariRun(input.substring(start, i)))
                continue
            }

            // 4) Cyrillic
            val lower = ch.lowercaseChar()
            CYRILLIC_MAP[lower]?.let { mapped ->
                out.append(matchCase(ch, mapped))
                i++
                continue
            }

            // 5) Greek
            GREEK_MAP[lower]?.let { mapped ->
                out.append(matchCase(ch, mapped))
                i++
                continue
            }

            // 6) Arabic
            ARABIC_MAP[ch]?.let { mapped ->
                out.append(mapped)
                i++
                continue
            }

            // 7) Hebrew
            HEBREW_MAP[ch]?.let { mapped ->
                out.append(mapped)
                i++
                continue
            }

            // 8) Chinese Hanzi / Japanese Kanji -> Android ICU Pinyin/Latin transliterator
            if (isCjkUnifiedIdeograph(ch)) {
                val start = i
                while (i < input.length && isCjkUnifiedIdeograph(input[i])) i++
                val run = input.substring(start, i)
                val translit = transliterateWithIcu(run, preferHan = true)
                if (translit != null) {
                    if (out.isNotEmpty() && out.last().isLetterOrDigit()) out.append(' ')
                    out.append(translit)
                    if (i < input.length && input[i].isLetterOrDigit()) out.append(' ')
                } else {
                    out.append(run)
                }
                continue
            }

            // 9) Any other non-Latin script (Thai, Bengali, Tamil, Georgian, Armenian, etc.)
            if (ch.isLetter()) {
                val block = Character.UnicodeBlock.of(ch)
                if (block != null && !isLatinBlock(block)) {
                    val start = i
                    while (i < input.length) {
                        val b = Character.UnicodeBlock.of(input[i])
                        if (input[i].isLetter() && b != null && !isLatinBlock(b)) i++ else break
                    }
                    val run = input.substring(start, i)
                    val translit = transliterateWithIcu(run, preferHan = false)
                    out.append(translit ?: run)
                    continue
                }
            }

            out.append(ch)
            i++
        }
        return out.toString()
    }

    private fun transliterateWithIcu(text: String, preferHan: Boolean): String? {
        val t = if (preferHan) (icuHanLatin ?: icuAnyLatin) else icuAnyLatin
        if (t == null) return null
        return runCatching { t.transliterate(text).trim() }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    private fun romanizeKoreanRun(run: String): String {
        val sb = StringBuilder(run.length * 3)
        for (i in run.indices) {
            val code = run[i].code - 0xAC00
            val cho = code / (21 * 28)
            val jung = (code % (21 * 28)) / 28
            val jong = code % 28

            sb.append(KO_CHOSEONG[cho])
            sb.append(KO_JUNGSEONG[jung])

            if (jong != 0) {
                val nextIsVowelInitial = if (i + 1 < run.length) {
                    val nextCode = run[i + 1].code - 0xAC00
                    nextCode / (21 * 28) == 11 // ㅇ (silent initial)
                } else false
                sb.append(if (nextIsVowelInitial) KO_JONGSEONG_LIAISON[jong] else KO_JONGSEONG[jong])
            }
        }
        return sb.toString()
    }

    private fun romanizeJapaneseKana(run: String): String {
        // Normalize Katakana to Hiragana for unified Hepburn table lookup
        val hira = StringBuilder(run.length)
        for (ch in run) {
            if (isKatakana(ch)) {
                hira.append((ch.code - 0x60).toChar())
            } else {
                hira.append(ch)
            }
        }

        val s = hira.toString()
        val sb = StringBuilder(s.length * 2)
        var i = 0
        var doubleNextConsonant = false

        while (i < s.length) {
            val ch = s[i]
            if (ch == 'っ') {
                doubleNextConsonant = true
                i++
                continue
            }
            if (ch == 'ー') {
                // Lengthen previous vowel
                val lastVowel = sb.lastOrNull { it in "aeiou" }
                if (lastVowel != null) sb.append(lastVowel)
                i++
                continue
            }

            val digraph = if (i + 1 < s.length) JA_DIGRAPHS[s.substring(i, i + 2)] else null
            val token: String
            if (digraph != null) {
                token = digraph
                i += 2
            } else {
                token = JA_SINGLES[ch] ?: ch.toString()
                i += 1
            }

            if (doubleNextConsonant && token.isNotEmpty() && token[0].isLetter() && token[0] !in "aeiou") {
                val gem = if (token.startsWith("ch")) "t" else token[0].toString()
                sb.append(gem)
            }
            doubleNextConsonant = false
            sb.append(token)
        }
        return sb.toString()
    }

    private fun romanizeDevanagariRun(run: String): String {
        val sb = StringBuilder(run.length * 2)
        var i = 0
        while (i < run.length) {
            val ch = run[i]
            val nuktaPair = if (i + 1 < run.length) DEVANAGARI_NUKTA_CONSONANTS[run.substring(i, i + 2)] else null
            if (nuktaPair != null) {
                sb.append(nuktaPair)
                val nextAfter = run.getOrNull(i + 2)
                if (nextAfter != null && nextAfter in DEVANAGARI_MATRAS) {
                    sb.append(DEVANAGARI_MATRAS[nextAfter].orEmpty())
                    i += 3
                } else {
                    if (i + 2 < run.length && run[i + 2] != '्') sb.append('a')
                    i += 2
                }
                continue
            }
            val consonant = DEVANAGARI_CONSONANTS[ch]
            if (consonant != null) {
                sb.append(consonant)
                val next = run.getOrNull(i + 1)
                if (next != null && next in DEVANAGARI_MATRAS) {
                    val matra = DEVANAGARI_MATRAS[next].orEmpty()
                    sb.append(matra)
                    i += 2
                } else {
                    // Add inherent 'a' except word-final schwa deletion
                    if (i + 1 < run.length && run[i + 1] != '्') {
                        sb.append('a')
                    }
                    i++
                }
                continue
            }
            DEVANAGARI_VOWELS[ch]?.let {
                sb.append(it)
                i++
                continue
            }
            DEVANAGARI_MATRAS[ch]?.let {
                sb.append(it)
                i++
                continue
            }
            if (ch == '।') {
                sb.append('.')
            } else {
                sb.append(ch)
            }
            i++
        }
        return sb.toString()
    }

    private fun isHangulSyllable(ch: Char): Boolean = ch.code in 0xAC00..0xD7A3
    private fun isHiragana(ch: Char): Boolean = ch.code in 0x3041..0x309F
    private fun isKatakana(ch: Char): Boolean = ch.code in 0x30A1..0x30FA
    private fun isCjkUnifiedIdeograph(ch: Char): Boolean =
        ch.code in 0x4E00..0x9FFF || ch.code in 0x3400..0x4DBF

    private fun matchCase(original: Char, mapped: String): String {
        return if (original.isUpperCase() && mapped.isNotEmpty()) {
            mapped.replaceFirstChar { it.uppercase(Locale.ROOT) }
        } else {
            mapped
        }
    }
}
