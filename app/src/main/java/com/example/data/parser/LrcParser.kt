package com.example.data.parser

import com.example.data.model.LyricLine
import java.util.Locale

data class CleanedMetadata(
    val title: String,
    val artist: String,
    val album: String,
)

object LrcParser {
    private val TIMESTAMP_REGEX = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val OFFSET_REGEX = Regex("""\[offset:\s*([+-]?\d+)\s*]""", RegexOption.IGNORE_CASE)
    private val METADATA_TAG_REGEX = Regex("""^\[(ti|ar|al|au|length|by|re|ve|id):.*]$""", RegexOption.IGNORE_CASE)
    private val NON_UNICODE_ALNUM = Regex("""[^\p{L}\p{N}]+""")
    private val REMASTER_PAREN_REGEX = Regex("""\s*\([^)]*(?:remaster|deluxe|anniversary|mono|stereo)[^)]*\)""", RegexOption.IGNORE_CASE)
    private val REMASTER_BRACKET_REGEX = Regex("""\s*\[[^]]*(?:remaster|deluxe|anniversary|mono|stereo)[^]]*]""", RegexOption.IGNORE_CASE)
    private val NOISE_PAREN_REGEX = Regex(
        """\s*\((?:official|lyric|lyrics|audio|video|music\s*video|visualizer|hd|4k|hq|mv|m/v|explicit|clean|live\s*at|radio\s*edit|single\s*version|album\s*version|extended|original\s*mix|prod\.?|directed\s*by)[^)]*\)""",
        RegexOption.IGNORE_CASE,
    )
    private val NOISE_BRACKET_REGEX = Regex(
        """\s*\[(?:official|lyric|lyrics|audio|video|music\s*video|visualizer|hd|4k|hq|mv|m/v|explicit|clean|prod\.?|color\s*coded|cc|hd\s*audio)[^]]*]""",
        RegexOption.IGNORE_CASE,
    )
    private val PIPE_SUFFIX_REGEX = Regex("""\s*\|.*$""")
    private val FEAT_REGEX = Regex("""\s*(?:\((?:feat\.?|ft\.?|featuring)[^)]*\)|\[(?:feat\.?|ft\.?|featuring)[^]]*]|\b(?:feat\.?|ft\.?|featuring)\s+[^-–—|()]+)""", RegexOption.IGNORE_CASE)
    private val TRACK_NUM_PREFIX_REGEX = Regex("""^\d{1,2}\s*[.\-)]\s+""")
    private val DASH_SPLIT_REGEX = Regex("""\s+[-–—]\s+""")
    private val ARTIST_TOPIC_REGEX = Regex("""\s*[-–—]\s*topic$""", RegexOption.IGNORE_CASE)
    private val ARTIST_VEVO_REGEX = Regex("""(?i)\bvevo$""")
    private val ARTIST_BULLET_REGEX = Regex("""\s*[•·|]\s*.*$""")
    private val ZERO_WIDTH_REGEX = Regex("""[\u200B-\u200F\uFEFF]""")

    private val GENERIC_ARTISTS = setOf(
        "unknown",
        "unknown artist",
        "<unknown>",
        "various artists",
        "youtube",
        "youtube music",
        "chrome",
        "google chrome",
        "firefox",
        "brave",
        "edge",
        "safari",
        "browser",
        "soundcloud",
        "spotify",
        "music",
        "audio",
        "media",
    )

    fun parse(lrcContent: String?): List<LyricLine> {
        if (lrcContent.isNullOrBlank()) return emptyList()

        var offsetMs = 0L
        val parsed = mutableListOf<LyricLine>()

        lrcContent.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEach

            OFFSET_REGEX.find(line)?.let { match ->
                offsetMs = match.groupValues[1].toLongOrNull() ?: 0L
                return@forEach
            }

            if (METADATA_TAG_REGEX.matches(line)) return@forEach

            val matches = TIMESTAMP_REGEX.findAll(line).toList()
            if (matches.isEmpty()) return@forEach

            val lastMatchEnd = matches.last().range.last + 1
            val lyricText = line.substring(lastMatchEnd).trim()

            matches.forEach { match ->
                val minutes = match.groupValues[1].toLongOrNull() ?: 0L
                val seconds = match.groupValues[2].toLongOrNull() ?: 0L
                val fracRaw = match.groupValues[3]
                val millis = when (fracRaw.length) {
                    0 -> 0L
                    1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    else -> fracRaw.take(3).toLongOrNull() ?: 0L
                }
                val timeMs = (minutes * 60_000L + seconds * 1_000L + millis + offsetMs).coerceAtLeast(0L)
                val finalLine = lyricText.ifEmpty { "♪" }
                parsed.add(
                    LyricLine(
                        timeMs = timeMs,
                        text = finalLine,
                        romanizedText = if (finalLine == "♪") null else Romanizer.romanizeOrNull(finalLine),
                    )
                )
            }
        }

