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
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

@Serializable
data class PipedSearchItemDto(
    @SerialName("url") val url: String? = null,
    @SerialName("type") val type: String? = null,
    @SerialName("title") val title: String? = null,
    @SerialName("uploaderName") val uploaderName: String? = null,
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
)

@Serializable
data class InvidiousAdaptiveFormatDto(
    @SerialName("url") val url: String? = null,
    @SerialName("type") val type: String? = null,
    @SerialName("bitrate") val bitrate: String? = null,
)

@Serializable
data class InvidiousVideoResponseDto(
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
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .build()

    private val pipedBaseUrls = listOf(
        "https://api.piped.private.coffee/",
        "https://pipedapi.ducks.party/",
    )

    private val invidiousBaseUrls = listOf(
        "https://inv.nadeko.net/",
        "https://invidious.nerdvpn.de/",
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

    suspend fun resolveAudioUrl(title: String, artist: String): String? =
        resolveAudioCandidates(title, artist).firstOrNull()

    suspend fun resolvePipedFullUrl(title: String, artist: String): String? = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim()
        val cleanArtist = artist.trim()
        if (cleanTitle.isEmpty()) return@withContext null
        val searchQuery = if (cleanArtist.isNotEmpty()) "$cleanArtist - $cleanTitle" else cleanTitle
        withTimeoutOrNull(2_500L) {
            resolveFromPipedAndInvidious(searchQuery)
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

    suspend fun resolveAudioCandidates(title: String, artist: String): List<String> = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim()
        val cleanArtist = artist.trim()
        if (cleanTitle.isEmpty()) return@withContext emptyList()

        val key = cacheKey(cleanTitle, cleanArtist)
        cache[key]?.takeIf { it.isNotEmpty() }?.let { return@withContext it }

        val searchQuery = if (cleanArtist.isNotEmpty()) "$cleanArtist - $cleanTitle" else cleanTitle
        val deezerQuery = if (cleanArtist.isNotEmpty()) "$cleanArtist $cleanTitle" else cleanTitle
        Log.d("PipedAudioResolver", "Resolving stream candidates for: $searchQuery")

        coroutineScope {
            val pipedDeferred = async {
                withTimeoutOrNull(2_500L) {
                    resolveFromPipedAndInvidious(searchQuery)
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

    private suspend fun resolveFromPipedAndInvidious(searchQuery: String): String? = coroutineScope {
        val pipedTasks = pipedApis.map { (baseUrl, api) ->
            async {
                try {
                    val searchResponse = try {
                        api.search(query = searchQuery, filter = "videos")
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        api.search(query = searchQuery, filter = "all")
                    }
                    val videoItem = searchResponse.items
                        .firstOrNull { (it.type == "stream" || it.url?.contains("watch?v=") == true) && extractVideoId(it.url) != null }
                        ?: searchResponse.items.firstOrNull { extractVideoId(it.url) != null }
                        ?: return@async null
                    val videoId = extractVideoId(videoItem.url) ?: return@async null
                    val streamsResponse = api.getStreams(videoId = videoId)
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
                    normalizeStreamUrl(baseUrl, rawUrl)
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
                    val videoItem = results.firstOrNull { it.type == "video" && !it.videoId.isNullOrBlank() }
                        ?: results.firstOrNull { !it.videoId.isNullOrBlank() }
                        ?: return@async null
                    val videoId = videoItem.videoId ?: return@async null
                    val videoDetails = api.getVideo(videoId)
                    val rawUrl = videoDetails.adaptiveFormats
                        .filter { !it.url.isNullOrBlank() && (it.type?.contains("audio", ignoreCase = true) == true) }
                        .sortedByDescending { (it.bitrate?.toLongOrNull() ?: 0L) }
                        .firstOrNull { it.type?.contains("mp4", ignoreCase = true) == true }?.url
                        ?: videoDetails.adaptiveFormats
                            .filter { !it.url.isNullOrBlank() && (it.type?.contains("audio", ignoreCase = true) == true) }
                            .sortedByDescending { (it.bitrate?.toLongOrNull() ?: 0L) }
                            .firstOrNull()?.url
                    normalizeStreamUrl(baseUrl, rawUrl)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            }
        }

        (pipedTasks + invidiousTasks).awaitAll().firstOrNull { !it.isNullOrBlank() }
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
}
