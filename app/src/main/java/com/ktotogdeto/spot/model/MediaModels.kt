package com.ktotogdeto.spot.model

import java.util.Locale

/**
 * Минималистичная модель данных плейлиста
 */
data class Playlist(
    val id: String,
    val title: String,
    val trackCount: Int,
)

/**
 * Модель данных музыкального трека
 */
data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val durationMs: Long = 210_000L,
    val currentPositionMs: Long = 45_000L,
    val isPlaying: Boolean = false,
    val isFavorite: Boolean = false,
) {
    val progress: Float
        get() = if (durationMs > 0) currentPositionMs.toFloat() / durationMs.toFloat() else 0f

    val formattedDuration: String
        get() {
            val totalSeconds = durationMs / 1000
            val minutes = totalSeconds / 60
            val seconds = totalSeconds % 60
            return String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
}

/**
 * Единое состояние музыкального плеера
 */
data class GlobalPlayerState(
    val currentTrack: Track? = sampleTracksFavorites.firstOrNull(),
    val isPlaying: Boolean = true,
    val currentPlaylist: Playlist? = samplePlaylists.firstOrNull(),
    val playlist: List<Track> = sampleTracksFavorites,
)

/**
 * Минималистичные тестовые данные плейлистов с динамическим расчетом реального количества треков
 */
val samplePlaylists: List<Playlist>
    get() = listOf(
        Playlist("1", "Любимые треки", getTracksForPlaylist("1").size),
        Playlist("2", "Discover Weekly", getTracksForPlaylist("2").size),
        Playlist("3", "Top Gaming Hits", getTracksForPlaylist("3").size),
        Playlist("4", "Deep Focus & Code", getTracksForPlaylist("4").size),
        Playlist("5", "Synthwave & Retrowave", getTracksForPlaylist("5").size),
        Playlist("6", "Acoustic Chill Vibes", getTracksForPlaylist("6").size),
    )

fun getTracksForPlaylist(playlistId: String): List<Track> {
    return when (playlistId) {
        "1" -> sampleTracksFavorites
        "2" -> sampleTracksDiscover
        "3" -> sampleTracksGaming
        "4" -> sampleTracksFocus
        "5" -> sampleTracksSynthwave
        "6" -> sampleTracksAcoustic
        else -> sampleTracksFavorites
    }
}

val samplePlaylistTracks: List<Track>
    get() = sampleTracksFavorites

val sampleTracksFavorites = listOf(
    Track("t1_1", "Blinding Lights", "The Weeknd", 200_000L, 85_000L, isPlaying = true, isFavorite = true),
    Track("t1_2", "Starboy", "The Weeknd, Daft Punk", 230_000L, isFavorite = true),
    Track("t1_3", "As It Was", "Harry Styles", 167_000L, isFavorite = true),
    Track("t1_4", "Midnight City", "M83", 243_000L, isFavorite = true),
    Track("t1_5", "Save Your Tears", "The Weeknd", 215_000L, isFavorite = true),
    Track("t1_6", "Get Lucky", "Daft Punk, Pharrell Williams", 248_000L, isFavorite = true),
    Track("t1_7", "Stay", "The Kid LAROI, Justin Bieber", 141_000L),
    Track("t1_8", "Resonance", "HOME", 212_000L),
    Track("t1_9", "Levitating", "Dua Lipa", 203_000L),
    Track("t1_10", "Nightcall", "Kavinsky", 259_000L),
    Track("t1_11", "Sweater Weather", "The Neighbourhood", 240_000L),
    Track("t1_12", "Instant Crush", "Daft Punk, Julian Casablancas", 337_000L),
)

val sampleTracksDiscover = listOf(
    Track("t2_1", "Sunset Lover", "Petit Biscuit", 237_000L),
    Track("t2_2", "Rushing Back", "Flume, Vera Blue", 231_000L),
    Track("t2_3", "Electric Feel", "MGMT", 229_000L),
    Track("t2_4", "Hyperreal", "Flume, Kučka", 253_000L),
    Track("t2_5", "Genesis", "Justice", 234_000L),
    Track("t2_6", "On Melancholy Hill", "Gorillaz", 233_000L),
    Track("t2_7", "Redbone", "Childish Gambino", 326_000L),
    Track("t2_8", "The Less I Know The Better", "Tame Impala", 216_000L),
)

val sampleTracksGaming = listOf(
    Track("t3_1", "Legends Never Die", "Against The Current", 235_000L),
    Track("t3_2", "Warriors", "Imagine Dragons", 170_000L),
    Track("t3_3", "POP/STARS", "K/DA", 191_000L),
    Track("t3_4", "BFG 10000", "Mick Gordon", 298_000L),
    Track("t3_5", "Megalovania", "Toby Fox", 156_000L),
    Track("t3_6", "Devil Trigger", "Casey Edwards", 405_000L),
    Track("t3_7", "Rules of Nature", "Jamie Christopherson", 150_000L),
    Track("t3_8", "Silver For Monsters", "Marcin Przybyłowicz", 139_000L),
    Track("t3_9", "The Only Thing They Fear Is You", "Mick Gordon", 414_000L),
    Track("t3_10", "Snake Eater", "Cynthia Harrell", 294_000L),
    Track("t3_11", "Unshaken", "D'Angelo", 233_000L),
    Track("t3_12", "Rivers in the Desert", "Shoji Meguro", 315_000L),
    Track("t3_13", "Bury the Light", "Casey Edwards", 582_000L),
    Track("t3_14", "Weight of the World", "Keiichi Okabe", 345_000L),
    Track("t3_15", "Cyberpunk 2077 Main Theme", "P.T. Adamczyk", 243_000L),
)

val sampleTracksFocus = listOf(
    Track("t4_1", "Weightless", "Marconi Union", 480_000L),
    Track("t4_2", "Resonance", "HOME", 212_000L),
    Track("t4_3", "A Walk", "Tycho", 316_000L),
    Track("t4_4", "Avril 14th", "Aphex Twin", 125_000L),
    Track("t4_5", "An Ending (Ascent)", "Brian Eno", 264_000L),
    Track("t4_6", "Time", "Hans Zimmer", 275_000L),
    Track("t4_7", "Day One", "Hans Zimmer", 200_000L),
    Track("t4_8", "Intro", "The xx", 127_000L),
    Track("t4_9", "Energy Flow", "Ryuichi Sakamoto", 272_000L),
    Track("t4_10", "Experience", "Ludovico Einaudi", 315_000L),
)

val sampleTracksSynthwave = listOf(
    Track("t5_1", "Nightcall", "Kavinsky", 259_000L),
    Track("t5_2", "Technical Damage", "Le Matos", 215_000L),
    Track("t5_3", "Tech Noir", "GUNSHIP", 297_000L),
    Track("t5_4", "Days of Thunder", "The Midnight", 320_000L),
    Track("t5_5", "Turbo Killer", "Carpenter Brut", 208_000L),
    Track("t5_6", "Endless Summer", "The Midnight", 405_000L),
)

val sampleTracksAcoustic = listOf(
    Track("t6_1", "Banana Pancakes", "Jack Johnson", 192_000L),
    Track("t6_2", "Fast Car", "Tracy Chapman", 296_000L),
    Track("t6_3", "Skinny Love", "Bon Iver", 239_000L),
    Track("t6_4", "I'm Yours", "Jason Mraz", 242_000L),
    Track("t6_5", "Ophelia", "The Lumineers", 160_000L),
    Track("t6_6", "Riptide", "Vance Joy", 204_000L),
    Track("t6_7", "Holocene", "Bon Iver", 337_000L),
    Track("t6_8", "Sunflower", "Rex Orange County", 152_000L),
    Track("t6_9", "Flightless Bird", "Iron & Wine", 242_000L),
)