        // Remove duplicate consecutive instrumental markers while preserving intentional breaks
        val sorted = parsed.sortedBy { it.timeMs }
        val cleaned = mutableListOf<LyricLine>()
        for (line in sorted) {
            if (line.text == "♪" && (cleaned.isEmpty() || cleaned.last().text == "♪")) continue
            cleaned.add(line)
        }
        return cleaned
    }

    fun parsePlain(plainLyrics: String?): List<String> {
        if (plainLyrics.isNullOrBlank()) return emptyList()
        return plainLyrics
            .lines()
            .map { it.trim() }
            .dropWhile { it.isEmpty() }
            .dropLastWhile { it.isEmpty() }
    }

    fun findActiveLineIndex(lines: List<LyricLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        if (positionMs < lines.first().timeMs) return 0

        var low = 0
        var high = lines.lastIndex
        var result = 0
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].timeMs <= positionMs) {
                result = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return result
    }

    /**
     * Unicode-safe cache key generator so non-Latin titles (Japanese, Korean, Chinese,
     * Cyrillic, Arabic, etc.) never collide under "::".
     */
    fun buildCacheKey(title: String, artist: String): String {
        val cleaned = normalizeMetadata(title, artist, "")
        val normTitle = normalizeForKey(cleaned.title)
        val normArtist = normalizeForKey(cleaned.artist)
        val safeTitle = normTitle.ifEmpty { title.lowercase(Locale.ROOT).trim() }
        val safeArtist = normArtist.ifEmpty { artist.lowercase(Locale.ROOT).trim() }
        return "$safeArtist::$safeTitle"
    }

    private fun normalizeForKey(input: String): String {
        return input
            .replace(ZERO_WIDTH_REGEX, "")
            .lowercase(Locale.ROOT)
            .replace(REMASTER_PAREN_REGEX, "")
            .replace(REMASTER_BRACKET_REGEX, "")
            .replace(NOISE_PAREN_REGEX, "")
            .replace(NOISE_BRACKET_REGEX, "")
            .replace(NON_UNICODE_ALNUM, " ")
            .trim()
    }

    fun formatDuration(ms: Long): String {
        val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return String.format(Locale.ROOT, "%d:%02d", minutes, seconds)
    }

    fun cleanTrackTitle(rawTitle: String): String {
        return rawTitle
            .replace(ZERO_WIDTH_REGEX, "")
            .replace(PIPE_SUFFIX_REGEX, "")
            .replace(NOISE_PAREN_REGEX, "")
            .replace(NOISE_BRACKET_REGEX, "")
            .replace(REMASTER_PAREN_REGEX, "")
            .replace(REMASTER_BRACKET_REGEX, "")
            .replace(TRACK_NUM_PREFIX_REGEX, "")
            .replace(Regex("""\s*-\s*Remastered\s*\d*""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
            .ifEmpty { rawTitle.trim() }
    }

    fun stripFeaturedArtists(text: String): String {
        return text
            .replace(FEAT_REGEX, "")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
            .ifEmpty { text.trim() }
    }

    fun cleanArtistName(rawArtist: String): String {
        val stripped = rawArtist
            .replace(ZERO_WIDTH_REGEX, "")
            .replace(ARTIST_BULLET_REGEX, "")
            .replace(ARTIST_TOPIC_REGEX, "")
            .replace(ARTIST_VEVO_REGEX, "")
            .replace(Regex("""\s*-\s*Official$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
        return if (stripped.lowercase(Locale.ROOT) in GENERIC_ARTISTS) "" else stripped
    }

    /**
     * Cleans noisy metadata emitted by YouTube, YouTube Music, SoundCloud, web browsers,
     * and local players (e.g., "Artist - Title (Official Video)", "Artist - Topic", "Artist • Album").
     */
    fun normalizeMetadata(rawTitle: String, rawArtist: String, rawAlbum: String = ""): CleanedMetadata {
        val cleanTitleBase = cleanTrackTitle(rawTitle)
        var artist = cleanArtistName(rawArtist)
        var title = cleanTitleBase
        var album = rawAlbum.replace(ZERO_WIDTH_REGEX, "").trim()

        // Many apps put "Artist • Album" inside the album or artist text
        if (album.isEmpty() && rawArtist.contains("•")) {
            album = rawArtist.substringAfter("•").trim()
        } else if (album.isEmpty() && rawArtist.contains("·")) {
            album = rawArtist.substringAfter("·").trim()
        }

        // If title contains "Artist - Song", split when artist is empty or looks like a channel name
        val parts = title.split(DASH_SPLIT_REGEX, limit = 2)
        if (parts.size == 2) {
            val left = parts[0].trim()
            val right = parts[1].trim()
            val leftLooksLikeArtist = artist.isEmpty() ||
                artist.contains(left, ignoreCase = true) ||
                rawArtist.contains("vevo", ignoreCase = true) ||
                rawArtist.contains("official", ignoreCase = true) ||
                rawArtist.lowercase(Locale.ROOT) in GENERIC_ARTISTS ||
                artist.replace(" ", "").equals(left.replace(" ", ""), ignoreCase = true)

            if (leftLooksLikeArtist && left.isNotEmpty() && right.isNotEmpty()) {
                artist = cleanArtistName(left).ifEmpty { left }
                title = cleanTrackTitle(right)
            }
        }

        return CleanedMetadata(
            title = title.ifEmpty { rawTitle.trim() },
            artist = artist,
            album = album,
        )
    }

    fun isLikelyGenericArtist(artist: String): Boolean {
        val trimmed = artist.trim().lowercase(Locale.ROOT)
        return trimmed.isEmpty() || trimmed in GENERIC_ARTISTS
    }
}
