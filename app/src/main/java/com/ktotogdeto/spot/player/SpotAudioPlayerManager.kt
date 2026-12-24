package com.ktotogdeto.spot.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private data class PendingPlayRequest(
    val audioUrl: String,
    val title: String,
    val artist: String,
    val albumName: String?,
    val artworkUrl: String?,
    val startPositionMs: Long,
)

@OptIn(UnstableApi::class)
class SpotAudioPlayerManager(
    context: Context,
    private val onPlayerStateIsPlayingChanged: (Boolean) -> Unit = {},
    private val onPlayerPositionUpdated: (currentMs: Long, totalMs: Long) -> Unit = { _, _ -> },
    private val onPlayerTrackEnded: () -> Unit = {},
    private val onPlayerErrorOccurred: (String) -> Unit = {},
    private val onPlayerVolumeChanged: (Float) -> Unit = {},
    onSkipNextRequested: () -> Unit = {},
    onSkipPreviousRequested: () -> Unit = {},
    onTaskRemovedRequested: () -> Unit = {},
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var progressJob: Job? = null

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var pendingPlayRequest: PendingPlayRequest? = null
    private var currentVolume: Float = 1f
    private var isReleased = false

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            onPlayerStateIsPlayingChanged(isPlaying)
            if (isPlaying) {
                startProgressTracker()
            } else {
                stopProgressTracker()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val controller = mediaController ?: return
            if (playbackState == Player.STATE_READY) {
                val current = controller.currentPosition.coerceAtLeast(0L)
                val total = controller.duration.takeIf { it > 0L } ?: 0L
                if (total > 0L) {
                    onPlayerPositionUpdated(current, total)
                }
            } else if (playbackState == Player.STATE_ENDED) {
                stopProgressTracker()
                onPlayerTrackEnded()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.e("SpotAudioPlayer", "MediaController error: ${error.message}", error)
            stopProgressTracker()
            onPlayerErrorOccurred(error.localizedMessage ?: "Ошибка воспроизведения аудио")
        }

        override fun onVolumeChanged(volume: Float) {
            val clamped = volume.coerceIn(0f, 1f)
            currentVolume = clamped
            onPlayerVolumeChanged(clamped)
        }
    }

    init {
        SpotAudioPlaybackBridge.onSkipNextRequested = onSkipNextRequested
        SpotAudioPlaybackBridge.onSkipPreviousRequested = onSkipPreviousRequested
        SpotAudioPlaybackBridge.onVolumeChangedFromNotification = { newVol ->
            val clamped = newVol.coerceIn(0f, 1f)
            currentVolume = clamped
            onPlayerVolumeChanged(clamped)
        }
        SpotAudioPlaybackBridge.onTaskRemovedRequested = onTaskRemovedRequested
        connectController()
    }

    private fun connectController() {
        val sessionToken = SessionToken(
            appContext,
            ComponentName(appContext, SpotMediaPlaybackService::class.java),
        )
        val future = MediaController.Builder(appContext, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                if (isReleased) return@addListener
                val controller = try {
                    future.get()
                } catch (e: Exception) {
                    Log.e("SpotAudioPlayer", "Failed to connect MediaController: ${e.message}", e)
                    return@addListener
                }
                mediaController = controller
                controller.addListener(playerListener)
                controller.volume = currentVolume

                val pending = pendingPlayRequest
                pendingPlayRequest = null
                if (pending != null) {
                    executePlayRequest(controller, pending)
                } else if (controller.isPlaying) {
                    onPlayerStateIsPlayingChanged(true)
                    startProgressTracker()
                }
            },
            ContextCompat.getMainExecutor(appContext),
        )
    }

    val isPlaying: Boolean
        get() = mediaController?.isPlaying == true

    fun hasPreparedMedia(): Boolean {
        val player = mediaController ?: return false
        return player.mediaItemCount > 0 &&
            player.playbackState != Player.STATE_IDLE &&
            player.playerError == null
    }

    fun getDurationMs(): Long =
        mediaController?.duration?.takeIf { it > 0L } ?: 0L

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        currentVolume = clamped
        try {
            mediaController?.volume = clamped
        } catch (e: Exception) {
            Log.e("SpotAudioPlayer", "setVolume error", e)
        }
    }

    fun playUrl(
        audioUrl: String,
        title: String = "",
        artist: String = "",
        albumName: String? = null,
        artworkUrl: String? = null,
        startPositionMs: Long = 0L,
    ) {
        val request = PendingPlayRequest(
            audioUrl = audioUrl,
            title = title,
            artist = artist,
            albumName = albumName,
            artworkUrl = artworkUrl,
            startPositionMs = startPositionMs,
        )
        val controller = mediaController
        if (controller == null) {
            pendingPlayRequest = request
            return
        }
        executePlayRequest(controller, request)
    }

    private fun executePlayRequest(controller: MediaController, request: PendingPlayRequest) {
        try {
            Log.d("SpotAudioPlayer", "Playing URL: ${request.audioUrl}")
            controller.stop()
            controller.clearMediaItems()

            val metadataBuilder = MediaMetadata.Builder()
                .setTitle(request.title.ifBlank { "Spot" })
                .setArtist(request.artist)
            if (!request.albumName.isNullOrBlank()) {
                metadataBuilder.setAlbumTitle(request.albumName)
            }
            if (!request.artworkUrl.isNullOrBlank()) {
                metadataBuilder.setArtworkUri(Uri.parse(request.artworkUrl))
            }

            val mediaItemBuilder = MediaItem.Builder()
                .setUri(request.audioUrl)
                .setMediaMetadata(metadataBuilder.build())

            if (request.audioUrl.substringBefore('?').endsWith(".m3u8", ignoreCase = true) ||
                request.audioUrl.contains(".m3u8", ignoreCase = true)
            ) {
                mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
            }

            controller.volume = currentVolume
            controller.setMediaItem(mediaItemBuilder.build())
            controller.seekTo(request.startPositionMs.coerceAtLeast(0L))
            controller.prepare()
            controller.play()
        } catch (e: Exception) {
            Log.e("SpotAudioPlayer", "Error starting media playback: ${e.message}", e)
            onPlayerErrorOccurred(e.localizedMessage ?: "Не удалось воспроизвести аудио")
        }
    }

    fun play() {
        try {
            mediaController?.let {
                it.volume = currentVolume
                it.play()
            }
        } catch (e: Exception) {
            Log.e("SpotAudioPlayer", "play error", e)
        }
    }

    fun pause() {
        pendingPlayRequest = null
        try {
            mediaController?.pause()
        } catch (e: Exception) {
            Log.e("SpotAudioPlayer", "pause error", e)
        }
    }

    fun togglePlayPause() {
        val player = mediaController ?: return
        try {
            if (player.isPlaying) {
                player.pause()
            } else {
                if (player.playbackState == Player.STATE_ENDED) {
                    player.seekTo(0L)
                }
                player.volume = currentVolume
                player.play()
            }
        } catch (e: Exception) {
            Log.e("SpotAudioPlayer", "togglePlayPause error", e)
        }
    }

    fun seekTo(positionMs: Long) {
        try {
            mediaController?.seekTo(positionMs)
            val current = mediaController?.currentPosition?.coerceAtLeast(0L) ?: 0L
            val duration = mediaController?.duration?.coerceAtLeast(0L) ?: 0L
            onPlayerPositionUpdated(current, duration)
        } catch (e: Exception) {
            Log.e("SpotAudioPlayer", "seekTo error", e)
        }
    }

    fun stop() {
        pendingPlayRequest = null
        try {
            mediaController?.stop()
            mediaController?.clearMediaItems()
        } catch (_: Exception) {
        }
        stopProgressTracker()
    }

    fun release() {
        isReleased = true
        pendingPlayRequest = null
        stopProgressTracker()
        try {
            mediaController?.removeListener(playerListener)
        } catch (_: Exception) {
        }
        mediaController = null
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        SpotAudioPlaybackBridge.onSkipNextRequested = null
        SpotAudioPlaybackBridge.onSkipPreviousRequested = null
        SpotAudioPlaybackBridge.onVolumeChangedFromNotification = null
        SpotAudioPlaybackBridge.onTaskRemovedRequested = null
        scope.cancel()
    }

    private fun startProgressTracker() {
        stopProgressTracker()
        progressJob = scope.launch {
            while (isActive) {
                try {
                    val player = mediaController ?: break
                    if (player.isPlaying) {
                        val current = player.currentPosition.coerceAtLeast(0L)
                        val duration = if (player.duration > 0) player.duration else 0L
                        onPlayerPositionUpdated(current, duration)
                    }
                } catch (e: Exception) {
                    Log.e("SpotAudioPlayer", "Progress tracker error: ${e.message}")
                }
                delay(250L)
            }
        }
    }

    private fun stopProgressTracker() {
        progressJob?.cancel()
        progressJob = null
    }
}
