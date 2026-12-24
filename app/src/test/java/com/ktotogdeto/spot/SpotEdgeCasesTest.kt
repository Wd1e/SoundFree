package com.ktotogdeto.spot

import com.ktotogdeto.spot.data.audio.PipedAudioResolverRepository
import com.ktotogdeto.spot.data.audio.ScFormatDto
import com.ktotogdeto.spot.data.audio.ScTrackDto
import com.ktotogdeto.spot.data.audio.ScTranscodingDto
import com.ktotogdeto.spot.data.audio.ScUserDto
import com.ktotogdeto.spot.data.audio.SoundCloudAudioResolver
import com.ktotogdeto.spot.data.itunes.ItunesRepository
import com.ktotogdeto.spot.data.itunes.ItunesSearchApi
import com.ktotogdeto.spot.data.itunes.ItunesSearchResponseDto
import com.ktotogdeto.spot.data.itunes.ItunesTrackDto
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
import org.junit.Assert.assertNotNull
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
    fun `itunes search ranks clean originals above remixes and hides tribute spam`() = runBlocking {
        val api = object : ItunesSearchApi {
            override suspend fun searchTracks(
                term: String,
                media: String,
                entity: String,
                limit: Int,
                country: String?,
            ): ItunesSearchResponseDto = ItunesSearchResponseDto(
                resultCount = 6,
                results = listOf(
                    ItunesTrackDto(1L, "Blinding Lights (DJ Club Remix)", "DJ Alex", trackTimeMillis = 240_000L),
                    ItunesTrackDto(2L, "Blinding Lights (Karaoke Tribute)", "Karaoke Kings", trackTimeMillis = 200_000L),
                    ItunesTrackDto(3L, "Blinding Lights", "The Weeknd", collectionName = "After Hours", trackTimeMillis = 200_040L),
                    ItunesTrackDto(4L, "Blinding Lights (Slowed + Reverb)", "Editz", trackTimeMillis = 230_000L),
                    ItunesTrackDto(5L, "Blinding Lights (Live)", "The Weeknd", trackTimeMillis = 210_000L),
                    ItunesTrackDto(6L, "Save Your Tears", "The Weeknd", trackTimeMillis = 215_000L),
                    ItunesTrackDto(7L, "Starboy", "The Weeknd", trackTimeMillis = 230_000L),
                ),
            )

            override suspend fun lookupTrack(id: String, country: String?): ItunesSearchResponseDto =
                ItunesSearchResponseDto()
        }

        val repo = ItunesRepository(api = api)
        val results = repo.searchTracks("Blinding Lights").getOrThrow()
        assertEquals("Blinding Lights", results.first().title)
        assertEquals("The Weeknd", results.first().artist)
        assertTrue(results.none { it.title.contains("Remix", ignoreCase = true) })
        assertTrue(results.none { it.title.contains("Karaoke", ignoreCase = true) })
        assertTrue(results.none { it.title.contains("Slowed", ignoreCase = true) })

        val remixResults = repo.searchTracks("Blinding Lights Remix").getOrThrow()
        assertTrue(remixResults.any { it.title.contains("Remix", ignoreCase = true) })
    }

    @Test
    fun `soundcloud and piped scorers reject remixes and duration mismatches`() {
        val sc = SoundCloudAudioResolver()
        val transcoding = ScTranscodingDto(
            url = "https://api-v2.soundcloud.com/media/stream",
            snipped = false,
            format = ScFormatDto(protocol = "progressive", mimeType = "audio/mpeg"),
        )

        val remixSc = ScTrackDto(
            id = 10L,
            title = "The Weeknd - Blinding Lights (DJ Phonk Remix)",
            duration = 200_000L,
            playbackCount = 500_000L,
            user = ScUserDto(username = "DJ Phonk", verified = false),
        )
        assertNull(
            sc.scoreTrack(
                track = remixSc,
                targetTitle = "Blinding Lights",
                targetArtist = "The Weeknd",
                targetDurationMs = 200_000L,
                transcoding = transcoding,
            ),
        )

        val wrongDurationSc = ScTrackDto(
            id = 11L,
            title = "The Weeknd - Blinding Lights",
            duration = 250_000L,
            playbackCount = 500_000L,
            user = ScUserDto(username = "The Weeknd", verified = true),
        )
        assertNull(
            sc.scoreTrack(
                track = wrongDurationSc,
                targetTitle = "Blinding Lights",
                targetArtist = "The Weeknd",
                targetDurationMs = 200_000L,
                transcoding = transcoding,
            ),
        )

        val originalSc = ScTrackDto(
            id = 12L,
            title = "The Weeknd - Blinding Lights",
            duration = 201_000L,
            playbackCount = 1_500_000L,
            user = ScUserDto(username = "The Weeknd", verified = true),
        )
        assertNotNull(
            sc.scoreTrack(
                track = originalSc,
                targetTitle = "Blinding Lights",
                targetArtist = "The Weeknd",
                targetDurationMs = 200_000L,
                transcoding = transcoding,
            ),
        )

        assertNull(
            PipedAudioResolverRepository.scoreVideoCandidate(
                candidateTitle = "The Weeknd - Blinding Lights (Slowed & Reverb Remix)",
                candidateChannel = "Night Vibes",
                candidateDurationSec = 200L,
                targetTitle = "Blinding Lights",
                targetArtist = "The Weeknd",
                targetDurationMs = 200_000L,
            ),
        )
        assertNull(
            PipedAudioResolverRepository.scoreVideoCandidate(
                candidateTitle = "The Weeknd - Blinding Lights (Official Audio)",
                candidateChannel = "The Weeknd - Topic",
                candidateDurationSec = 260L,
                targetTitle = "Blinding Lights",
                targetArtist = "The Weeknd",
                targetDurationMs = 200_000L,
            ),
        )
        assertNotNull(
            PipedAudioResolverRepository.scoreVideoCandidate(
                candidateTitle = "Blinding Lights",
                candidateChannel = "The Weeknd - Topic",
                candidateDurationSec = 200L,
                targetTitle = "Blinding Lights",
                targetArtist = "The Weeknd",
                targetDurationMs = 200_000L,
            ),
        )
    }

    @Test
    fun `resolvers and itunes repository return empty or null safely on blank or failing inputs`() = runBlocking {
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

    @Test
    fun `soundcloud rejects unlabeled mp3 dumps and verified third-party covers`() {
        val sc = SoundCloudAudioResolver()
        val hls = ScTranscodingDto(
            url = "https://api-v2.soundcloud.com/media/stream",
            snipped = false,
            format = ScFormatDto(protocol = "hls", mimeType = "audio/mpeg"),
        )

        val mp3ReuploadCover = ScTrackDto(
            id = 20L,
            title = "nirvana-come as you are.mp3",
            duration = 213_979L,
            playbackCount = 402_321L,
            user = ScUserDto(username = "random uploader", verified = false),
        )
        assertNull(
            sc.scoreTrack(
                track = mp3ReuploadCover,
                targetTitle = "Come As You Are",
                targetArtist = "Nirvana",
                targetDurationMs = 218_971L,
                transcoding = hls,
            ),
        )

        val verifiedThirdPartyCover = ScTrackDto(
            id = 21L,
            title = "Iris - Goo Goo Dolls",
            duration = 289_000L,
            playbackCount = 250_000L,
            user = ScUserDto(username = "Maggie Antone", verified = true),
        )
        assertNull(
            sc.scoreTrack(
                track = verifiedThirdPartyCover,
                targetTitle = "Iris",
                targetArtist = "The Goo Goo Dolls",
                targetDurationMs = 289_559L,
                transcoding = hls,
            ),
        )

        val tributeBandUpload = ScTrackDto(
            id = 22L,
            title = "Come As You Are",
            duration = 218_247L,
            playbackCount = 2_928L,
            user = ScUserDto(username = "Molly's Lips - Nirvana Tribute Band", verified = false),
        )
        assertNull(
            sc.scoreTrack(
                track = tributeBandUpload,
                targetTitle = "Come As You Are",
                targetArtist = "Nirvana",
                targetDurationMs = 218_971L,
                transcoding = hls,
            ),
        )
    }

    @Test
    fun `musify parser and scorer match studio originals and reject covers or wrong durations`() {
        val html = """
            <div data-artist="Goo Goo Dolls" data-name="Iris" data-song-id="485861" data-copyrighted="false">
                <div class="tracklist__artist" data-duration="04:53"></div>
            </div>
            <div data-artist="Nirvana" data-name="Come As You Are (Live)" data-song-id="999" data-copyrighted="false">
                <div class="tracklist__artist" data-duration="03:40"></div>
            </div>
            <div data-artist="Nirvana" data-name="Come As You Are" data-song-id="2117" data-copyrighted="false">
                <div class="tracklist__artist" data-duration="03:39"></div>
            </div>
        """.trimIndent()

        val parsed = com.ktotogdeto.spot.data.audio.MusifyAudioResolver.parseSearchResults(html)
        assertEquals(3, parsed.size)

        val irisScore = com.ktotogdeto.spot.data.audio.MusifyAudioResolver.scoreCandidate(
            candidate = parsed[0],
            targetTitle = "Iris",
            targetArtist = "The Goo Goo Dolls",
            targetDurationMs = 289_559L,
        )
        assertNotNull(irisScore)

        val liveNirvanaScore = com.ktotogdeto.spot.data.audio.MusifyAudioResolver.scoreCandidate(
            candidate = parsed[1],
            targetTitle = "Come As You Are",
            targetArtist = "Nirvana",
            targetDurationMs = 218_971L,
        )
        assertNull(liveNirvanaScore)

        val studioNirvanaScore = com.ktotogdeto.spot.data.audio.MusifyAudioResolver.scoreCandidate(
            candidate = parsed[2],
            targetTitle = "Come As You Are",
            targetArtist = "Nirvana",
            targetDurationMs = 218_971L,
        )
        assertNotNull(studioNirvanaScore)
        assertEquals("Сансара", com.ktotogdeto.spot.data.audio.MusifyAudioResolver.unescapeHtml("&#x421;&#x430;&#x43D;&#x441;&#x430;&#x440;&#x430;"))
    }

    @Test
    fun `archive resolver parses lengths and filters covers and live recordings`() {
        assertEquals(253_000L, com.ktotogdeto.spot.data.audio.ArchiveAudioResolver.parseLengthMs("04:13"))
        assertEquals(286_250L, com.ktotogdeto.spot.data.audio.ArchiveAudioResolver.parseLengthMs("286.25"))

        val validIris = com.ktotogdeto.spot.data.audio.ArchiveFileCandidate(
            identifier = "goo-goo-dolls-iris_202607",
            docTitle = "Goo Goo Dolls – Iris",
            docCreator = "John Rzeznik",
            fileName = "Goo Goo Dolls – Iris.mp3",
            durationMs = 286_250L,
        )
        assertNotNull(
            com.ktotogdeto.spot.data.audio.ArchiveAudioResolver.scoreCandidate(
                candidate = validIris,
                targetTitle = "Iris",
                targetArtist = "The Goo Goo Dolls",
                targetDurationMs = 289_559L,
            ),
        )

        val coverIris = com.ktotogdeto.spot.data.audio.ArchiveFileCandidate(
            identifier = "iris-cover",
            docTitle = "Iris Goo Goo Dolls (CELLO & PIANO COVER)",
            docCreator = "Brooklyn Duo",
            fileName = "Iris - Goo Goo Dolls (CELLO & PIANO COVER).mp3",
            durationMs = 285_000L,
        )
        assertNull(
            com.ktotogdeto.spot.data.audio.ArchiveAudioResolver.scoreCandidate(
                candidate = coverIris,
                targetTitle = "Iris",
                targetArtist = "The Goo Goo Dolls",
                targetDurationMs = 289_559L,
            ),
        )
    }
}
