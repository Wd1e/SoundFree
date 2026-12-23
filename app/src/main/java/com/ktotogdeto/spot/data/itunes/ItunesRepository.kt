package com.ktotogdeto.spot.data.itunes

import com.ktotogdeto.spot.model.CatalogTrackSearchResult
import kotlinx.coroutines.CancellationException

class ItunesRepository(
    private val api: ItunesSearchApi = ItunesNetworkModule.api,
) {
    suspend fun searchTracks(
        query: String,
        country: String? = null,
    ): Result<List<CatalogTrackSearchResult>> {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) {
            return Result.success(emptyList())
        }
        return try {
            var response = api.searchTracks(term = cleanQuery, country = country)
            if (response.results.isEmpty() && country == null && cleanQuery.any { it in '\u0400'..'\u04FF' }) {
                response = api.searchTracks(term = cleanQuery, country = "RU")
            }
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

    suspend fun findBestPreviewUrl(
        title: String,
        artist: String,
        sourceTrackId: String? = null,
    ): String? {
        val cleanId = sourceTrackId?.trim()?.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
        if (cleanId != null) {
            try {
                val lookup = api.lookupTrack(id = cleanId)
                val url = lookup.results.firstOrNull { !it.previewUrl.isNullOrBlank() }?.previewUrl?.trim()
                if (!url.isNullOrBlank()) return url
                val ruLookup = api.lookupTrack(id = cleanId, country = "RU")
                val ruUrl = ruLookup.results.firstOrNull { !it.previewUrl.isNullOrBlank() }?.previewUrl?.trim()
                if (!ruUrl.isNullOrBlank()) return ruUrl
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Fall back to search
            }
        }

        val cleanTitle = title.trim()
        val cleanArtist = artist.trim()
        val query = listOf(cleanArtist, cleanTitle).filter { it.isNotEmpty() }.joinToString(" ")
        if (query.isEmpty()) return null

        val primaryResults = searchTracks(query).getOrNull().orEmpty()
        val bestPrimary = pickBestMatch(primaryResults, cleanTitle, cleanArtist)
        if (bestPrimary != null) return bestPrimary

        val ruResults = searchTracks(query, country = "RU").getOrNull().orEmpty()
        return pickBestMatch(ruResults, cleanTitle, cleanArtist)
    }

    private fun pickBestMatch(
        results: List<CatalogTrackSearchResult>,
        targetTitle: String,
        targetArtist: String,
    ): String? {
        val withPreview = results.filter { !it.previewUrl.isNullOrBlank() }
        if (withPreview.isEmpty()) return null

        val normTitle = targetTitle.lowercase()
        val normArtist = targetArtist.substringBefore(",").trim().lowercase()

        return withPreview.maxByOrNull { item ->
            var score = 0
            val itemTitle = item.title.lowercase()
            val itemArtist = item.artist.lowercase()
            if (itemTitle == normTitle) score += 10
            else if (itemTitle.contains(normTitle) || normTitle.contains(itemTitle)) score += 5
            if (normArtist.isNotEmpty() && (itemArtist == normArtist || itemArtist.contains(normArtist))) score += 8
            score
        }?.previewUrl
    }

    private fun upgradeArtworkResolution(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return url
            .replace("100x100bb", "600x600bb")
            .replace("100x100-", "600x600-")
    }
}
