package com.ktotogdeto.spot.model

import java.util.Locale

/**
 * Режим повтора воспроизведения
 */
enum class RepeatMode {
    OFF,
    ALL,
    ONE,
}

/**
 * Профиль авторизованного пользователя Google
 */
data class AppUser(
    val id: String,
    val displayName: String,
    val email: String? = null,
    val avatarUrl: String? = null,
)

const val FAVORITES_PLAYLIST_ID = "__spot_favorites__"

/**
 * Синхронизированный плейлист пользователя в облаке Firestore
 */
data class Playlist(
    val id: String,
    val title: String,
    val trackCount: Int,
    val imageUrl: String? = null,
    val coverUrls: List<String> = emptyList(),
) {
    val effectiveCoverUrls: List<String>
        get() = coverUrls
            .filter { it.isNotBlank() }
            .ifEmpty { listOfNotNull(imageUrl?.takeIf { it.isNotBlank() }) }
            .distinct()
            .take(4)
}

val Playlist.isFavoritesPlaylist: Boolean
    get() = id == FAVORITES_PLAYLIST_ID

/**
 * Метаданные трека внутри плейлиста (без загрузки аудиофайлов)
 */
data class Track(
    val id: String,
    val playlistId: String = "",
    val title: String,
    val artist: String,
    val albumName: String? = null,
    val durationMs: Long = 0L,
    val imageUrl: String? = null,
    val audioUrl: String? = null,
    val previewUrl: String? = null,
    val externalUrl: String? = null,
    val sourceTrackId: String? = null,
    val favorite: Boolean = false,
) {
    val formattedDuration: String
        get() {
            val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
            val minutes = totalSeconds / 60L
            val seconds = totalSeconds % 60L
            return String.format(Locale.US, "%d:%02d", minutes, seconds)
        }

    fun favoriteDedupKey(): String =
        sourceTrackId?.takeIf { it.isNotBlank() }
            ?: "${title.trim().lowercase()}|${artist.trim().lowercase()}"
}

/**
 * Результат поиска трека в публичном каталоге iTunes Search API (только метаданные)
 */
data class CatalogTrackSearchResult(
    val sourceTrackId: String,
    val title: String,
    val artist: String,
    val albumName: String? = null,
    val artworkUrl: String? = null,
    val durationMs: Long = 0L,
    val audioUrl: String? = null,
    val previewUrl: String? = null,
    val externalUrl: String? = null,
) {
    val formattedDuration: String
        get() {
            val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
            val minutes = totalSeconds / 60L
            val seconds = totalSeconds % 60L
            return String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
}

/**
 * Единое состояние плеера (прогресс-бегунок, переключение треков, повтор, перемешивание)
 */
data class GlobalPlayerState(
    val currentTrack: Track? = null,
    val currentPositionMs: Long = 0L,
    val isPlaying: Boolean = false,
    val isShuffle: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.ALL,
    val volume: Float = 1f,
    val currentPlaylist: Playlist? = null,
    val playlist: List<Track> = emptyList(),
) {
    val currentProgress: Float
        get() {
            val duration = currentTrack?.durationMs ?: 0L
            return if (duration > 0L) {
                (currentPositionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
        }
}

/**
 * Унифицированное состояние загрузки асинхронных потоков UI
 */
sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

/**
 * Поиск треков того же артиста среди загруженных треков плейлистов
 */
fun findTracksByArtist(
    artistQuery: String,
    loadedTracksByPlaylist: Map<String, List<Track>>,
    fallbackTracks: List<Track>,
): List<Track> {
    val primaryArtist = artistQuery.substringBefore(",").trim()
    val pool = loadedTracksByPlaylist.values.flatten() + fallbackTracks
    return pool
        .filter { track ->
            track.artist.contains(primaryArtist, ignoreCase = true) ||
                track.artist.equals(artistQuery, ignoreCase = true)
        }
        .distinctBy { it.id }
}

/**
 * Данные исключительно для @Preview в Android Studio
 */
val previewSampleTracks = listOf(
    Track(
        id = "p1",
        playlistId = "1",
        title = "Blinding Lights",
        artist = "The Weeknd",
        albumName = "After Hours",
        durationMs = 200_000L,
        favorite = true,
    ),
    Track(
        id = "p2",
        playlistId = "1",
        title = "Starboy",
        artist = "The Weeknd, Daft Punk",
        albumName = "Starboy",
        durationMs = 230_000L,
        favorite = true,
    ),
    Track(
        id = "p3",
        playlistId = "1",
        title = "Midnight City",
        artist = "M83",
        albumName = "Hurry Up, We're Dreaming",
        durationMs = 243_000L,
    ),
)

val previewSamplePlaylists = listOf(
    Playlist("1", "Любимые треки", 12),
    Playlist("2", "Ночной драйв", 30),
    Playlist("3", "Для фокуса", 24),
    Playlist("4", "Тренировка", 18),
)
