package com.ktotogdeto.spot.data.itunes

import com.ktotogdeto.spot.model.CatalogTrackSearchResult
import kotlinx.coroutines.CancellationException

class ItunesRepository(
    private val api: ItunesSearchApi = ItunesNetworkModule.api,
) {
    suspend fun searchTracks(query: String): Result<List<CatalogTrackSearchResult>> {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) {
            return Result.success(emptyList())
        }
        return try {
            val response = api.searchTracks(term = cleanQuery)
            val tracks = response.results
                .asSequence()
                .filter { !it.trackName.isNullOrBlank() && !it.artistName.isNullOrBlank() }
                .map { dto ->
                    val trackIdStr = dto.trackId?.toString()
                        ?: "${dto.trackName}_${dto.artistName}".hashCode().toString()
                    CatalogTrackSearchResult(
                        sourceTrackId = trackIdStr,
                        title = dto.trackName.orEmpty().trim(),
                        artist = dto.artistName.orEmpty().trim(),
                        albumName = dto.collectionName?.trim()?.takeIf { it.isNotEmpty() },
                        artworkUrl = upgradeArtworkResolution(dto.artworkUrl100),
                        durationMs = (dto.trackTimeMillis ?: 0L).coerceAtLeast(0L),
                        audioUrl = null,
                        previewUrl = dto.previewUrl?.trim()?.takeIf { it.isNotEmpty() },
                        externalUrl = dto.trackViewUrl?.trim()?.takeIf { it.isNotEmpty() },
                    )
                }
                .distinctBy { it.sourceTrackId }
                .toList()
            Result.success(tracks)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun upgradeArtworkResolution(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return url
            .replace("100x100bb", "600x600bb")
            .replace("100x100-", "600x600-")
    }
}
