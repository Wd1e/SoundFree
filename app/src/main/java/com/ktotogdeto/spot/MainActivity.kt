package com.ktotogdeto.spot

import android.content.pm.ActivityInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.ktotogdeto.spot.model.GlobalPlayerState
import com.ktotogdeto.spot.model.Playlist
import com.ktotogdeto.spot.model.Track
import com.ktotogdeto.spot.model.getTracksForPlaylist
import com.ktotogdeto.spot.model.samplePlaylists
import com.ktotogdeto.spot.ui.auth.RegisterScreen
import com.ktotogdeto.spot.ui.home.HomeScreen
import com.ktotogdeto.spot.ui.playlist.PlaylistDetailScreen
import com.ktotogdeto.spot.ui.theme.SpotTheme
import com.ktotogdeto.spot.ui.track.TrackScreen

sealed class Screen {
    data object Register : Screen()
    data object Home : Screen()
    data class PlaylistDetail(val playlist: Playlist) : Screen()
    data object TrackPlayer : Screen()
}

class MainViewModel : ViewModel() {
    var currentScreen by mutableStateOf<Screen>(Screen.Register)
    var activePlaylist by mutableStateOf(samplePlaylists.first())
    var playerState by mutableStateOf(GlobalPlayerState())

    fun selectPlaylist(playlist: Playlist) {
        activePlaylist = playlist
        val tracks = getTracksForPlaylist(playlist.id)
        playerState = playerState.copy(
            playlist = tracks,
            currentPlaylist = playlist,
        )
        currentScreen = Screen.PlaylistDetail(playlist)
    }

    fun playTrack(clickedTrack: Track) {
        playerState = if (playerState.currentTrack?.id == clickedTrack.id) {
            playerState.copy(isPlaying = !playerState.isPlaying)
        } else {
            playerState.copy(
                currentTrack = clickedTrack,
                isPlaying = true,
            )
        }
    }

    fun togglePlayPause() {
        playerState = playerState.copy(isPlaying = !playerState.isPlaying)
    }

    fun skipPrevious() {
        if (playerState.playlist.isNotEmpty()) {
            val currentIndex = playerState.playlist.indexOfFirst { it.id == playerState.currentTrack?.id }
            val prevIndex = if (currentIndex > 0) currentIndex - 1 else playerState.playlist.lastIndex
            playerState = playerState.copy(
                currentTrack = playerState.playlist[prevIndex],
                isPlaying = true,
            )
        }
    }

    fun skipNext() {
        if (playerState.playlist.isNotEmpty()) {
            val currentIndex = playerState.playlist.indexOfFirst { it.id == playerState.currentTrack?.id }
            val nextIndex = if ((currentIndex != -1) && (currentIndex < playerState.playlist.lastIndex)) {
                currentIndex + 1
            } else {
                0
            }
            playerState = playerState.copy(
                currentTrack = playerState.playlist[nextIndex],
                isPlaying = true,
            )
        }
    }

    fun navigateToTrackPlayer() {
        currentScreen = Screen.TrackPlayer
    }

    fun exitTrackPlayer() {
        currentScreen = Screen.PlaylistDetail(activePlaylist)
    }

    fun navigateToHome() {
        currentScreen = Screen.Home
    }

    fun login() {
        currentScreen = Screen.Home
    }
}

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        enableEdgeToEdge()
        setContent {
            SpotTheme {
                Crossfade(targetState = viewModel.currentScreen, label = "ScreenTransition") { screen ->
                    when (screen) {
                        is Screen.Register -> {
                            RegisterScreen(
                                onSpotifyLoginClicked = {
                                    viewModel.login()
                                },
                            )
                        }
                        is Screen.Home -> {
                            HomeScreen(
                                playerState = viewModel.playerState,
                                onPlayPauseToggle = { viewModel.togglePlayPause() },
                                onSkipPrevious = { viewModel.skipPrevious() },
                                onSkipNext = { viewModel.skipNext() },
                                onPlaylistClick = { playlist ->
                                    viewModel.selectPlaylist(playlist)
                                },
                                onProfileClick = {
                                    // Авторизация один раз
                                },
                                onPlayerClick = {
                                    viewModel.navigateToTrackPlayer()
                                },
                            )
                        }
                        is Screen.PlaylistDetail -> {
                            BackHandler {
                                viewModel.navigateToHome()
                            }
                            PlaylistDetailScreen(
                                playlist = screen.playlist,
                                playerState = viewModel.playerState,
                                onTrackClick = { track -> viewModel.playTrack(track) },
                                onPlayPauseToggle = { viewModel.togglePlayPause() },
                                onSkipPrevious = { viewModel.skipPrevious() },
                                onSkipNext = { viewModel.skipNext() },
                                onBackClick = {
                                    viewModel.navigateToHome()
                                },
                                onPlayerClick = {
                                    viewModel.navigateToTrackPlayer()
                                },
                            )
                        }
                        is Screen.TrackPlayer -> {
                            BackHandler {
                                viewModel.exitTrackPlayer()
                            }
                            TrackScreen(
                                playerState = viewModel.playerState,
                                onPlayPauseToggle = { viewModel.togglePlayPause() },
                                onSkipPrevious = { viewModel.skipPrevious() },
                                onSkipNext = { viewModel.skipNext() },
                                onBackClick = {
                                    viewModel.exitTrackPlayer()
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
