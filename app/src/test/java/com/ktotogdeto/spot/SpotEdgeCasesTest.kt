package com.ktotogdeto.spot

import com.ktotogdeto.spot.data.audio.PipedAudioResolverRepository
import com.ktotogdeto.spot.data.audio.SoundCloudAudioResolver
import com.ktotogdeto.spot.data.itunes.ItunesRepository
import com.ktotogdeto.spot.data.itunes.ItunesSearchApi
import com.ktotogdeto.spot.data.itunes.ItunesSearchResponseDto
import com.ktotogdeto.spot.model.FAVORITES_PLAYLIST_ID
import com.ktotogdeto.spot.model.GlobalPlayerState
import com.ktotogdeto.spot.model.Playlist
import com.ktotogdeto.spot.model.Track
import com.ktotogdeto.spot.model.findTracksByArtist
import com.ktotogdeto.spot.model.isFavoritesPlaylist
import com.ktotogdeto.spot.ui.playlist.formatTotalDuration
import com.ktotogdeto.spot.ui.track.formatTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotEdgeCasesTest {

    @Test
    fun `global player progress handles zero negative and overflow durations safely`() {
        val zeroDurationTrack = Track(id = "1", title = "T", artist = "A", durationMs = 0L)
        assertEquals(0f, GlobalPlayerState(currentTrack = zeroDurationTrack, currentPositionMs = 5000L).currentProgress, 0.0001f)

        val negativeTrack = Track(id = "2", title = "T", artist = "A", durationMs = -100L)
        assertEquals(0f, GlobalPlayerState(currentTrack = negativeTrack, currentPositionMs = 5000L).currentProgress, 0.0001f)

        val validTrack = Track(id = "3", title = "T", artist = "A", durationMs = 100_000L)
        assertEquals(0f, GlobalPlayerState(currentTrack = validTrack, currentPositionMs = -500L).currentProgress, 0.0001f)
        assertEquals(1f, GlobalPlayerState(currentTrack = validTrack, currentPositionMs = 250_000L).currentProgress, 0.0001f)
        assertEquals(0.5f, GlobalPlayerState(currentTrack = validTrack, currentPositionMs = 50_000L).currentProgress, 0.0001f)
    }

    @Test
    fun `duration formatting never fails on negative zero or large durations`() {
        assertEquals("0:00", formatTime(-10_000L))
        assertEquals("0:00", formatTime(0L))
        assertEquals("3:05", formatTime(185_000L))
        assertEquals("0 сек", formatTotalDuration(-5000L))
        assertEquals("2 мин", formatTotalDuration(120_000L))
        assertEquals("1 ч 5 мин", formatTotalDuration(3_900_000L))
    }

    @Test
    fun `playlist cover urls deduplicate blank entries and limit to four`() {
        val playlist = Playlist(
            id = "p1",
            title = "Mix",
            trackCount = 6,
            imageUrl = "https://example.com/0.jpg",
            coverUrls = listOf(
                "https://example.com/1.jpg",
                "",
                "https://example.com/1.jpg",
                "https://example.com/2.jpg",
                "https://example.com/3.jpg",
                "https://example.com/4.jpg",
                "https://example.com/5.jpg",
            ),
        )
        assertEquals(
            listOf(
                "https://example.com/1.jpg",
                "https://example.com/2.jpg",
                "https://example.com/3.jpg",
                "https://example.com/4.jpg",
            ),
            playlist.effectiveCoverUrls,
        )
        assertFalse(playlist.isFavoritesPlaylist)
        assertTrue(Playlist(FAVORITES_PLAYLIST_ID, "Favorites", 0).isFavoritesPlaylist)
    }

    @Test
    fun `favorite dedup key and artist search handle empty and multi artist queries`() {
        val t1 = Track(id = "a", title = " Track ", artist = "Artist One, Artist Two", sourceTrackId = "123")
        val t2 = Track(id = "b", title = " Track ", artist = "Artist One", sourceTrackId = null)
        assertEquals("123", t1.favoriteDedupKey())
        assertEquals("track|artist one", t2.favoriteDedupKey())

        val found = findTracksByArtist(
            artistQuery = "Artist One, Featured",
            loadedTracksByPlaylist = mapOf("p1" to listOf(t1, t2)),
            fallbackTracks = listOf(t1),
        )
        assertEquals(listOf(t1, t2), found)
    }

    @Test
    fun `resolvers and itunes repository return empty or null safely on blank inputs`() = runBlocking {
        val fakeApi = object : ItunesSearchApi {
            override suspend fun searchTracks(
                term: String,
                media: String,
                entity: String,
                limit: Int,
                country: String?,
            ): ItunesSearchResponseDto = ItunesSearchResponseDto()

            override suspend fun lookupTrack(
                id: String,
                country: String?,
            ): ItunesSearchResponseDto = ItunesSearchResponseDto()
        }
        val itunesRepo = ItunesRepository(api = fakeApi)
        assertTrue(itunesRepo.searchTracks("   ").getOrThrow().isEmpty())
        assertNull(itunesRepo.findBestPreviewUrl("   ", "   ", null))

        val failingApi = object : ItunesSearchApi {
            override suspend fun searchTracks(
                term: String,
                media: String,
                entity: String,
                limit: Int,
                country: String?,
            ): ItunesSearchResponseDto {
                throw IllegalStateException("Network unavailable")
            }

            override suspend fun lookupTrack(
                id: String,
                country: String?,
            ): ItunesSearchResponseDto {
                throw IllegalStateException("Network unavailable")
            }
        }
        val failingRepo = ItunesRepository(api = failingApi)
        assertTrue(failingRepo.searchTracks("rock").isFailure)
        assertNull(failingRepo.findBestPreviewUrl("Song", "Artist", "123"))

        val scResolver = SoundCloudAudioResolver()
        assertNull(scResolver.resolveFullAudioUrl("   ", "Artist"))

        val pipedRepo = PipedAudioResolverRepository()
        assertTrue(pipedRepo.resolveAudioCandidates("   ", "Artist").isEmpty())
    }
}
