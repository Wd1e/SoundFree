package com.ktotogdeto.spot.data.audio

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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

object PipedNetworkModule {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val okHttpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val request = chain.request().newBuilder()
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
                .header("Accept", "application/json")
                .build()
            chain.proceed(request)
        }
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private val pipedBaseUrls = listOf(
        "https://pipedapi.kavin.rocks/",
        "https://api.piped.privacydev.net/",
        "https://pipedapi.mha.fi/",
        "https://pipedapi.palvelut.me/",
        "https://pipedapi.adminforge.de/",
    )

    private val invidiousBaseUrls = listOf(
        "https://inv.tux.pizza/",
        "https://invidious.nerdvpn.de/",
        "https://invidious.drgns.space/",
        "https://vid.puffyan.us/",
        "https://invidious.flokinet.to/",
        "https://invidious.privacydev.net/",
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

    val pipedApis: List<PipedApi> by lazy {
        pipedBaseUrls.map { createPipedApi(it) }
    }

    val invidiousApis: List<InvidiousApi> by lazy {
        invidiousBaseUrls.map { createInvidiousApi(it) }
    }
}

class PipedAudioResolverRepository(
    private val pipedApis: List<PipedApi> = PipedNetworkModule.pipedApis,
    private val invidiousApis: List<InvidiousApi> = PipedNetworkModule.invidiousApis,
) {
    private val cache = ConcurrentHashMap<String, String>()

    suspend fun resolveAudioUrl(title: String, artist: String): String? = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim()
        val cleanArtist = artist.trim()
        if (cleanTitle.isEmpty()) return@withContext null

        val cacheKey = "${cleanArtist.lowercase()}|${cleanTitle.lowercase()}"
        cache[cacheKey]?.let { return@withContext it }

        val searchQuery = if (cleanArtist.isNotEmpty()) "$cleanArtist - $cleanTitle" else cleanTitle
        android.util.Log.d("PipedAudioResolver", "Resolving stream for query: $searchQuery")

        for (api in invidiousApis) {
            try {
                val results = api.search(query = searchQuery, type = "video")
                val videoItem = results.firstOrNull { it.type == "video" && !it.videoId.isNullOrBlank() }
                    ?: results.firstOrNull { !it.videoId.isNullOrBlank() }
                    ?: continue
                val videoId = videoItem.videoId ?: continue

                val videoDetails = api.getVideo(videoId)
                val audioUrl = videoDetails.adaptiveFormats
                    .filter { !it.url.isNullOrBlank() && (it.type?.contains("audio", ignoreCase = true) == true) }
                    .sortedByDescending { (it.bitrate?.toLongOrNull() ?: 0L) }
                    .firstOrNull { it.type?.contains("mp4", ignoreCase = true) == true }?.url
                    ?: videoDetails.adaptiveFormats
                        .filter { !it.url.isNullOrBlank() && (it.type?.contains("audio", ignoreCase = true) == true) }
                        .sortedByDescending { (it.bitrate?.toLongOrNull() ?: 0L) }
                        .firstOrNull()?.url ?: continue

                cache[cacheKey] = audioUrl
                return@withContext audioUrl
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                continue
            }
        }

        for (api in pipedApis) {
            try {
                var searchResponse = try {
                    api.search(query = searchQuery, filter = "videos")
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    api.search(query = searchQuery, filter = "all")
                }

                val videoItem = searchResponse.items
                    .firstOrNull { (it.type == "stream" || it.url?.contains("watch?v=") == true) && extractVideoId(it.url) != null }
                    ?: searchResponse.items.firstOrNull { extractVideoId(it.url) != null }
                    ?: continue

                val videoId = extractVideoId(videoItem.url) ?: continue

                val streamsResponse = api.getStreams(videoId = videoId)
                val audioUrl = streamsResponse.audioStreams
                    .filter { !it.url.isNullOrBlank() }
                    .let { streams ->
                        streams.sortedByDescending { it.bitrate ?: 0L }
                            .firstOrNull {
                                it.mimeType?.contains("mp4", ignoreCase = true) == true ||
                                        it.format?.contains("M4A", ignoreCase = true) == true
                            }?.url
                            ?: streams.sortedByDescending { it.bitrate ?: 0L }
                                .firstOrNull()?.url
                    } ?: continue

                cache[cacheKey] = audioUrl
                return@withContext audioUrl
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                continue
            }
        }

        null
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
