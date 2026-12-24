package com.ktotogdeto.spot

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.auth.userProfileChangeRequest
import com.google.firebase.firestore.FirebaseFirestore
import com.ktotogdeto.spot.data.auth.ProfilePreferences
import com.ktotogdeto.spot.data.auth.authStateFlow
import com.ktotogdeto.spot.data.auth.signOutFromGoogle
import com.ktotogdeto.spot.data.firestore.LibraryRepository
import com.ktotogdeto.spot.data.itunes.ItunesRepository
import com.ktotogdeto.spot.model.AppUser
import com.ktotogdeto.spot.model.Playlist
import com.ktotogdeto.spot.model.UiState
import com.ktotogdeto.spot.model.isFavoritesPlaylist
import com.ktotogdeto.spot.ui.auth.AuthScreen
import com.ktotogdeto.spot.ui.home.HomeScreen
import com.ktotogdeto.spot.ui.home.HomeTab
import com.ktotogdeto.spot.ui.playlist.PlaylistDetailScreen
import com.ktotogdeto.spot.ui.theme.SpotTheme
import com.ktotogdeto.spot.ui.track.TrackScreen
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

sealed interface AuthenticatedDestination {
    data object Home : AuthenticatedDestination
    data class PlaylistDetail(val playlist: Playlist) : AuthenticatedDestination
    data object TrackPlayer : AuthenticatedDestination
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            SpotTheme {
                AppNavigation()
            }
        }
    }
}

@Composable
fun AppNavigation(auth: FirebaseAuth = Firebase.auth) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(
            onAuthSuccess = {
                // AuthStateListener updates currentUser automatically
            },
        )
    } else {
        val uid = user.uid
        val appUser = AppUser(
            id = uid,
            displayName = user.displayName ?: "",
            email = user.email,
            avatarUrl = user.photoUrl?.toString(),
        )
        key(uid) {
            AuthenticatedSpotApp(user = appUser)
        }
    }
}

