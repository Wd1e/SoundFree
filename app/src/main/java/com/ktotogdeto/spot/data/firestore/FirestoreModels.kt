package com.ktotogdeto.spot.data.firestore

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import com.ktotogdeto.spot.model.Playlist
import com.ktotogdeto.spot.model.Track

@Keep
@IgnoreExtraProperties
data class FirestorePlaylist(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val coverUrl: String? = null,
    val trackCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): Playlist = Playlist(
        id = id,
        title = title,
        trackCount = trackCount.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt(),
        imageUrl = coverUrl,
    )
}

@Keep
@IgnoreExtraProperties
data class FirestoreTrack(
    @DocumentId val id: String = "",
    val userId: String = "",
    val playlistId: String = "",
    val title: String = "",
    val artist: String = "",
    val albumName: String? = null,
    val artworkUrl: String? = null,
    val durationMs: Long = 0L,
    val favorite: Boolean = false,
    val audioUrl: String? = null,
    val externalUrl: String? = null,
    val sourceTrackId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): Track = Track(
        id = id,
        playlistId = playlistId,
        title = title,
        artist = artist,
        albumName = albumName,
        durationMs = durationMs.coerceAtLeast(0L),
        imageUrl = artworkUrl,
        audioUrl = audioUrl,
        externalUrl = externalUrl,
        sourceTrackId = sourceTrackId,
        favorite = favorite,
    )
}
