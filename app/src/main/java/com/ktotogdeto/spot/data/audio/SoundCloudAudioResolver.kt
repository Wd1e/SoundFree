package com.ktotogdeto.spot.data.audio

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs

@Serializable
internal data class ScUserDto(
    @SerialName("username") val username: String? = null,
    @SerialName("verified") val verified: Boolean = false,
)

@Serializable
internal data class ScFormatDto(
    @SerialName("protocol") val protocol: String? = null,
    @SerialName("mime_type") val mimeType: String? = null,
)

@Serializable
internal data class ScTranscodingDto(
    @SerialName("url") val url: String? = null,
    @SerialName("snipped") val snipped: Boolean = false,
    @SerialName("format") val format: ScFormatDto? = null,
)

@Serializable
internal data class ScMediaDto(
    @SerialName("transcodings") val transcodings: List<ScTranscodingDto> = emptyList(),
)

@Serializable
internal data class ScTrackDto(
    @SerialName("id") val id: Long? = null,
    @SerialName("title") val title: String? = null,
    @SerialName("duration") val duration: Long = 0L,
    @SerialName("policy") val policy: String? = null,
    @SerialName("genre") val genre: String? = null,
    @SerialName("tag_list") val tagList: String? = null,
    @SerialName("description") val description: String? = null,
    @SerialName("playback_count") val playbackCount: Long? = null,
    @SerialName("likes_count") val likesCount: Long? = null,
    @SerialName("user") val user: ScUserDto? = null,
    @SerialName("media") val media: ScMediaDto? = null,
)

@Serializable
private data class ScSearchResponseDto(
    @SerialName("collection") val collection: List<ScTrackDto> = emptyList(),
)

@Serializable
private data class ScStreamUrlResponseDto(
    @SerialName("url") val url: String? = null,
)

private data class CachedStreamEntry(
    val resolved: SoundCloudResolvedAudio,
    val cachedAtMs: Long,
)

data class SoundCloudResolvedAudio(
    val url: String,
    val isHighTrust: Boolean,
)

class SoundCloudAudioResolver {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    private val clientIdMutex = Mutex()
    @Volatile
    private var cachedClientId: String? = null

    private val streamCache = ConcurrentHashMap<String, CachedStreamEntry>()

    fun invalidateCache(title: String, artist: String) {
        streamCache.remove(cacheKey(title, artist))
    }

    suspend fun resolveFullAudioUrl(
        title: String,
        artist: String,
        targetDurationMs: Long = 0L,
    ): String? = resolveFullAudio(title, artist, targetDurationMs)?.url

    suspend fun resolveFullAudio(
        title: String,
        artist: String,
        targetDurationMs: Long = 0L,
    ): SoundCloudResolvedAudio? = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim()
        val cleanArtist = artist.trim()
        if (cleanTitle.isEmpty()) return@withContext null

        val key = cacheKey(cleanTitle, cleanArtist)
        val cached = streamCache[key]
        if (cached != null && (System.currentTimeMillis() - cached.cachedAtMs) < 50 * 60 * 1000L) {
            return@withContext cached.resolved
        }

        val clientId = getOrFetchClientId() ?: return@withContext null
        val coreTitle = stripBracketNoise(cleanTitle).ifEmpty { cleanTitle }
        val featuredArtists = extractFeaturedArtists(cleanTitle)
        val queries = buildList {
            if (featuredArtists.isNotEmpty()) {
                add(listOf(featuredArtists.first(), coreTitle).filter { it.isNotEmpty() }.joinToString(" "))
                add(listOf(cleanArtist, coreTitle, featuredArtists.first()).filter { it.isNotEmpty() }.joinToString(" "))
            }
            add(listOf(cleanArtist, coreTitle).filter { it.isNotEmpty() }.joinToString(" "))
            if (coreTitle != cleanTitle) {
                add(listOf(cleanArtist, cleanTitle).filter { it.isNotEmpty() }.joinToString(" "))
            }
        }.distinct()

        var resolvedAudio: SoundCloudResolvedAudio? = null
        for (query in queries) {
            resolvedAudio = searchAndResolve(
                query = query,
                targetTitle = cleanTitle,
                coreTitle = coreTitle,
                targetArtist = cleanArtist,
                featuredArtists = featuredArtists,
                targetDurationMs = targetDurationMs,
                initialClientId = clientId,
            )
            if (resolvedAudio != null) break
        }

