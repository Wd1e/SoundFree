package com.ktotogdeto.spot.player

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.ktotogdeto.spot.MainActivity
import com.ktotogdeto.spot.R
import kotlin.math.roundToInt

object SpotAudioPlaybackBridge {
    @Volatile
    var onSkipNextRequested: (() -> Unit)? = null

    @Volatile
    var onSkipPreviousRequested: (() -> Unit)? = null

    @Volatile
    var onVolumeChangedFromNotification: ((Float) -> Unit)? = null

    @Volatile
    var onTaskRemovedRequested: (() -> Unit)? = null
}

private const val ACTION_VOLUME_DOWN = "com.ktotogdeto.spot.ACTION_VOLUME_DOWN"
private const val ACTION_VOLUME_UP = "com.ktotogdeto.spot.ACTION_VOLUME_UP"
private const val VOLUME_STEP = 0.10f

@OptIn(UnstableApi::class)
private class SpotMediaNotificationProvider(
    private val context: Context,
    private val volumePercentProvider: () -> Int,
) : MediaNotification.Provider {
    private val delegate = DefaultMediaNotificationProvider.Builder(context)
        .setChannelName(R.string.playback_notification_channel_name)
        .build()
        .apply {
            setSmallIcon(R.drawable.ic_notification_music)
        }

    override fun createNotification(
        mediaSession: MediaSession,
        customLayout: ImmutableList<CommandButton>,
        actionFactory: MediaNotification.ActionFactory,
        onNotificationChangedCallback: MediaNotification.Provider.Callback,
    ): MediaNotification {
        val base = delegate.createNotification(
            mediaSession,
            customLayout,
            actionFactory,
            onNotificationChangedCallback,
        )
        val percent = volumePercentProvider().coerceIn(0, 100)
        val artist = mediaSession.player.mediaMetadata.artist
            ?.toString()
            ?.trim()
            .orEmpty()
        val volumeText = "$percent%"
        val updatedContentText = if (artist.isNotEmpty()) {
            "$artist • 🔊 $volumeText"
        } else {
            "🔊 $volumeText"
        }

        val updatedNotification = Notification.Builder.recoverBuilder(context, base.notification)
            .setContentText(updatedContentText)
            .setSubText(volumeText)
            .setOnlyAlertOnce(true)
            .build()

        return MediaNotification(base.notificationId, updatedNotification)
    }

    override fun handleCustomCommand(
        session: MediaSession,
        action: String,
        extras: Bundle,
    ): Boolean = delegate.handleCustomCommand(session, action, extras)
}