@Composable
fun AuthenticatedSpotApp(user: AppUser) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val profilePrefs = remember(context) { ProfilePreferences(context) }

    var effectiveUser by remember(user.id) {
        mutableStateOf(
            user.copy(
                displayName = profilePrefs.getDisplayName(user.id) ?: user.displayName,
                avatarUrl = profilePrefs.getAvatarUriString(user.id) ?: user.avatarUrl,
            ),
        )
    }

    val viewModel: SpotViewModel = viewModel(
        key = user.id,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                SpotViewModel(
                    libraryRepository = LibraryRepository(db),
                    itunesRepository = ItunesRepository(),
                    currentUserId = user.id,
                    applicationContext = app.applicationContext,
                )
            }
        },
    )

    val playlistsState by viewModel.playlistsState.collectAsStateWithLifecycle()
    val likedTracksState by viewModel.likedTracksState.collectAsStateWithLifecycle()
    val tracksState by viewModel.selectedPlaylistTracksState.collectAsStateWithLifecycle()
    val playerState by viewModel.playerState.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchState by viewModel.searchState.collectAsStateWithLifecycle()
    val sourceTrackIdsByPlaylist by viewModel.sourceTrackIdsByPlaylist.collectAsStateWithLifecycle()

    var activeTab by remember { mutableStateOf(HomeTab.LIBRARY) }
    var destination by remember { mutableStateOf<AuthenticatedDestination>(AuthenticatedDestination.Home) }
    var previousBeforePlayer by remember { mutableStateOf<AuthenticatedDestination>(AuthenticatedDestination.Home) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.snackbarMessages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {}

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val livePlaylists = (playlistsState as? UiState.Success)?.data.orEmpty()

    AnimatedContent(
        targetState = destination,
        contentKey = { dest ->
            when (dest) {
                is AuthenticatedDestination.Home -> "home"
                is AuthenticatedDestination.PlaylistDetail -> "playlist_${dest.playlist.id}"
                is AuthenticatedDestination.TrackPlayer -> "player"
            }
        },
        transitionSpec = {
            when {
                targetState is AuthenticatedDestination.TrackPlayer -> {
                    (slideInVertically(
                        animationSpec = tween(280, easing = FastOutSlowInEasing),
                        initialOffsetY = { it / 2 },
                    ) + fadeIn(tween(220))) togetherWith
                        (scaleOut(
                            targetScale = 0.96f,
                            animationSpec = tween(220),
                        ) + fadeOut(tween(180)))
                }

                initialState is AuthenticatedDestination.TrackPlayer -> {
                    (scaleIn(
                        initialScale = 0.96f,
                        animationSpec = tween(240),
                    ) + fadeIn(tween(200))) togetherWith
                        (slideOutVertically(
                            animationSpec = tween(260, easing = FastOutSlowInEasing),
                            targetOffsetY = { it / 2 },
                        ) + fadeOut(tween(180)))
                }

                targetState is AuthenticatedDestination.PlaylistDetail -> {
                    (slideInHorizontally(
                        animationSpec = tween(250, easing = FastOutSlowInEasing),
                        initialOffsetX = { it / 3 },
                    ) + fadeIn(tween(210))) togetherWith
                        (slideOutHorizontally(
                            animationSpec = tween(230, easing = FastOutSlowInEasing),
                            targetOffsetX = { -it / 6 },
                        ) + fadeOut(tween(170)))
                }

                else -> {
                    (slideInHorizontally(
                        animationSpec = tween(250, easing = FastOutSlowInEasing),
                        initialOffsetX = { -it / 4 },
                    ) + fadeIn(tween(210))) togetherWith
                        (slideOutHorizontally(
                            animationSpec = tween(230, easing = FastOutSlowInEasing),
                            targetOffsetX = { it / 3 },
                        ) + fadeOut(tween(170)))
                }
            }
        },
        label = "AppScreenTransition",
    ) { current ->
        when (current) {
            is AuthenticatedDestination.Home -> {
                if (activeTab == HomeTab.SEARCH) {
                    BackHandler {
                        viewModel.resetSearch()
                        activeTab = HomeTab.LIBRARY
                    }
                }
                HomeScreen(
                    user = effectiveUser,
                    activeTab = activeTab,
                    playlistsState = playlistsState,
                    likedTracksState = likedTracksState,
                    playerState = playerState,
                    searchQuery = searchQuery,
                    searchState = searchState,
                    sourceTrackIdsByPlaylist = sourceTrackIdsByPlaylist,
                    snackbarHostState = snackbarHostState,
                    onTabSelected = { newTab ->
                        if (newTab != activeTab) {
                            viewModel.resetSearch()
                            activeTab = newTab
                        }
                    },
                    onPlaylistClick = { playlist ->
                        viewModel.selectPlaylist(playlist.id)
                        destination = AuthenticatedDestination.PlaylistDetail(playlist)
                    },
                    onCreatePlaylist = { title ->
                        viewModel.createPlaylist(title)
                    },
                    onRefreshPlaylistSourceIds = { playlists ->
                        viewModel.refreshAllPlaylistSourceIds(playlists)
                    },
                    onSearchQueryChange = { viewModel.onSearchQueryChanged(it) },
                    onSearchSubmit = { viewModel.submitSearch(it) },
                    onAddTrackToPlaylist = { playlist, track ->
                        viewModel.addTrackToPlaylist(playlist, track)
                    },
                    onAddTrackToNewPlaylist = { newTitle, track ->
                        viewModel.addTrackToNewPlaylist(newTitle, track)
                    },
                    onPlayPauseToggle = { viewModel.togglePlayPause() },
                    onSkipPrevious = { viewModel.skipPrevious() },
                    onSkipNext = { viewModel.skipNext() },
                    onPlayerClick = {
                        previousBeforePlayer = AuthenticatedDestination.Home
                        destination = AuthenticatedDestination.TrackPlayer
                    },
                    onUpdateProfile = { newName, newAvatarUri ->
                        scope.launch {
                            val cleanName = newName.trim()
                            if (cleanName.isNotEmpty()) {
                                profilePrefs.setDisplayName(user.id, cleanName)
                                runCatching {
                                    Firebase.auth.currentUser?.updateProfile(
                                        userProfileChangeRequest { displayName = cleanName },
                                    )?.await()
                                }
                            }
                            val savedAvatarUri = if (newAvatarUri != null) {
                                profilePrefs.saveAvatarFromUri(user.id, newAvatarUri)
                            } else {
                                null
                            }
                            effectiveUser = effectiveUser.copy(
                                displayName = cleanName.ifEmpty { effectiveUser.displayName },
                                avatarUrl = savedAvatarUri ?: effectiveUser.avatarUrl,
                            )
                            snackbarHostState.showSnackbar(context.getString(R.string.profile_saved))
                        }
                    },
                    onLogoutClick = {
                        viewModel.stopPlayback()
                        signOutFromGoogle(
                            credentialManager = credentialManager,
                            scope = scope,
                        )
                    },
                )
            }

            is AuthenticatedDestination.PlaylistDetail -> {
                val likedCount = (likedTracksState as? UiState.Success)?.data?.size ?: current.playlist.trackCount
                val syncedPlaylist = if (current.playlist.isFavoritesPlaylist) {
                    current.playlist.copy(trackCount = likedCount)
                } else {
                    livePlaylists.find { it.id == current.playlist.id } ?: current.playlist
                }
                BackHandler {
                    viewModel.selectPlaylist(null)
                    destination = AuthenticatedDestination.Home
                }
                PlaylistDetailScreen(
                    playlist = syncedPlaylist,
                    tracksState = tracksState,
                    playerState = playerState,
                    snackbarHostState = snackbarHostState,
                    onTrackClick = { track ->
                        viewModel.playTrack(track, fromPlaylist = syncedPlaylist)
                    },
                    onToggleFavorite = { track ->
                        if (syncedPlaylist.isFavoritesPlaylist) {
                            viewModel.unlikeFromFavorites(track)
                        } else {
                            viewModel.toggleTrackFavorite(
                                playlistId = track.playlistId.ifBlank { syncedPlaylist.id },
                                trackId = track.id,
                                currentFavorite = track.favorite,
                            )
                        }
                    },
                    onDeleteTrack = { track ->
                        viewModel.removeTrackFromPlaylist(
                            playlistId = track.playlistId.ifBlank { syncedPlaylist.id },
                            trackId = track.id,
                        )
                    },
                    onAddTracksClick = {
                        viewModel.selectPlaylist(null)
                        viewModel.resetSearch()
                        activeTab = HomeTab.SEARCH
                        destination = AuthenticatedDestination.Home
                    },
                    onRenamePlaylist = { newTitle ->
                        viewModel.renamePlaylist(syncedPlaylist.id, newTitle)
                    },
                    onDeletePlaylist = {
                        viewModel.deletePlaylist(syncedPlaylist.id) {
                            destination = AuthenticatedDestination.Home
                        }
                    },
                    onPlayPauseToggle = { viewModel.togglePlayPause() },
                    onSkipPrevious = { viewModel.skipPrevious() },
                    onSkipNext = { viewModel.skipNext() },
                    onPlayerClick = {
                        previousBeforePlayer = AuthenticatedDestination.PlaylistDetail(syncedPlaylist)
                        destination = AuthenticatedDestination.TrackPlayer
                    },
                    onBackClick = {
                        viewModel.selectPlaylist(null)
                        destination = AuthenticatedDestination.Home
                    },
                )
            }

            is AuthenticatedDestination.TrackPlayer -> {
                val exitPlayer = {
                    destination = when (val prev = previousBeforePlayer) {
                        is AuthenticatedDestination.Home,
                        is AuthenticatedDestination.PlaylistDetail,
                        -> prev
                        else -> AuthenticatedDestination.Home
                    }
                }
                BackHandler {
                    exitPlayer()
                }
                TrackScreen(
                    playerState = playerState,
                    artistTracksProvider = { artist -> viewModel.getTracksForArtist(artist) },
                    onPlayPauseToggle = { viewModel.togglePlayPause() },
                    onSkipPrevious = { viewModel.skipPrevious() },
                    onSkipNext = { viewModel.skipNext() },
                    onSeek = { progress -> viewModel.seekTo(progress) },
                    onVolumeChange = { volume -> viewModel.setVolume(volume) },
                    onFavoriteToggle = { track ->
                        val playlistId = track.playlistId.ifBlank { playerState.currentPlaylist?.id.orEmpty() }
                        if (playlistId.isNotBlank()) {
                            viewModel.toggleTrackFavorite(
                                playlistId = playlistId,
                                trackId = track.id,
                                currentFavorite = track.favorite,
                            )
                        }
                    },
                    onRemoveFromPlaylist = { track ->
                        val playlistId = track.playlistId.ifBlank { playerState.currentPlaylist?.id.orEmpty() }
                        if (playlistId.isNotBlank()) {
                            viewModel.removeTrackFromPlaylist(playlistId, track.id) {
                                if (playerState.playlist.size <= 1) {
                                    exitPlayer()
                                }
                            }
                        }
                    },
                    onShuffleToggle = { viewModel.toggleShuffle() },
                    onRepeatToggle = { viewModel.cycleRepeatMode() },
                    onNavigateToPlaylist = {
                        val playlist = playerState.currentPlaylist ?: livePlaylists.firstOrNull()
                        if (playlist != null) {
                            viewModel.selectPlaylist(playlist.id)
                            destination = AuthenticatedDestination.PlaylistDetail(playlist)
                        } else {
                            destination = AuthenticatedDestination.Home
                        }
                    },
                    onArtistTrackClick = { track ->
                        viewModel.playTrack(track)
                    },
                    onBackClick = {
                        exitPlayer()
                    },
                )
            }
        }
    }
}
