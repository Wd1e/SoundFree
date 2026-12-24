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
            val hasCyrillic = cleanQuery.any { it in '\u0400'..'\u04FF' }
            val primaryCountry = country ?: if (hasCyrillic) "RU" else null
            var rawResults = api.searchTracks(
                term = cleanQuery,
                limit = 40,
                country = primaryCountry,
            ).results

            if (country == null && (rawResults.size < 5 || rawResults.count { !isDerivativeTitle(it.trackName, it.collectionName) } < 3)) {
                val secondaryCountry = if (primaryCountry == "RU") null else "RU"
                val secondaryResults = runCatching {
                    api.searchTracks(
                        term = cleanQuery,
                        limit = 40,
                        country = secondaryCountry,
                    ).results
                }.getOrElse { emptyList() }
                if (secondaryResults.isNotEmpty()) {
                    rawResults = (rawResults + secondaryResults).distinctBy { it.trackId ?: "${it.trackName}_${it.artistName}" }
                }
            }

            val queryRequestsDerivative = queryAllowsDerivative(cleanQuery)
            val mapped = rawResults
                .asSequence()
                .filter { !it.trackName.isNullOrBlank() && !it.artistName.isNullOrBlank() }
                .mapIndexedNotNull { index, dto ->
                    val title = dto.trackName.orEmpty().trim()
                    val artist = dto.artistName.orEmpty().trim()
                    val album = dto.collectionName?.trim()?.takeIf { it.isNotEmpty() }
                    if (!queryRequestsDerivative && isSpamOrTribute(title, artist, album)) {
                        return@mapIndexedNotNull null
                    }
                    val trackIdStr = dto.trackId?.toString()
                        ?: "${title}_${artist}".hashCode().toString()
                    IndexedSearchItem(
                        originalIndex = index,
                        isDerivative = !queryRequestsDerivative && isDerivativeTitle(title, album),
                        score = scoreSearchItem(cleanQuery, title, artist, dto.trackTimeMillis ?: 0L),
                        result = CatalogTrackSearchResult(
                            sourceTrackId = trackIdStr,
                            title = title,
                            artist = artist,
                            albumName = album,
                            artworkUrl = upgradeArtworkResolution(dto.artworkUrl100),
                            durationMs = (dto.trackTimeMillis ?: 0L).coerceAtLeast(0L),
                            audioUrl = null,
                            previewUrl = dto.previewUrl?.trim()?.takeIf { it.isNotEmpty() },
                            externalUrl = dto.trackViewUrl?.trim()?.takeIf { it.isNotEmpty() },
                        ),
                    )
                }
                .distinctBy { it.result.sourceTrackId }
                .toList()

            val cleanOriginals = mapped.filterNot { it.isDerivative }
            val pool = if (!queryRequestsDerivative && cleanOriginals.size >= 3) {
                cleanOriginals
            } else {
                mapped
            }

            val ranked = pool
                .sortedWith(
                    compareBy<IndexedSearchItem> { it.isDerivative }
                        .thenByDescending { it.score }
                        .thenBy { it.originalIndex },
                )
                .map { it.result }

            Result.success(ranked)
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

    private data class IndexedSearchItem(
        val originalIndex: Int,
        val isDerivative: Boolean,
        val score: Int,
        val result: CatalogTrackSearchResult,
    )

    internal companion object {
        private val TOKEN_REGEX = Regex("""[\s\-–—_/.,!?()\[\]]+""")

        private val DERIVATIVE_QUERY_TERMS = listOf(
            "remix", "rmx", "ремикс", "cover", "кавер", "live", "лайв",
            "acoustic", "акустик", "instrumental", "инструментал", "минус",
            "slowed", "sped", "reverb", "nightcore", "karaoke", "караоке",
            "vip", "mashup", "мэшап", "8d", "lofi", "lo-fi", "phonk", "фонк",
            "mix", "микс", "tribute", "bootleg", "edit", "version", "версия",
        )

        private val SPAM_TERMS_REGEX = Regex(
            """(?i)\b(karaoke|караоке|tribute|originally\s+performed\s+by|in\s+the\s+style\s+of|8d\s+audio|ringtone|lullaby|music\s+box|backing\s+track|workout\s+remix|kids\s+bop)\b""",
        )

        private val DERIVATIVE_TITLE_REGEX = Regex(
            """(?i)(?:^|[\s(\[-])(?:remix|re-?mix|rmx|ремикс|slowed|sped\s*up|speed\s*up|reverb(?:ed)?|nightcore|daycore|mashup|мэшап|bootleg|cover|кавер|instrumental|инструментал|минус|a\s*cappella|acapella|live|unplugged|vip\s*mix|club\s*mix|extended\s*mix|radio\s*mix|dj\s*mix|phonk|фонк|lo-?fi|8-?bit|orchestral|rework|refix|flip|tiktok|замедл\p{L}*|ускор\p{L}*|8d|mix|микс)(?:$|[\s)\]-])""",
        )

        internal fun queryAllowsDerivative(query: String): Boolean {
            val lower = query.lowercase()
            return DERIVATIVE_QUERY_TERMS.any { term ->
                Regex("""(?<![\p{L}\p{N}])${Regex.escape(term)}(?![\p{L}\p{N}])""").containsMatchIn(lower)
            }
        }

        internal fun isSpamOrTribute(title: String, artist: String, album: String?): Boolean {
            val blob = "$title\n$artist\n${album.orEmpty()}"
            return SPAM_TERMS_REGEX.containsMatchIn(blob)
        }

        internal fun isDerivativeTitle(title: String?, album: String?): Boolean {
            val t = title.orEmpty()
            val a = album.orEmpty()
            return DERIVATIVE_TITLE_REGEX.containsMatchIn(t) || DERIVATIVE_TITLE_REGEX.containsMatchIn(a)
        }

        internal fun scoreSearchItem(
            query: String,
            title: String,
            artist: String,
            durationMs: Long,
        ): Int {
            val normQuery = query.trim().lowercase()
            val normTitle = title.trim().lowercase()
            val normArtist = artist.trim().lowercase()
            var score = 0

            if (normTitle == normQuery) score += 50
            else if (normTitle.startsWith(normQuery)) score += 30
            else if (normTitle.contains(normQuery)) score += 16

            if (normArtist == normQuery) score += 40
            else if (normArtist.startsWith(normQuery)) score += 22
            else if (normArtist.contains(normQuery)) score += 12

            val tokens = normQuery.split(TOKEN_REGEX).filter { it.length >= 2 }
            if (tokens.isNotEmpty()) {
                val combined = "$normTitle $normArtist"
                val matched = tokens.count { combined.contains(it) }
                score += matched * 10
                if (matched == tokens.size) score += 20
            }

            if (durationMs >= 60_000L) score += 8
            return score
        }
    }
}
