package com.ktotogdeto.spot.data.audio

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs

@Serializable
data class PipedSearchItemDto(
    @SerialName("url") val url: String? = null,
    @SerialName("type") val type: String? = null,
    @SerialName("title") val title: String? = null,
    @SerialName("uploaderName") val uploaderName: String? = null,
    @SerialName("duration") val duration: Long? = null,
)

@Serializable
data class PipedSearchResultDto(
    @SerialName("items") val items: List<PipedSearchItemDto> = emptyList(),
)

@Serializable
data class PipedAudioStreamDto(
    @SerialName("url") val url: String? = null,
    @SerialName("format") val format: String? = null,
    @SerialName("quality") val quality: String? = null,
    @SerialName("mimeType") val mimeType: String? = null,
    @SerialName("bitrate") val bitrate: Long? = null,
)

@Serializable
data class PipedStreamsResponseDto(
    @SerialName("duration") val duration: Long? = null,
    @SerialName("audioStreams") val audioStreams: List<PipedAudioStreamDto> = emptyList(),
)

interface PipedApi {
    @GET("search")
    suspend fun search(
        @Query("q") query: String,
        @Query("filter") filter: String = "videos",
    ): PipedSearchResultDto

    @GET("streams/{videoId}")
    suspend fun getStreams(
        @Path("videoId") videoId: String,
    ): PipedStreamsResponseDto
}

@Serializable
data class InvidiousSearchItemDto(
    @SerialName("type") val type: String? = null,
    @SerialName("videoId") val videoId: String? = null,
    @SerialName("title") val title: String? = null,
    @SerialName("author") val author: String? = null,
    @SerialName("lengthSeconds") val lengthSeconds: Long? = null,
)

@Serializable
data class InvidiousAdaptiveFormatDto(
    @SerialName("url") val url: String? = null,
    @SerialName("type") val type: String? = null,
    @SerialName("bitrate") val bitrate: String? = null,
)

@Serializable
data class InvidiousVideoResponseDto(
    @SerialName("lengthSeconds") val lengthSeconds: Long? = null,
    @SerialName("adaptiveFormats") val adaptiveFormats: List<InvidiousAdaptiveFormatDto> = emptyList(),
)

interface InvidiousApi {
    @GET("api/v1/search")
    suspend fun search(
        @Query("q") query: String,
        @Query("type") type: String = "video",
    ): List<InvidiousSearchItemDto>

    @GET("api/v1/videos/{videoId}")
    suspend fun getVideo(
        @Path("videoId") videoId: String,
    ): InvidiousVideoResponseDto
}

@Serializable
data class DeezerArtistDto(
    @SerialName("name") val name: String? = null,
)

@Serializable
data class DeezerTrackDto(
    @SerialName("id") val id: Long? = null,
    @SerialName("title") val title: String? = null,
    @SerialName("artist") val artist: DeezerArtistDto? = null,
    @SerialName("preview") val preview: String? = null,
)

@Serializable
data class DeezerSearchResponseDto(
    @SerialName("data") val data: List<DeezerTrackDto> = emptyList(),
)

interface DeezerApi {
    @GET("search")
    suspend fun search(
        @Query("q") query: String,
        @Query("limit") limit: Int = 10,
    ): DeezerSearchResponseDto
}

object PipedNetworkModule {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val okHttpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val request = chain.request().newBuilder()
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36",
                )
                .header("Accept", "application/json")
                .build()
            chain.proceed(request)
        }
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    private val pipedBaseUrls = listOf(
        "https://api.piped.private.coffee/",
        "https://pipedapi.ducks.party/",
        "https://pipedapi.kavin.rocks/",
    )

    private val invidiousBaseUrls = listOf(
        "https://inv.nadeko.net/",
        "https://invidious.nerdvpn.de/",
        "https://yewtu.be/",
    )

    private fun createPipedApi(baseUrl: String): PipedApi {
        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(PipedApi::class.java)
    }

    private fun createInvidiousApi(baseUrl: String): InvidiousApi {
        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(InvidiousApi::class.java)
    }

    internal val directOkHttpClient = okHttpClient

    val pipedApis: List<Pair<String, PipedApi>> by lazy {
        pipedBaseUrls.map { it to createPipedApi(it) }
    }

    val invidiousApis: List<Pair<String, InvidiousApi>> by lazy {
        invidiousBaseUrls.map { it to createInvidiousApi(it) }
    }

    val deezerApi: DeezerApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.deezer.com/")
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(DeezerApi::class.java)
    }
}