@OptIn(UnstableApi::class)
class SpotMediaPlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null
    private var exoPlayer: ExoPlayer? = null
    private var lastNotifiedPercent: Int = 100

    private val volumeDownCommand = SessionCommand(ACTION_VOLUME_DOWN, Bundle.EMPTY)
    private val volumeUpCommand = SessionCommand(ACTION_VOLUME_UP, Bundle.EMPTY)

    override fun onCreate() {
        super.onCreate()

        setMediaNotificationProvider(
            SpotMediaNotificationProvider(
                context = this,
                volumePercentProvider = {
                    val vol = exoPlayer?.volume ?: 1f
                    (vol.coerceIn(0f, 1f) * 100f).roundToInt()
                },
            ),
        )

        val httpDataSourceFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(
                "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36",
            )
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(10_000)
            .setReadTimeoutMs(10_000)

        val mediaSourceFactory = DefaultMediaSourceFactory(this)
            .setDataSourceFactory(httpDataSourceFactory)

        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .build()

        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        exoPlayer = player

        player.addListener(object : Player.Listener {
            override fun onVolumeChanged(volume: Float) {
                val percent = (volume.coerceIn(0f, 1f) * 100f).roundToInt()
                if (percent != lastNotifiedPercent) {
                    lastNotifiedPercent = percent
                    mediaSession?.setMediaButtonPreferences(buildVolumeButtons(percent))
                }
            }
        })

        val forwardingPlayer = object : ForwardingPlayer(player) {
            override fun getAvailableCommands(): Player.Commands {
                return super.getAvailableCommands().buildUpon()
                    .add(Player.COMMAND_SEEK_TO_NEXT)
                    .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                    .build()
            }

            override fun isCommandAvailable(command: Int): Boolean {
                return when (command) {
                    Player.COMMAND_SEEK_TO_NEXT,
                    Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                    Player.COMMAND_SEEK_TO_PREVIOUS,
                    Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                    -> true
                    else -> super.isCommandAvailable(command)
                }
            }

            override fun seekToNext() {
                SpotAudioPlaybackBridge.onSkipNextRequested?.invoke()
            }

            override fun seekToNextMediaItem() {
                SpotAudioPlaybackBridge.onSkipNextRequested?.invoke()
            }

            override fun seekToPrevious() {
                SpotAudioPlaybackBridge.onSkipPreviousRequested?.invoke()
            }

            override fun seekToPreviousMediaItem() {
                SpotAudioPlaybackBridge.onSkipPreviousRequested?.invoke()
            }
        }

        val initialPercent = (player.volume.coerceIn(0f, 1f) * 100f).roundToInt()
        lastNotifiedPercent = initialPercent
        val initialButtons = buildVolumeButtons(initialPercent)

        val sessionCallback = object : MediaSession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
            ): MediaSession.ConnectionResult {
                val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                    .buildUpon()
                    .add(volumeDownCommand)
                    .add(volumeUpCommand)
                    .build()
                val currentPercent = ((exoPlayer?.volume ?: 1f).coerceIn(0f, 1f) * 100f).roundToInt()
                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(sessionCommands)
                    .setMediaButtonPreferences(buildVolumeButtons(currentPercent))
                    .build()
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle,
            ): ListenableFuture<SessionResult> {
                when (customCommand.customAction) {
                    ACTION_VOLUME_DOWN -> {
                        val nextVol = ((player.volume - VOLUME_STEP).coerceIn(0f, 1f) * 100f)
                            .roundToInt() / 100f
                        applyTrackVolume(nextVol)
                        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                    }

                    ACTION_VOLUME_UP -> {
                        val nextVol = ((player.volume + VOLUME_STEP).coerceIn(0f, 1f) * 100f)
                            .roundToInt() / 100f
                        applyTrackVolume(nextVol)
                        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                    }
                }
                return super.onCustomCommand(session, controller, customCommand, args)
            }
        }

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        mediaSession = MediaSession.Builder(this, forwardingPlayer)
            .setSessionActivity(sessionActivity)
            .setCallback(sessionCallback)
            .setMediaButtonPreferences(initialButtons)
            .build()
    }

    private fun buildVolumeButtons(percent: Int): ImmutableList<CommandButton> {
        val clampedPercent = percent.coerceIn(0, 100)
        val volumeDownButton = CommandButton.Builder(CommandButton.ICON_UNDEFINED)
            .setCustomIconResId(R.drawable.ic_volume_minus)
            .setDisplayName(getString(R.string.notification_volume_down, clampedPercent))
            .setSessionCommand(volumeDownCommand)
            .setSlots(CommandButton.SLOT_OVERFLOW)
            .build()

        val volumeUpButton = CommandButton.Builder(CommandButton.ICON_UNDEFINED)
            .setCustomIconResId(R.drawable.ic_volume_plus)
            .setDisplayName(getString(R.string.notification_volume_up, clampedPercent))
            .setSessionCommand(volumeUpCommand)
            .setSlots(CommandButton.SLOT_OVERFLOW)
            .build()

        return ImmutableList.of(volumeDownButton, volumeUpButton)
    }

    private fun applyTrackVolume(volume: Float) {
        val player = exoPlayer ?: return
        val clamped = volume.coerceIn(0f, 1f)
        val percent = (clamped * 100f).roundToInt()
        lastNotifiedPercent = percent
        player.volume = clamped
        SpotAudioPlaybackBridge.onVolumeChangedFromNotification?.invoke(clamped)
        mediaSession?.setMediaButtonPreferences(buildVolumeButtons(percent))
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        SpotAudioPlaybackBridge.onTaskRemovedRequested?.invoke()
        mediaSession?.player?.run {
            playWhenReady = false
            pause()
            stop()
            clearMediaItems()
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        mediaSession?.run {
            runCatching {
                player.playWhenReady = false
                player.stop()
                player.clearMediaItems()
                player.release()
            }
            runCatching { release() }
            mediaSession = null
        }
        exoPlayer = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
}
