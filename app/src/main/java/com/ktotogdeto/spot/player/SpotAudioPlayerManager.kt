package com.ktotogdeto.spot.player

import android.content.Context
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
class SpotAudioPlayerManager(
    context: Context,
    private val onPlayerStateIsPlayingChanged: (Boolean) -> Unit = {},
    private val onPlayerPositionUpdated: (currentMs: Long, totalMs: Long) -> Unit = { _, _ -> },
    private val onPlayerTrackEnded: () -> Unit = {},
    private val onPlayerErrorOccurred: (String) -> Unit = {},
) {
    private val scope = CoroutineScope(Dispatchers.Main + Job())
    private var progressJob: Job? = null

    private val httpDataSourceFactory = DefaultHttpDataSource.Factory()
        .setUserAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
        .setAllowCrossProtocolRedirects(true)

    private val mediaSourceFactory = DefaultMediaSourceFactory(context.applicationContext)
        .setDataSourceFactory(httpDataSourceFactory)

    private val audioAttributes = AudioAttributes.Builder()
        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
        .setUsage(C.USAGE_MEDIA)
        .build()

    private var exoPlayer: ExoPlayer? = ExoPlayer.Builder(context.applicationContext)
        .setMediaSourceFactory(mediaSourceFactory)
        .setAudioAttributes(audioAttributes, true)
        .build().apply {
            addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    onPlayerStateIsPlayingChanged(isPlaying)
                    if (isPlaying) {
                        startProgressTracker()
                    } else {
                        stopProgressTracker()
                    }
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_ENDED) {
                        stopProgressTracker()
                        onPlayerTrackEnded()
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    Log.e("SpotAudioPlayer", "ExoPlayer error: ${error.message}", error)
                    stopProgressTracker()
                    onPlayerErrorOccurred(error.localizedMessage ?: "Ошибка воспроизведения аудио")
                }
            })
        }

    val isPlaying: Boolean
        get() = exoPlayer?.isPlaying == true

    fun playUrl(audioUrl: String, startPositionMs: Long = 0L) {
        val player = exoPlayer ?: return
        try {
            Log.d("SpotAudioPlayer", "Playing URL: $audioUrl")
            player.stop()
            player.clearMediaItems()
            val mediaItem = MediaItem.fromUri(audioUrl)
            player.setMediaItem(mediaItem)
            player.seekTo(startPositionMs.coerceAtLeast(0L))
            player.prepare()
            player.play()
        } catch (e: Exception) {
            Log.e("SpotAudioPlayer", "Error starting media playback: ${e.message}", e)
            onPlayerErrorOccurred(e.localizedMessage ?: "Не удалось воспроизвести аудио")
        }
    }

    fun play() {
        try { exoPlayer?.play() } catch (e: Exception) { Log.e("SpotAudioPlayer", "play error", e) }
    }

    fun pause() {
        try { exoPlayer?.pause() } catch (e: Exception) { Log.e("SpotAudioPlayer", "pause error", e) }
    }

    fun togglePlayPause() {
        val player = exoPlayer ?: return
        try {
            if (player.isPlaying) {
                player.pause()
            } else {
                player.play()
            }
        } catch (e: Exception) {
            Log.e("SpotAudioPlayer", "togglePlayPause error", e)
        }
    }

    fun seekTo(positionMs: Long) {
        try {
            exoPlayer?.seekTo(positionMs)
            val current = exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: 0L
            val duration = exoPlayer?.duration?.coerceAtLeast(0L) ?: 0L
            onPlayerPositionUpdated(current, duration)
        } catch (e: Exception) {
            Log.e("SpotAudioPlayer", "seekTo error", e)
        }
    }

    fun stop() {
        try { exoPlayer?.stop() } catch (_: Exception) {}
        stopProgressTracker()
    }

    fun release() {
        stopProgressTracker()
        try { exoPlayer?.release() } catch (_: Exception) {}
        exoPlayer = null
    }

    private fun startProgressTracker() {
        stopProgressTracker()
        progressJob = scope.launch {
            while (isActive) {
                try {
                    val player = exoPlayer ?: break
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