class PipedAudioResolverRepository(
    private val pipedApis: List<Pair<String, PipedApi>> = PipedNetworkModule.pipedApis,
    private val invidiousApis: List<Pair<String, InvidiousApi>> = PipedNetworkModule.invidiousApis,
    private val deezerApi: DeezerApi = PipedNetworkModule.deezerApi,
) {
    private val cache = ConcurrentHashMap<String, List<String>>()

    fun invalidateCache(title: String, artist: String) {
        val key = cacheKey(title, artist)
        cache.remove(key)
    }

    suspend fun resolveAudioUrl(title: String, artist: String, targetDurationMs: Long = 0L): String? =
        resolveAudioCandidates(title, artist, targetDurationMs).firstOrNull()

    suspend fun resolvePipedFullUrl(
        title: String,
        artist: String,
        targetDurationMs: Long = 0L,
    ): String? = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim()
        val cleanArtist = artist.trim()
        if (cleanTitle.isEmpty()) return@withContext null
        val searchQuery = if (cleanArtist.isNotEmpty()) {
            "$cleanArtist - $cleanTitle official audio"
        } else {
            "$cleanTitle official audio"
        }
        withTimeoutOrNull(5_500L) {
            resolveFromPipedAndInvidious(
                searchQuery = searchQuery,
                targetTitle = cleanTitle,
                targetArtist = cleanArtist,
                targetDurationMs = targetDurationMs,
            )
        }
    }

    suspend fun resolveDeezerPreviewUrl(title: String, artist: String): String? = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim()
        val cleanArtist = artist.trim()
        if (cleanTitle.isEmpty()) return@withContext null
        val deezerQuery = if (cleanArtist.isNotEmpty()) "$cleanArtist $cleanTitle" else cleanTitle
        withTimeoutOrNull(4_000L) {
            resolveFromDeezer(deezerQuery, cleanTitle, cleanArtist)
        }
    }

    suspend fun resolveAudioCandidates(
        title: String,
        artist: String,
        targetDurationMs: Long = 0L,
    ): List<String> = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim()
        val cleanArtist = artist.trim()
        if (cleanTitle.isEmpty()) return@withContext emptyList()

        val key = cacheKey(cleanTitle, cleanArtist)
        cache[key]?.takeIf { it.isNotEmpty() }?.let { return@withContext it }

        val searchQuery = if (cleanArtist.isNotEmpty()) {
            "$cleanArtist - $cleanTitle official audio"
        } else {
            "$cleanTitle official audio"
        }
        val deezerQuery = if (cleanArtist.isNotEmpty()) "$cleanArtist $cleanTitle" else cleanTitle
        Log.d("PipedAudioResolver", "Resolving stream candidates for: $searchQuery")

        coroutineScope {
            val pipedDeferred = async {
                withTimeoutOrNull(5_500L) {
                    resolveFromPipedAndInvidious(
                        searchQuery = searchQuery,
                        targetTitle = cleanTitle,
                        targetArtist = cleanArtist,
                        targetDurationMs = targetDurationMs,
                    )
                }
            }
            val deezerDeferred = async {
                withTimeoutOrNull(4_000L) {
                    resolveFromDeezer(deezerQuery, cleanTitle, cleanArtist)
                }
            }

            val candidates = buildList {
                pipedDeferred.await()?.let { add(it) }
                deezerDeferred.await()?.let { add(it) }
            }.distinct()

            if (candidates.isNotEmpty()) {
                cache[key] = candidates
            }
            candidates
        }
    }

    private suspend fun resolveFromPipedAndInvidious(
        searchQuery: String,
        targetTitle: String,
        targetArtist: String,
        targetDurationMs: Long,
    ): String? = coroutineScope {
        val pipedTasks = pipedApis.map { (baseUrl, api) ->
            async {
                try {
                    val searchResponse = try {
                        api.search(query = searchQuery, filter = "music_songs")
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        try {
                            api.search(query = searchQuery, filter = "videos")
                        } catch (e2: CancellationException) {
                            throw e2
                        } catch (_: Exception) {
                            api.search(query = searchQuery, filter = "all")
                        }
                    }

                    val candidates = searchResponse.items
                        .mapNotNull { item ->
                            val videoId = extractVideoId(item.url) ?: return@mapNotNull null
                            val score = scoreVideoCandidate(
                                candidateTitle = item.title.orEmpty(),
                                candidateChannel = item.uploaderName.orEmpty(),
                                candidateDurationSec = item.duration ?: 0L,
                                targetTitle = targetTitle,
                                targetArtist = targetArtist,
                                targetDurationMs = targetDurationMs,
                            ) ?: return@mapNotNull null
                            Triple(score, videoId, item)
                        }
                        .sortedByDescending { it.first }

                    for ((_, videoId, _) in candidates.take(2)) {
                        val streamsResponse = api.getStreams(videoId = videoId)
                        if (!isStreamDurationAcceptable(streamsResponse.duration ?: 0L, targetDurationMs)) {
                            continue
                        }
                        val rawUrl = streamsResponse.audioStreams
                            .filter { !it.url.isNullOrBlank() }
                            .let { streams ->
                                streams.sortedByDescending { it.bitrate ?: 0L }
                                    .firstOrNull {
                                        it.mimeType?.contains("mp4", ignoreCase = true) == true ||
                                            it.format?.contains("M4A", ignoreCase = true) == true
                                    }?.url
                                    ?: streams.sortedByDescending { it.bitrate ?: 0L }.firstOrNull()?.url
                            }
                        val normalized = normalizeStreamUrl(baseUrl, rawUrl)
                        if (!normalized.isNullOrBlank()) return@async normalized
                    }
                    null
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            }
        }

        val invidiousTasks = invidiousApis.map { (baseUrl, api) ->
            async {
                try {
                    val results = api.search(query = searchQuery, type = "video")
                    val candidates = results
                        .mapNotNull { item ->
                            val videoId = item.videoId?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                            val score = scoreVideoCandidate(
                                candidateTitle = item.title.orEmpty(),
                                candidateChannel = item.author.orEmpty(),
                                candidateDurationSec = item.lengthSeconds ?: 0L,
                                targetTitle = targetTitle,
                                targetArtist = targetArtist,
                                targetDurationMs = targetDurationMs,
                            ) ?: return@mapNotNull null
                            Triple(score, videoId, item)
                        }
                        .sortedByDescending { it.first }

                    for ((_, videoId, _) in candidates.take(2)) {
                        val videoDetails = api.getVideo(videoId)
                        if (!isStreamDurationAcceptable(videoDetails.lengthSeconds ?: 0L, targetDurationMs)) {
                            continue
                        }
                        val rawUrl = videoDetails.adaptiveFormats
                            .filter { !it.url.isNullOrBlank() && (it.type?.contains("audio", ignoreCase = true) == true) }
                            .sortedByDescending { (it.bitrate?.toLongOrNull() ?: 0L) }
                            .firstOrNull { it.type?.contains("mp4", ignoreCase = true) == true }?.url
                            ?: videoDetails.adaptiveFormats
                                .filter { !it.url.isNullOrBlank() && (it.type?.contains("audio", ignoreCase = true) == true) }
                                .sortedByDescending { (it.bitrate?.toLongOrNull() ?: 0L) }
                                .firstOrNull()?.url
                        val normalized = normalizeStreamUrl(baseUrl, rawUrl)
                        if (!normalized.isNullOrBlank()) return@async normalized
                    }
                    null
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            }
        }

        val youtubeDirectTask = async {
            resolveViaYouTubeDirect(
                targetTitle = targetTitle,
                targetArtist = targetArtist,
                targetDurationMs = targetDurationMs,
            )
        }

        val allResults = (listOf(youtubeDirectTask) + pipedTasks + invidiousTasks).awaitAll()
        allResults.firstOrNull { !it.isNullOrBlank() }
    }

    private fun resolveViaYouTubeDirect(
        targetTitle: String,
        targetArtist: String,
        targetDurationMs: Long,
    ): String? {
        return try {
            val coreTitle = targetTitle.replace(BRACKET_CONTENT_REGEX, " ").replace(MULTI_SPACE_REGEX, " ").trim()
                .ifEmpty { targetTitle }
            val queryArtist = targetArtist.substringBefore(",").substringBefore("&").trim()
            val cleanQuery = listOf(queryArtist, coreTitle).filter { it.isNotEmpty() }.joinToString(" ")
            val searchPayload = """
                {"context":{"client":{"clientName":"WEB_REMIX","clientVersion":"1.20241218.01.00","hl":"en","gl":"US"}},"query":${escapeJson(cleanQuery)}}
            """.trimIndent()
            val searchReq = Request.Builder()
                .url("https://music.youtube.com/youtubei/v1/search?prettyPrint=false")
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0.0.0 Safari/537.36")
                .header("Content-Type", "application/json")
                .post(searchPayload.toRequestBody("application/json".toMediaType()))
                .build()
            val searchBody = PipedNetworkModule.directOkHttpClient.newCall(searchReq).execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body?.string()
            } ?: return null

            val videoIds = YT_VIDEO_ID_REGEX.findAll(searchBody)
                .map { it.groupValues[1] }
                .distinct()
                .take(4)
                .toList()
            if (videoIds.isEmpty()) return null

            for (videoId in videoIds) {
                val playerUrl = resolveYouTubePlayerAudioUrl(
                    videoId = videoId,
                    targetTitle = targetTitle,
                    targetArtist = targetArtist,
                    targetDurationMs = targetDurationMs,
                )
                if (!playerUrl.isNullOrBlank()) return playerUrl
            }
            null
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private fun resolveYouTubePlayerAudioUrl(
        videoId: String,
        targetTitle: String,
        targetArtist: String,
        targetDurationMs: Long,
    ): String? {
        val clients = listOf(
            Triple(
                "ANDROID_VR",
                "1.56.21",
                "com.google.android.apps.youtube.vr.oculus/1.56.21 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
            ),
            Triple(
                "TVHTML5",
                "7.20241218.18.00",
                "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version",
            ),
        )
        for ((clientName, clientVersion, userAgent) in clients) {
            val payload = """
                {"context":{"client":{"clientName":"$clientName","clientVersion":"$clientVersion","hl":"en","gl":"US"}},"videoId":"$videoId","contentCheckOk":true,"racyCheckOk":true}
            """.trimIndent()
            val req = Request.Builder()
                .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
                .header("User-Agent", userAgent)
                .header("Content-Type", "application/json")
                .post(payload.toRequestBody("application/json".toMediaType()))
                .build()
            val body = try {
                PipedNetworkModule.directOkHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) null else resp.body?.string()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            } ?: continue

            val root = runCatching { Json.parseToJsonElement(body).jsonObject }.getOrNull() ?: continue
            val status = root["playabilityStatus"]?.jsonObject?.get("status")?.jsonPrimitive?.contentOrNull
            if (status != "OK") continue

            val videoDetails = root["videoDetails"]?.jsonObject
            val candidateTitle = videoDetails?.get("title")?.jsonPrimitive?.contentOrNull.orEmpty()
            val candidateAuthor = videoDetails?.get("author")?.jsonPrimitive?.contentOrNull.orEmpty()
            val candidateDurSec = videoDetails?.get("lengthSeconds")?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
            if (candidateTitle.isNotBlank()) {
                val validScore = scoreVideoCandidate(
                    candidateTitle = candidateTitle,
                    candidateChannel = candidateAuthor,
                    candidateDurationSec = candidateDurSec,
                    targetTitle = targetTitle,
                    targetArtist = targetArtist,
                    targetDurationMs = targetDurationMs,
                )
                if (validScore == null) continue
            } else if (!isStreamDurationAcceptable(candidateDurSec, targetDurationMs)) {
                continue
            }

            val adaptive = root["streamingData"]?.jsonObject?.get("adaptiveFormats")?.jsonArray ?: continue
            val bestAudio = adaptive
                .mapNotNull { it as? JsonObject }
                .filter { obj ->
                    val mime = obj["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val url = obj["url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    mime.contains("audio/", ignoreCase = true) && url.startsWith("https://")
                }
                .sortedByDescending { obj ->
                    val isMp4 = obj["mimeType"]?.jsonPrimitive?.contentOrNull?.contains("mp4", ignoreCase = true) == true
                    val bitrate = obj["bitrate"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
                    (if (isMp4) 1_000_000_000L else 0L) + bitrate
                }
                .firstOrNull()
            val resolvedUrl = bestAudio?.get("url")?.jsonPrimitive?.contentOrNull
            if (!resolvedUrl.isNullOrBlank()) {
                Log.d("PipedAudioResolver", "Resolved via YouTube Innertube ($clientName): $candidateTitle ($candidateDurSec s)")
                return resolvedUrl
            }
        }
        return null
    }

    private fun escapeJson(value: String): String {
        val escaped = value
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", " ")
        return "\"$escaped\""
    }

    private suspend fun resolveFromDeezer(
        query: String,
        targetTitle: String,
        targetArtist: String,
    ): String? {
        return try {
            val response = deezerApi.search(query = query)
            val withPreview = response.data.filter {
                val p = it.preview?.trim()
                !p.isNullOrBlank() && (p.startsWith("https://") || p.startsWith("http://"))
            }
            if (withPreview.isEmpty()) return null

            val normTitle = targetTitle.lowercase()
            val normArtist = targetArtist.substringBefore(",").trim().lowercase()
            withPreview.maxByOrNull { item ->
                var score = 0
                val itemTitle = item.title.orEmpty().lowercase()
                val itemArtist = item.artist?.name.orEmpty().lowercase()
                if (itemTitle == normTitle) score += 10
                else if (itemTitle.contains(normTitle) || normTitle.contains(itemTitle)) score += 5
                if (normArtist.isNotEmpty() && (itemArtist == normArtist || itemArtist.contains(normArtist))) score += 8
                score
            }?.preview?.trim()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PipedAudioResolver", "Deezer search failed: ${e.message}")
            null
        }
    }

    private fun cacheKey(title: String, artist: String): String =
        "${artist.trim().lowercase()}|${title.trim().lowercase()}"

    private fun normalizeStreamUrl(baseUrl: String, url: String?): String? {
        val clean = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return when {
            clean.startsWith("https://") || clean.startsWith("http://") -> clean
            clean.startsWith("/") -> baseUrl.trimEnd('/') + clean
            else -> null
        }
    }

    private fun extractVideoId(url: String?): String? {
        if (url.isNullOrBlank()) return null
        if (!url.contains("watch") && !url.contains("v=")) return null
        return when {
            url.contains("v=") -> url.substringAfter("v=").substringBefore("&").substringBefore("?")
            url.contains("/shorts/") -> url.substringAfter("/shorts/").substringBefore("&").substringBefore("?")
            url.startsWith("/") -> url.removePrefix("/").substringAfter("v=").substringBefore("&").substringBefore("?")
            else -> url.substringBefore("&").substringBefore("?")
        }
    }

    internal companion object {
        private val TOKEN_SPLIT_REGEX = Regex("""[\s\-–—_/.,!?()\[\]]+""")
        private val BRACKET_CONTENT_REGEX = Regex("""\([^)]*\)|\[[^\]]*]""")
        private val MULTI_SPACE_REGEX = Regex("""\s+""")

        private val YT_VIDEO_ID_REGEX = Regex(""""videoId"\s*:\s*"([A-Za-z0-9_-]{11})"""")

        private fun wordRegex(term: String): Regex =
            Regex("(?<![\\p{L}\\p{N}])${Regex.escape(term)}(?![\\p{L}\\p{N}])")

        private val DISQUALIFY_VIDEO_REGEXES = listOf(
            "remix", "re-mix", "rmx", "ремикс", "cover", "кавер", "karaoke", "караоке",
            "slowed", "reverb", "reverbed", "sped up", "speed up", "sped", "nightcore", "daycore",
            "mashup", "мэшап", "bootleg", "8d", "bass boosted", "bassboost", "phonk", "фонк",
            "lofi", "lo-fi", "instrumental", "инструментал", "минус", "minus", "acoustic", "акустика",
            "unplugged", "live", "concert", "концерт", "лайв", "reaction", "реакция",
            "tutorial", "piano", "guitar", "ukulele", "violin", "dj", "mix", "микс",
            "edit", "flip", "rework", "refix", "tribute", "parody", "пародия",
            "1 hour", "10 hours", "loop", "shorts", "замедл", "ускор", "type beat",
        ).map { it to wordRegex(it) }

        internal fun isStreamDurationAcceptable(durationSec: Long, targetDurationMs: Long): Boolean {
            if (durationSec <= 0L) return true
            if (durationSec <= 45L) return false
            if (targetDurationMs <= 0L) return durationSec <= 900L
            val diffMs = abs(durationSec * 1000L - targetDurationMs)
            val maxDiff = maxOf(15_000L, (targetDurationMs * 0.10).toLong())
            return diffMs <= maxDiff
        }

        internal fun scoreVideoCandidate(
            candidateTitle: String,
            candidateChannel: String,
            candidateDurationSec: Long,
            targetTitle: String,
            targetArtist: String,
            targetDurationMs: Long,
        ): Int? {
            val lowerTitle = candidateTitle.lowercase()
            val lowerChannel = candidateChannel.lowercase()
            if (lowerTitle.isBlank()) return null

            val normTargetTitle = targetTitle.trim().lowercase()
            val coreTitle = normTargetTitle
                .replace(BRACKET_CONTENT_REGEX, " ")
                .replace(MULTI_SPACE_REGEX, " ")
                .trim()
                .ifEmpty { normTargetTitle }
            val normArtist = targetArtist.substringBefore(",").substringBefore("&").trim().lowercase()
            val artistVariants = listOfNotNull(
                normArtist.takeIf { it.isNotEmpty() },
                normArtist.removePrefix("the ").trim().takeIf { it.isNotEmpty() },
            ).distinct()
            val expectedBlob = "$normTargetTitle $normArtist"
            val candidateBlob = "$lowerTitle\n$lowerChannel"

            for ((keyword, regex) in DISQUALIFY_VIDEO_REGEXES) {
                if (!expectedBlob.contains(keyword) && regex.containsMatchIn(candidateBlob)) {
                    return null
                }
            }

            if (!isStreamDurationAcceptable(candidateDurationSec, targetDurationMs)) {
                return null
            }

            val titleTokens = coreTitle.split(TOKEN_SPLIT_REGEX).filter { it.length >= 2 }
            val matchedTokens = titleTokens.count { lowerTitle.contains(it) }
            val titleMatch = lowerTitle.contains(normTargetTitle) ||
                lowerTitle.contains(coreTitle) ||
                (titleTokens.isNotEmpty() && matchedTokens * 2 >= titleTokens.size && matchedTokens >= 1)
            if (!titleMatch) return null

            val artistMatch = artistVariants.isEmpty() ||
                artistVariants.any { a -> lowerTitle.contains(a) || lowerChannel.contains(a) }
            val isTopicOrOfficialChannel = lowerChannel.endsWith("- topic") ||
                lowerChannel.contains("vevo") ||
                lowerChannel.contains("official")
            if (!artistMatch && !isTopicOrOfficialChannel) {
                return null
            }

            var score = 0
            if (lowerTitle.contains(normTargetTitle)) score += 30
            else if (lowerTitle.contains(coreTitle)) score += 22
            else score += matchedTokens * 6

            if (artistVariants.isNotEmpty() && artistVariants.any { a -> lowerTitle.contains(a) || lowerChannel.contains(a) }) {
                score += 24
            }
            if (lowerChannel.endsWith("- topic")) score += 26
            if (lowerTitle.contains("official audio") || lowerTitle.contains("audio")) score += 12
            if (lowerChannel.contains("vevo") || lowerChannel.contains("official")) score += 10

            if (targetDurationMs > 0L && candidateDurationSec > 0L) {
                val diffMs = abs(candidateDurationSec * 1000L - targetDurationMs)
                score += when {
                    diffMs <= 5_000L -> 35
                    diffMs <= 10_000L -> 22
                    else -> 8
                }
            }
            return score
        }
    }
}
