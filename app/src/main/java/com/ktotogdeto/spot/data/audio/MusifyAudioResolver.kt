package com.ktotogdeto.spot.data.audio

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs

internal data class MusifyTrackCandidate(
    val songId: String,
    val artist: String,
    val title: String,
    val durationMs: Long,
    val copyrighted: Boolean,
)

class MusifyAudioResolver {
    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val streamCache = ConcurrentHashMap<String, String>()

    fun invalidateCache(title: String, artist: String) {
        streamCache.remove(cacheKey(title, artist))
    }

    suspend fun resolveFullAudioUrl(
        title: String,
        artist: String,
        targetDurationMs: Long = 0L,
    ): String? = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim()
        val cleanArtist = artist.trim()
        if (cleanTitle.isEmpty()) return@withContext null

        val key = cacheKey(cleanTitle, cleanArtist)
        streamCache[key]?.let { return@withContext it }

        withTimeoutOrNull(7_500L) {
            val coreTitle = cleanTitle
                .replace(BRACKET_CONTENT_REGEX, " ")
                .replace(MULTI_SPACE_REGEX, " ")
                .trim()
                .ifEmpty { cleanTitle }

            val primaryArtist = cleanArtist.substringBefore(",").substringBefore("&").trim()
            val strippedTheArtist = primaryArtist.removePrefixIgnoringCase("the ").trim()

            val queries = buildList {
                if (primaryArtist.isNotEmpty()) {
                    add("$primaryArtist $coreTitle")
                    if (strippedTheArtist.isNotEmpty() && !strippedTheArtist.equals(primaryArtist, ignoreCase = true)) {
                        add("$strippedTheArtist $coreTitle")
                    }
                } else {
                    add(coreTitle)
                }
                if (coreTitle != cleanTitle && primaryArtist.isNotEmpty()) {
                    add("$primaryArtist $cleanTitle")
                }
            }.distinct()

            for (query in queries) {
                val encoded = URLEncoder.encode(query, "UTF-8")
                val html = executeGet("https://musify.club/search?searchText=$encoded") ?: continue
                val parsed = parseSearchResults(html)
                if (parsed.isEmpty()) continue

                val ranked = parsed
                    .mapNotNull { candidate ->
                        val score = scoreCandidate(
                            candidate = candidate,
                            targetTitle = cleanTitle,
                            coreTitle = coreTitle,
                            targetArtist = cleanArtist,
                            targetDurationMs = targetDurationMs,
                        ) ?: return@mapNotNull null
                        score to candidate
                    }
                    .filter { it.first >= MIN_ACCEPTABLE_SCORE }
                    .sortedByDescending { it.first }

                for ((score, candidate) in ranked.take(3)) {
                    val streamUrl = "$BASE_URL/track/play/${candidate.songId}"
                    if (verifyAudioStream(streamUrl)) {
                        Log.d(
                            TAG,
                            "Resolved full track via Musify (score=$score, dur=${candidate.durationMs / 1000}s): " +
                                "${candidate.artist} - ${candidate.title}",
                        )
                        streamCache[key] = streamUrl
                        return@withTimeoutOrNull streamUrl
                    }
                }
            }
            null
        }
    }

    private fun verifyAudioStream(url: String): Boolean {
        return try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Range", "bytes=0-63")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return false
                val contentType = response.header("Content-Type").orEmpty().lowercase()
                contentType.startsWith("audio/") || contentType == "application/octet-stream"
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    private fun executeGet(url: String): String? {
        return try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml")
                .build()
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) response.body?.string() else null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Musify GET failed: ${e.message}")
            null
        }
    }

    private fun cacheKey(title: String, artist: String): String =
        "${artist.trim().lowercase()}|${title.trim().lowercase()}"

    internal companion object {
        private const val TAG = "MusifyAudioResolver"
        private const val BASE_URL = "https://musify.club"
        private const val MIN_ACCEPTABLE_SCORE = 45
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

        private val BRACKET_CONTENT_REGEX = Regex("""\([^)]*\)|\[[^\]]*]""")
        private val MULTI_SPACE_REGEX = Regex("""\s+""")
        private val TOKEN_SPLIT_REGEX = Regex("""[\s\-–—_/.,!?()\[\]]+""")
        private val HTML_HEX_ENTITY_REGEX = Regex("""&#x([0-9a-fA-F]+);""")
        private val HTML_DEC_ENTITY_REGEX = Regex("""&#(\d+);""")
        private val TRACK_ROW_START_REGEX = Regex("""data-song-id="(\d+)"""")
        private val ATTR_ARTIST_REGEX = Regex("""data-artist="([^"]*)"""")
        private val ATTR_NAME_REGEX = Regex("""data-name="([^"]*)"""")
        private val ATTR_COPYRIGHTED_REGEX = Regex("""data-copyrighted="(true|false)"""")
        private val ATTR_DURATION_REGEX = Regex("""data-duration="([^"]*)"""")

        private fun wordRegex(term: String): Regex =
            Regex("(?<![\\p{L}\\p{N}])${Regex.escape(term)}(?![\\p{L}\\p{N}])")

        private val DISQUALIFY_REGEXES = listOf(
            "cover", "covers", "кавер", "перепевка", "acoustic", "акустика", "unplugged",
            "karaoke", "караоке", "tribute", "parody", "пародия", "instrumental", "инструментал",
            "минус", "minus", "acapella", "a cappella", "remix", "re-mix", "rmx", "ремикс",
            "slowed", "reverb", "reverbed", "sped up", "speed up", "sped", "nightcore", "daycore",
            "8d", "mashup", "мэшап", "bootleg", "lofi", "lo-fi", "phonk", "фонк",
            "live", "concert", "концерт", "лайв", "dj", "mix", "микс", "edit", "flip",
            "rework", "refix", "1 hour", "type beat", "ringtone", "piano", "guitar",
            "ukulele", "violin", "orchestral", "замедл", "ускор",
        ).map { it to wordRegex(it) }

        internal fun unescapeHtml(raw: String): String {
            var s = raw
                .replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&apos;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&nbsp;", " ")
            s = HTML_HEX_ENTITY_REGEX.replace(s) { m ->
                m.groupValues[1].toIntOrNull(16)?.toChar()?.toString() ?: m.value
            }
            s = HTML_DEC_ENTITY_REGEX.replace(s) { m ->
                m.groupValues[1].toIntOrNull(10)?.toChar()?.toString() ?: m.value
            }
            return s
        }

        internal fun parseDurationMs(text: String): Long {
            val parts = text.trim().split(":").mapNotNull { it.toLongOrNull() }
            return when (parts.size) {
                2 -> (parts[0] * 60L + parts[1]) * 1000L
                3 -> (parts[0] * 3600L + parts[1] * 60L + parts[2]) * 1000L
                else -> 0L
            }
        }

        internal fun parseSearchResults(html: String): List<MusifyTrackCandidate> {
            val matches = TRACK_ROW_START_REGEX.findAll(html).toList()
            if (matches.isEmpty()) return emptyList()
            return matches.mapIndexedNotNull { idx, match ->
                val songId = match.groupValues[1]
                val rowStart = html.lastIndexOf('<', match.range.first).coerceAtLeast(0)
                val rowEnd = if (idx + 1 < matches.size) {
                    html.lastIndexOf('<', matches[idx + 1].range.first)
                        .takeIf { it > match.range.last }
                        ?: matches[idx + 1].range.first
                } else {
                    (match.range.last + 4000).coerceAtMost(html.length)
                }
                val slice = html.substring(rowStart, rowEnd)
                val artist = ATTR_ARTIST_REGEX.find(slice)?.groupValues?.get(1)?.let(::unescapeHtml)?.trim().orEmpty()
                val title = ATTR_NAME_REGEX.find(slice)?.groupValues?.get(1)?.let(::unescapeHtml)?.trim().orEmpty()
                if (artist.isBlank() || title.isBlank()) return@mapIndexedNotNull null
                val copyrighted = ATTR_COPYRIGHTED_REGEX.find(slice)?.groupValues?.get(1) == "true"
                val durationMs = ATTR_DURATION_REGEX.find(slice)?.groupValues?.get(1)?.let(::parseDurationMs) ?: 0L
                MusifyTrackCandidate(
                    songId = songId,
                    artist = artist,
                    title = title,
                    durationMs = durationMs,
                    copyrighted = copyrighted,
                )
            }.distinctBy { it.songId }
        }

        private fun String.removePrefixIgnoringCase(prefix: String): String {
            return if (startsWith(prefix, ignoreCase = true)) substring(prefix.length) else this
        }

        internal fun scoreCandidate(
            candidate: MusifyTrackCandidate,
            targetTitle: String,
            coreTitle: String = targetTitle.replace(BRACKET_CONTENT_REGEX, " ").replace(MULTI_SPACE_REGEX, " ").trim().ifEmpty { targetTitle },
            targetArtist: String,
            targetDurationMs: Long,
        ): Int? {
            if (candidate.copyrighted) return null
            if (candidate.durationMs in 1L..45_000L) return null

            val candTitle = candidate.title.lowercase()
            val candArtist = candidate.artist.lowercase()
            val normTitle = targetTitle.trim().lowercase()
            val normCoreTitle = coreTitle.trim().lowercase()
            val normArtist = targetArtist.substringBefore(",").substringBefore("&").trim().lowercase()
            val artistVariants = listOfNotNull(
                normArtist.takeIf { it.isNotEmpty() },
                normArtist.removePrefix("the ").trim().takeIf { it.isNotEmpty() },
            ).distinct()

            val expectedBlob = "$normTitle $normArtist"
            val candidateBlob = "$candTitle\n$candArtist"
            for ((keyword, regex) in DISQUALIFY_REGEXES) {
                if (!expectedBlob.contains(keyword) && regex.containsMatchIn(candidateBlob)) {
                    return null
                }
            }

            if (targetDurationMs > 0L && candidate.durationMs > 0L) {
                val diff = abs(candidate.durationMs - targetDurationMs)
                val maxAllowed = maxOf(15_000L, (targetDurationMs * 0.10).toLong())
                if (diff > maxAllowed) return null
            }

            val candCoreTitle = candTitle
                .replace(BRACKET_CONTENT_REGEX, " ")
                .replace(MULTI_SPACE_REGEX, " ")
                .trim()
                .ifEmpty { candTitle }
            val titleTokens = normCoreTitle.split(TOKEN_SPLIT_REGEX).filter { it.length >= 2 }
            val matchedTokens = titleTokens.count { candTitle.contains(it) }
            val titleExact = candTitle == normTitle || candTitle == normCoreTitle || candCoreTitle == normCoreTitle
            val titleContains = candTitle.contains(normTitle) || candTitle.contains(normCoreTitle)
            val titleMatch = titleExact || titleContains ||
                (titleTokens.isNotEmpty() && matchedTokens * 2 >= titleTokens.size && matchedTokens >= 1)
            if (!titleMatch) return null

            val artistMatched = artistVariants.isEmpty() || artistVariants.any { a ->
                candArtist.contains(a) || candTitle.contains(a)
            }
            if (!artistMatched) return null

            var score = 0
            score += when {
                candTitle == normTitle || candTitle == normCoreTitle -> 40
                candCoreTitle == normCoreTitle -> 30
                titleContains -> 22
                else -> matchedTokens * 6
            }

            if (artistVariants.any { candArtist == it }) score += 30
            else if (artistVariants.any { candArtist.contains(it) }) score += 22
            else score += 12

            if (candTitle.contains("remaster") || candTitle.contains("demo") || candTitle.contains("version")) {
                if (!expectedBlob.contains("remaster") && !expectedBlob.contains("demo")) {
                    score -= 10
                }
            }

            if (targetDurationMs > 0L && candidate.durationMs > 0L) {
                val diff = abs(candidate.durationMs - targetDurationMs)
                score += when {
                    diff <= 5_000L -> 35
                    diff <= 10_000L -> 22
                    else -> 10
                }
            }

            return score
        }
    }
}
