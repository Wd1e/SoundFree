package com.ktotogdeto.spot.data.firestore

import android.content.Context
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import com.ktotogdeto.spot.R
import com.ktotogdeto.spot.model.CatalogTrackSearchResult
import com.ktotogdeto.spot.model.Playlist
import com.ktotogdeto.spot.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class DuplicateTrackException(message: String) : IllegalStateException(message)

class LibraryRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id),
        ),
    )

    private fun requireUserId(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        check(uid == expectedUserId) { "Signed-in user changed; refusing cross-user access." }
        return uid
    }

    private fun playlistsCollection(userId: String) =
        db.collection("users").document(userId).collection("playlists")

    private fun tracksCollection(userId: String, playlistId: String) =
        playlistsCollection(userId).document(playlistId).collection("tracks")

    fun observePlaylists(userId: String): Flow<List<Playlist>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/playlists"
        emitAll(
            playlistsCollection(uid)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestorePlaylist::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).map { it.toDomain() }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                },
        )
    }

    fun observePlaylistTracks(userId: String, playlistId: String): Flow<List<Track>> = flow {
        val uid = requireUserId(userId)
        require(playlistId.isNotBlank()) { "Playlist ID must not be blank" }
        val path = "users/$uid/playlists/$playlistId/tracks"
        emitAll(
            tracksCollection(uid, playlistId)
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreTrack::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).map { it.toDomain() }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                },
        )
    }

    suspend fun getPlaylistTrackSourceIds(userId: String, playlistId: String): Result<Set<String>> {
        val path = "users/$userId/playlists/$playlistId/tracks"
        return try {
            val uid = requireUserId(userId)
            val snap = tracksCollection(uid, playlistId).get().await()
            val ids = snap.documents
                .mapNotNull { it.getString("sourceTrackId")?.takeIf { id -> id.isNotBlank() } }
                .toSet()
            Result.success(ids)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun createPlaylist(userId: String, title: String): Result<Playlist> {
        var docPath = "users/$userId/playlists"
        return try {
            val uid = requireUserId(userId)
            val cleanTitle = title.trim()
            require(cleanTitle.isNotEmpty() && cleanTitle.length <= 100) {
                "Название плейлиста должно содержать от 1 до 100 символов"
            }
            val docRef = playlistsCollection(uid).document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "trackCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(
                Playlist(
                    id = docRef.id,
                    title = cleanTitle,
                    trackCount = 0,
                    imageUrl = null,
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun renamePlaylist(userId: String, playlistId: String, newTitle: String): Result<Unit> {
        var docPath = "users/$userId/playlists/$playlistId"
        return try {
            val uid = requireUserId(userId)
            require(playlistId.isNotBlank()) { "Playlist ID must not be blank" }
            val cleanTitle = newTitle.trim()
            require(cleanTitle.isNotEmpty() && cleanTitle.length <= 100) {
                "Название плейлиста должно содержать от 1 до 100 символов"
            }
            val docRef = playlistsCollection(uid).document(playlistId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "title" to cleanTitle,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deletePlaylist(userId: String, playlistId: String): Result<Unit> {
        var docPath = "users/$userId/playlists/$playlistId"
        return try {
            val uid = requireUserId(userId)
            require(playlistId.isNotBlank()) { "Playlist ID must not be blank" }
            val playlistRef = playlistsCollection(uid).document(playlistId)
            docPath = playlistRef.path

            val trackDocs = tracksCollection(uid, playlistId).get().await().documents
            val chunks = trackDocs.chunked(400)
            if (chunks.isEmpty()) {
                playlistRef.delete().await()
            } else {
                chunks.forEachIndexed { index, chunk ->
                    val batch = db.batch()
                    chunk.forEach { batch.delete(it.reference) }
                    if (index == chunks.lastIndex) {
                        batch.delete(playlistRef)
                    }
                    batch.commit().await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addTrackToPlaylist(
        userId: String,
        playlist: Playlist,
        track: CatalogTrackSearchResult,
    ): Result<Unit> {
        var docPath = "users/$userId/playlists/${playlist.id}/tracks"
        return try {
            val uid = requireUserId(userId)
            require(playlist.id.isNotBlank()) { "Playlist ID must not be blank" }
            val cleanTitle = track.title.trim().take(200)
            val cleanArtist = track.artist.trim().take(200)
            require(cleanTitle.isNotEmpty()) { "Название трека не может быть пустым" }
            require(cleanArtist.isNotEmpty()) { "Исполнитель не может быть пустым" }

            val cleanAlbum = track.albumName?.trim()?.takeIf { it.isNotEmpty() }?.take(200)
            val cleanArtwork = track.artworkUrl?.trim()?.takeIf { it.isNotEmpty() }?.take(500)
            val cleanExternalUrl = track.externalUrl?.trim()?.takeIf { it.isNotEmpty() }?.take(500)
            val cleanSourceId = track.sourceTrackId.trim().takeIf { it.isNotEmpty() }?.take(64)
            val safeDurationMs = track.durationMs.coerceIn(0L, 86_400_000L)

            // Prevent adding the same track twice to the same playlist
            val tracksCol = tracksCollection(uid, playlist.id)
            val isDuplicate = if (cleanSourceId != null) {
                !tracksCol.whereEqualTo("sourceTrackId", cleanSourceId).limit(1).get().await().isEmpty
            } else {
                val existing = tracksCol.get().await().toObjects(
                    FirestoreTrack::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )
                existing.any {
                    it.title.equals(cleanTitle, ignoreCase = true) &&
                        it.artist.equals(cleanArtist, ignoreCase = true)
                }
            }
            if (isDuplicate) {
                return Result.failure(
                    DuplicateTrackException("Трек «$cleanTitle» уже есть в плейлисте «${playlist.title}»"),
                )
            }

            val playlistRef = playlistsCollection(uid).document(playlist.id)
            val trackRef = tracksCol.document()
            docPath = trackRef.path

            val trackPayload = mapOf(
                "userId" to uid,
                "playlistId" to playlist.id,
                "title" to cleanTitle,
                "artist" to cleanArtist,
                "albumName" to cleanAlbum,
                "artworkUrl" to cleanArtwork,
                "durationMs" to safeDurationMs,
                "favorite" to false,
                "externalUrl" to cleanExternalUrl,
                "sourceTrackId" to cleanSourceId,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            val playlistUpdate = buildMap<String, Any> {
                put("trackCount", FieldValue.increment(1L))
                put("updatedAt", FieldValue.serverTimestamp())
                if (playlist.imageUrl.isNullOrBlank() && !cleanArtwork.isNullOrBlank()) {
                    put("coverUrl", cleanArtwork)
                }
            }

            val batch = db.batch()
            batch.set(trackRef, trackPayload)
            batch.update(playlistRef, playlistUpdate)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleTrackFavorite(
        userId: String,
        playlistId: String,
        trackId: String,
        favorite: Boolean,
    ): Result<Unit> {
        var docPath = "users/$userId/playlists/$playlistId/tracks/$trackId"
        return try {
            val uid = requireUserId(userId)
            require(playlistId.isNotBlank() && trackId.isNotBlank()) { "IDs must not be blank" }
            val trackRef = tracksCollection(uid, playlistId).document(trackId)
            docPath = trackRef.path
            trackRef.update(
                mapOf(
                    "favorite" to favorite,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun removeTrackFromPlaylist(
        userId: String,
        playlistId: String,
        trackId: String,
    ): Result<Unit> {
        var docPath = "users/$userId/playlists/$playlistId/tracks/$trackId"
        return try {
            val uid = requireUserId(userId)
            require(playlistId.isNotBlank() && trackId.isNotBlank()) { "IDs must not be blank" }
            val playlistRef = playlistsCollection(uid).document(playlistId)
            val trackRef = tracksCollection(uid, playlistId).document(trackId)
            docPath = trackRef.path

            db.runTransaction { transaction ->
                val playlistSnap = transaction.get(playlistRef)
                val currentCount = (playlistSnap.getLong("trackCount") ?: 0L)
                val nextCount = (currentCount - 1L).coerceAtLeast(0L)
                transaction.delete(trackRef)
                if (playlistSnap.exists()) {
                    transaction.update(
                        playlistRef,
                        mapOf(
                            "trackCount" to nextCount,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