        if (resolvedAudio != null) {
            streamCache[key] = CachedStreamEntry(resolvedAudio, System.currentTimeMillis())
        }
        resolvedAudio
    }

    private suspend fun searchAndResolve(
        query: String,
        targetTitle: String,
        coreTitle: String,
        targetArtist: String,
        featuredArtists: List<String>,
        targetDurationMs: Long,
        initialClientId: String,
    ): SoundCloudResolvedAudio? {
        var clientId = initialClientId
        val encodedQuery = URLEncoder.encode(query, "UTF-8")
        val searchUrl = "https://api-v2.soundcloud.com/search/tracks?q=$encodedQuery&client_id=$clientId&limit=40"

        var body = executeGet(searchUrl)
        if (body == null) {
            val refreshed = getOrFetchClientId(forceRefresh = true) ?: return null
            clientId = refreshed
            val retryUrl = "https://api-v2.soundcloud.com/search/tracks?q=$encodedQuery&client_id=$clientId&limit=40"
            body = executeGet(retryUrl) ?: return null
        }

        val response = try {
            json.decodeFromString<ScSearchResponseDto>(body)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Failed to parse SoundCloud search response: ${e.message}")
            return null
        }

        val scoredCandidates = response.collection
            .mapNotNull { track ->
                val transcoding = pickBestTranscoding(track) ?: return@mapNotNull null
                if (track.duration <= 45_000L) return@mapNotNull null
                val score = scoreTrack(
                    track = track,
                    targetTitle = targetTitle,
                    coreTitle = coreTitle,
                    targetArtist = targetArtist,
                    featuredArtists = featuredArtists,
                    targetDurationMs = targetDurationMs,
                    transcoding = transcoding,
                ) ?: return@mapNotNull null
                Triple(score, track, transcoding)
            }
            .filter { it.first >= MIN_ACCEPTABLE_SCORE }
            .sortedByDescending { it.first }

        for ((score, track, transcoding) in scoredCandidates.take(3)) {
            val tUrl = transcoding.url?.trim()?.takeIf { it.isNotEmpty() } ?: continue
            val separator = if ('?' in tUrl) "&" else "?"
            val resolveEndpoint = "${tUrl}${separator}client_id=$clientId"
            val transcodingJson = executeGet(resolveEndpoint) ?: continue
            val resolved = try {
                json.decodeFromString<ScStreamUrlResponseDto>(transcodingJson).url?.trim()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (!resolved.isNullOrBlank() && (resolved.startsWith("https://") || resolved.startsWith("http://"))) {
                val highTrust = isHighTrustTrack(track, targetArtist)
                Log.d(
                    TAG,
                    "Resolved full track via SoundCloud (score=$score, highTrust=$highTrust, plays=${track.playbackCount}): " +
                        "'${track.title}' (${track.duration / 1000}s, ${transcoding.format?.protocol})",
                )
                return SoundCloudResolvedAudio(url = resolved, isHighTrust = highTrust)
            }
        }
        Log.d(TAG, "No clean studio full track matched on SoundCloud for '$targetArtist - $targetTitle' (query='$query')")
        return null
    }

    internal fun pickBestTranscoding(track: ScTrackDto): ScTranscodingDto? {
        val valid = track.media?.transcodings.orEmpty().filter { tc ->
            !tc.snipped &&
                !tc.url.isNullOrBlank() &&
                tc.format?.protocol in SUPPORTED_PROTOCOLS
        }
        if (valid.isEmpty()) return null

        return valid.firstOrNull {
            it.format?.protocol == "progressive" && it.format.mimeType?.contains("mpeg", ignoreCase = true) == true
        } ?: valid.firstOrNull {
            it.format?.protocol == "progressive"
        } ?: valid.firstOrNull {
            it.format?.protocol == "hls" &&
                (it.format.mimeType?.contains("mp4", ignoreCase = true) == true ||
                    it.url?.contains("aac", ignoreCase = true) == true)
        } ?: valid.firstOrNull {
            it.format?.protocol == "hls" &&
                it.format.mimeType?.contains("mpeg", ignoreCase = true) == true
        } ?: valid.first()
    }

    private fun artistVariantsFor(artist: String): List<String> {
        val normArtist = artist.substringBefore(",").substringBefore("&").trim().lowercase()
        return listOfNotNull(
            normArtist.takeIf { it.isNotEmpty() },
            normArtist.removePrefix("the ").trim().takeIf { it.isNotEmpty() },
        ).distinct()
    }

    private fun isHighTrustTrack(track: ScTrackDto, targetArtist: String): Boolean {
        val scUser = track.user?.username.orEmpty().lowercase()
        val variants = artistVariantsFor(targetArtist)
        if (variants.isEmpty()) return track.user?.verified == true
        val scUserMatches = variants.any { scUser.contains(it) }
        val plays = track.playbackCount ?: 0L
        return (track.user?.verified == true && scUserMatches) || (scUserMatches && plays >= 100_000L)
    }

    internal fun scoreTrack(
        track: ScTrackDto,
        targetTitle: String,
        coreTitle: String = stripBracketNoise(targetTitle).ifEmpty { targetTitle },
        targetArtist: String,
        featuredArtists: List<String> = extractFeaturedArtists(targetTitle),
        targetDurationMs: Long,
        transcoding: ScTranscodingDto,
    ): Int? {
        val scTitle = track.title.orEmpty().lowercase()
        val scUser = track.user?.username.orEmpty().lowercase()
        val scGenre = track.genre.orEmpty().lowercase()
        val scTags = track.tagList.orEmpty().lowercase()
        val scDesc = track.description.orEmpty().lowercase()
        val normTitle = targetTitle.lowercase()
        val normCoreTitle = coreTitle.lowercase()
        val normArtist = targetArtist.substringBefore(",").substringBefore("&").trim().lowercase()
        val artistVariants = artistVariantsFor(targetArtist)
        val expectedBlob = "$normTitle $normArtist"
        val metadataBlob = "$scTitle\n$scGenre\n$scTags\n$scDesc"
        val titleAndTagsBlob = "$scTitle\n$scGenre\n$scTags"
        val titleAndUserBlob = "$scTitle\n$scUser"

        // Reject raw audio file dumps (e.g. "nirvana-come as you are.mp3") which are commonly re-recorded covers/rips
        if (AUDIO_EXT_IN_TITLE_REGEX.containsMatchIn(scTitle)) {
            return null
        }
        // Reject mashup " x " / " vs " uploads unless requested by the target title/artist
        if (!expectedBlob.contains(" x ") && !expectedBlob.contains(" vs ") && MASHUP_SEP_REGEX.containsMatchIn(scTitle)) {
            return null
        }

        // Disqualify covers, remixes, DJ mixes, slowed/sped-up edits, phonk, bootlegs, live/parodies
        // unless the user explicitly requested that variant in the track title or artist name.
        for ((keyword, regex) in DISQUALIFY_KEYWORD_REGEXES) {
            if (!expectedBlob.contains(keyword) && regex.containsMatchIn(metadataBlob)) {
                return null
            }
        }
        for ((keyword, regex) in TITLE_OR_TAGS_ONLY_DISQUALIFY_REGEXES) {
            if (!expectedBlob.contains(keyword) && regex.containsMatchIn(titleAndTagsBlob)) {
                return null
            }
        }
        for ((keyword, regex) in TITLE_OR_USER_DISQUALIFY_REGEXES) {
            if (!expectedBlob.contains(keyword) && regex.containsMatchIn(titleAndUserBlob)) {
                return null
            }
        }
        for ((keyword, regex) in UPLOADER_DISQUALIFY_REGEXES) {
            if (!expectedBlob.contains(keyword) && regex.containsMatchIn(scUser)) {
                return null
            }
        }

        val plays = track.playbackCount
        val isVerified = track.user?.verified == true
        val scUserMatchesArtist = artistVariants.any { scUser.contains(it) }
        val titleMatchesExactly = scTitle == normTitle || scTitle == normCoreTitle ||
            artistVariants.any { a -> scTitle == "$a - $normCoreTitle" || scTitle == "$normCoreTitle - $a" }
        val titleMatchesFull = titleMatchesExactly || scTitle.contains(normTitle) || scTitle.contains(normCoreTitle)
        val titleTokens = normCoreTitle.split(TOKEN_SPLIT_REGEX).filter { it.length >= 2 }
        val matchedTitleTokens = titleTokens.count { scTitle.contains(it) }
        val titleMatches = titleMatchesFull ||
            (titleTokens.isNotEmpty() && matchedTitleTokens * 2 >= titleTokens.size && matchedTitleTokens >= 1)

        if (!titleMatches) {
            return null
        }

        // If a verified account is someone else's artist profile uploading this song title, it's a cover/remix
        if (isVerified && artistVariants.isNotEmpty() && !scUserMatchesArtist) {
            return null
        }

        val artistMatchesPrimary = artistVariants.isNotEmpty() && artistVariants.any { a ->
            scTitle.contains(a) || scUser.contains(a) || scTags.contains(a) || scDesc.contains(a)
        }
        val featuredMatched = featuredArtists.any { feat ->
            val f = feat.lowercase()
            scTitle.contains(f) || scUser.contains(f) || scTags.contains(f) || scDesc.contains(f)
        }
        val artistMatched = artistVariants.isEmpty() || artistMatchesPrimary || featuredMatched

        // Avoid unrelated tracks with the same title unless it's a very popular exact-title upload
        if (!artistMatched && (!titleMatchesExactly || (plays ?: 0L) < 100_000L)) {
            return null
        }

        // Reject low-playcount amateur/phone-mic/tribute uploads unless uploaded by the verified artist
        if (plays != null && plays < 15_000L && !(isVerified && scUserMatchesArtist)) {
            return null
        }
        // Unverified uploaders whose username doesn't match the artist frequently host unlabeled covers
        if (!isVerified && !scUserMatchesArtist && (plays ?: 0L) < 50_000L) {
            return null
        }

        // Tight duration sanity check so remixes, extended mixes, and sped-up cuts never pass
        if (targetDurationMs > 0L && track.duration > 0L) {
            val diff = abs(track.duration - targetDurationMs)
            val maxAllowedDiff = maxOf(12_000L, (targetDurationMs * 0.08).toLong())
            if (diff > maxAllowedDiff) {
                return null
            }
        }

        var score = 0

        score += when {
            titleMatchesExactly -> 32
            scTitle.contains(normCoreTitle) -> 22
            else -> matchedTitleTokens * 6
        }

        if (artistVariants.isNotEmpty()) {
            if (artistMatchesPrimary) {
                score += 24
            } else if (featuredMatched) {
                score += 18
            } else {
                score -= 12
            }
        }

        if (featuredMatched) {
            score += 18
        }

        if (!isVerified && !scUserMatchesArtist) {
            score -= 18
        }

        if (targetDurationMs > 0L && track.duration > 0L) {
            val diff = abs(track.duration - targetDurationMs)
            score += when {
                diff <= 5_000L -> 40
                diff <= 10_000L -> 24
                else -> 8
            }
        }

        if (plays != null) {
            score += when {
                plays >= 1_000_000L -> 32
                plays >= 200_000L -> 25
                plays >= 50_000L -> 18
                plays >= 10_000L -> 8
                else -> 0
            }
        }

        if (isVerified && scUserMatchesArtist) {
            score += 22
        }

        if (scTitle.contains("official audio") || scTitle.contains("original")) {
            score += 8
        }

        if (transcoding.format?.protocol == "progressive") {
            score += 4
        }

        return score
    }

    private fun stripBracketNoise(title: String): String {
        return title
            .replace(BRACKET_CONTENT_REGEX, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }

    private fun extractFeaturedArtists(title: String): List<String> {
        return FEAT_ARTIST_REGEX.findAll(title)
            .map { match ->
                match.groupValues[1]
                    .ifBlank { match.groupValues[2] }
                    .replace(Regex("(?i)\\b(vocal|version|bonus|track|edit|mix|ost)\\b.*"), "")
                    .trim()
            }
            .filter { it.length >= 2 }
            .distinct()
            .toList()
    }

    private suspend fun getOrFetchClientId(forceRefresh: Boolean = false): String? {
        if (!forceRefresh) {
            cachedClientId?.let { return it }
        }
        return clientIdMutex.withLock {
            if (!forceRefresh) {
                cachedClientId?.let { return@withLock it }
            }
            val html = executeGet("https://soundcloud.com") ?: return@withLock null
            val scriptUrls = SCRIPT_REGEX.findAll(html).map { it.value }.toList().takeLast(6).reversed()
            for (scriptUrl in scriptUrls) {
                val js = executeGet(scriptUrl) ?: continue
                val match = CLIENT_ID_REGEX.find(js)
                if (match != null) {
                    val found = match.groupValues[1]
                    cachedClientId = found
                    Log.d(TAG, "Fetched SoundCloud client_id")
                    return@withLock found
                }
            }
            null
        }
    }

    private fun executeGet(url: String): String? {
        return try {
            val request = Request.Builder()
                .url(url)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36",
                )
                .build()
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    response.body?.string()
                } else {
                    Log.w(TAG, "HTTP ${response.code} for $url")
                    null
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Request failed for $url: ${e.message}")
            null
        }
    }

    private fun cacheKey(title: String, artist: String): String =
        "${artist.trim().lowercase()}|${title.trim().lowercase()}"

    private companion object {
        const val TAG = "SoundCloudResolver"
        const val MIN_ACCEPTABLE_SCORE = 45
        val SUPPORTED_PROTOCOLS = setOf("progressive", "hls")
        val SCRIPT_REGEX = Regex("""https://a-v2\.sndcdn\.com/assets/[^"'\s]+\.js""")
        val CLIENT_ID_REGEX = Regex("""client_id\s*[:=]\s*["']([a-zA-Z0-9]{20,64})["']""")
        val TOKEN_SPLIT_REGEX = Regex("""[\s\-–—_/.,!?()\[\]]+""")
        val BRACKET_CONTENT_REGEX = Regex("""\([^)]*\)|\[[^\]]*]""")
        val MULTI_SPACE_REGEX = Regex("""\s+""")
        val FEAT_ARTIST_REGEX = Regex("""(?i)(?:feat\.?|ft\.?|featuring)\s+([^)\]]+)|[\[(]([^/\])]+?)\s+vocal\s+version[^)\]]*[\])]""")
        val AUDIO_EXT_IN_TITLE_REGEX = Regex("""(?i)\.(mp3|wav|m4a|flac|ogg)(?:\s|$)""")
        val MASHUP_SEP_REGEX = Regex("""(?i)\s+(?:x|vs\.?)\s+""")

        private fun wordRegex(term: String): Regex =
            Regex("(?<![\\p{L}\\p{N}])${Regex.escape(term)}(?![\\p{L}\\p{N}])")

        val DISQUALIFY_KEYWORD_REGEXES: List<Pair<String, Regex>> = listOf(
            "cover",
            "covers",
            "coversong",
            "кавер",
            "каверы",
            "перепевка",
            "перепел",
            "перепела",
            "под гитару",
            "на гитаре",
            "акустика",
            "acoustic",
            "unplugged",
            "karaoke",
            "караоке",
            "tribute",
            "parody",
            "parodie",
            "пародия",
            "female version",
            "male version",
            "vocal cover",
            "guitar cover",
            "piano cover",
            "ukulele",
            "cello",
            "violin",
            "flute",
            "choir",
            "acapella",
            "a cappella",
            "phone mic",
            "диктофон",
            "remake",
            "ремейк",
            "instrumental",
            "инструментал",
            "минус",
            "minus",
            "remix",
            "re-mix",
            "rmx",
            "ремикс",
            "ремиксы",
            "slowed",
            "reverb",
            "reverbed",
            "sped up",
            "speed up",
            "nightcore",
            "daycore",
            "8d",
            "mashup",
            "мэшап",
            "bootleg",
            "frenchcore",
            "hardstyle",
            "dubstep",
            "slap house",
            "bass boosted",
            "bassboost",
            "jazz version",
            "lofi",
            "lo-fi",
            "замедл",
            "ускор",
            "kick edit",
            "demo version",
            "radio edit",
            "club mix",
            "extended mix",
            "dj mix",
            "vip mix",
            "tiktok",
            "tik tok",
            "1 hour",
            "type beat",
            "backing track",
            "ringtone",
            "snippet",
            "teaser",
            "reaction",
            "concert",
            "концерт",
            "лайв",
        ).map { it to wordRegex(it) }

        val TITLE_OR_TAGS_ONLY_DISQUALIFY_REGEXES: List<Pair<String, Regex>> = listOf(
            "live",
            "guitar",
            "piano",
            "sped",
            "flip",
            "rework",
            "refix",
            "dnb",
            "drum & bass",
            "edit",
            "scratch",
            "unreleased",
        ).map { it to wordRegex(it) }

        val TITLE_OR_USER_DISQUALIFY_REGEXES: List<Pair<String, Regex>> = listOf(
            "mix",
            "микс",
            "dj",
            "phonk",
            "фонк",
            "club",
            "extended",
            "pitched",
            "slow",
            "bit",
            "бит",
            "version",
            "версия",
        ).map { it to wordRegex(it) }

        val UPLOADER_DISQUALIFY_REGEXES: List<Pair<String, Regex>> = listOf(
            "cover",
            "covers",
            "cover band",
            "tribute",
            "tribute band",
            "трибьют",
            "karaoke",
            "кавер",
            "караоке",
            "parody",
            "пародия",
            "acoustic",
            "акустика",
            "unplugged",
            "instrumental",
            "инструментал",
            "minus",
            "минус",
            "lofi",
            "lo-fi",
            "remix",
            "ремикс",
            "nightcore",
            "phonk",
            "фонк",
            "slowed",
            "reverb",
            "mashup",
            "bootleg",
            "8d",
            "dj",
        ).map { it to wordRegex(it) }
    }
}
