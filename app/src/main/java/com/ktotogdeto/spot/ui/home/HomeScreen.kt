package com.ktotogdeto.spot.ui.home

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ktotogdeto.spot.R
import com.ktotogdeto.spot.SearchUiState
import com.ktotogdeto.spot.model.AppUser
import com.ktotogdeto.spot.model.CatalogTrackSearchResult
import com.ktotogdeto.spot.model.FAVORITES_PLAYLIST_ID
import com.ktotogdeto.spot.model.GlobalPlayerState
import com.ktotogdeto.spot.model.Playlist
import com.ktotogdeto.spot.model.Track
import com.ktotogdeto.spot.model.UiState
import com.ktotogdeto.spot.model.isFavoritesPlaylist
import com.ktotogdeto.spot.model.previewSamplePlaylists
import com.ktotogdeto.spot.model.previewSampleTracks
import com.ktotogdeto.spot.ui.search.SearchTracksPane
import com.ktotogdeto.spot.ui.theme.SpotTheme

enum class HomeTab {
    LIBRARY,
    SEARCH,
}

@Composable
fun HomeScreen(
    user: AppUser,
    activeTab: HomeTab,
    playlistsState: UiState<List<Playlist>>,
    likedTracksState: UiState<List<Track>>,
    playerState: GlobalPlayerState,
    searchQuery: String,
    searchState: SearchUiState,
    sourceTrackIdsByPlaylist: Map<String, Set<String>>,
    snackbarHostState: SnackbarHostState,
    onTabSelected: (HomeTab) -> Unit,
    onPlaylistClick: (Playlist) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onRefreshPlaylistSourceIds: (List<Playlist>) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSearchSubmit: (String?) -> Unit,
    onAddTrackToPlaylist: (Playlist, CatalogTrackSearchResult) -> Unit,
    onAddTrackToNewPlaylist: (String, CatalogTrackSearchResult) -> Unit,
    onPlayPauseToggle: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onPlayerClick: () -> Unit,
    onLogoutClick: () -> Unit,
) {
    val defaultUserName = stringResource(R.string.default_user_name)
    val displayName = user.displayName.takeIf { it.isNotBlank() } ?: defaultUserName
    var isProfileSheetVisible by remember { mutableStateOf(false) }
    var isCreatePlaylistDialogVisible by remember { mutableStateOf(false) }

    val playlists = (playlistsState as? UiState.Success)?.data.orEmpty()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                MinimalHeader(
                    userName = displayName,
                    avatarUrl = user.avatarUrl,
                    onProfileClick = { isProfileSheetVisible = true },
                )
            },
            floatingActionButton = {
                if (activeTab == HomeTab.LIBRARY) {
                    FloatingActionButton(
                        onClick = { isCreatePlaylistDialogVisible = true },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("create_playlist_fab"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = stringResource(R.string.home_create_playlist),
                        )
                    }
                }
            },
            bottomBar = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    playerState.currentTrack?.let { currentTrack ->
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            MinimalMiniPlayerBar(
                                track = currentTrack,
                                progress = playerState.currentProgress,
                                isPlaying = playerState.isPlaying,
                                onPlayPauseClick = onPlayPauseToggle,
                                onSkipPreviousClick = onSkipPrevious,
                                onSkipNextClick = onSkipNext,
                                onPlayerClick = onPlayerClick,
                                applyNavigationBarsPadding = useNavigationRail,
                                modifier = Modifier.widthIn(max = 760.dp),
                            )
                        }
                    }

                    if (!useNavigationRail) {
                        NavigationBar {
                            NavigationBarItem(
                                selected = activeTab == HomeTab.LIBRARY,
                                onClick = { onTabSelected(HomeTab.LIBRARY) },
                                icon = {
                                    Icon(
                                        imageVector = if (activeTab == HomeTab.LIBRARY) {
                                            Icons.Filled.LibraryMusic
                                        } else {
                                            Icons.Outlined.LibraryMusic
                                        },
                                        contentDescription = stringResource(R.string.tab_library),
                                    )
                                },
                                label = { Text(text = stringResource(R.string.tab_library)) },
                                modifier = Modifier.testTag("nav_tab_library"),
                            )
                            NavigationBarItem(
                                selected = activeTab == HomeTab.SEARCH,
                                onClick = { onTabSelected(HomeTab.SEARCH) },
                                icon = {
                                    Icon(
                                        imageVector = if (activeTab == HomeTab.SEARCH) {
                                            Icons.Filled.Search
                                        } else {
                                            Icons.Outlined.Search
                                        },
                                        contentDescription = stringResource(R.string.tab_search),
                                    )
                                },
                                label = { Text(text = stringResource(R.string.tab_search)) },
                                modifier = Modifier.testTag("nav_tab_search"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        Spacer(modifier = Modifier.height(12.dp))
                        NavigationRailItem(
                            selected = activeTab == HomeTab.LIBRARY,
                            onClick = { onTabSelected(HomeTab.LIBRARY) },
                            icon = {
                                Icon(
                                    imageVector = if (activeTab == HomeTab.LIBRARY) {
                                        Icons.Filled.LibraryMusic
                                    } else {
                                        Icons.Outlined.LibraryMusic
                                    },
                                    contentDescription = stringResource(R.string.tab_library),
                                )
                            },
                            label = { Text(text = stringResource(R.string.tab_library)) },
                        )
                        NavigationRailItem(
                            selected = activeTab == HomeTab.SEARCH,
                            onClick = { onTabSelected(HomeTab.SEARCH) },
                            icon = {
                                Icon(
                                    imageVector = if (activeTab == HomeTab.SEARCH) {
                                        Icons.Filled.Search
                                    } else {
                                        Icons.Outlined.Search
                                    },
                                    contentDescription = stringResource(R.string.tab_search),
                                )
                            },
                            label = { Text(text = stringResource(R.string.tab_search)) },
                        )
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (activeTab) {
                        HomeTab.LIBRARY -> {
                            LibraryPlaylistsContent(
                                playlistsState = playlistsState,
                                likedTracksState = likedTracksState,
                                onPlaylistClick = onPlaylistClick,
                                onCreatePlaylistClick = { isCreatePlaylistDialogVisible = true },
                                onGoToSearchClick = { onTabSelected(HomeTab.SEARCH) },
                                onLogoutClick = onLogoutClick,
                            )
                        }
                        HomeTab.SEARCH -> {
                            SearchTracksPane(
                                query = searchQuery,
                                searchState = searchState,
                                playlists = playlists,
                                sourceTrackIdsByPlaylist = sourceTrackIdsByPlaylist,
                                onRefreshPlaylistSourceIds = onRefreshPlaylistSourceIds,
                                onQueryChange = onSearchQueryChange,
                                onSearchSubmit = onSearchSubmit,
                                onAddTrackToPlaylist = onAddTrackToPlaylist,
                                onAddTrackToNewPlaylist = onAddTrackToNewPlaylist,
                            )
                        }
                    }
                }
            }
        }
    }

    if (isProfileSheetVisible) {
        ProfileSheet(
            userName = displayName,
            email = user.email,
            avatarUrl = user.avatarUrl,
            playlistsCount = playlists.size,
            onDismiss = { isProfileSheetVisible = false },
            onLogoutClick = {
                isProfileSheetVisible = false
                onLogoutClick()
            },
        )
    }

    if (isCreatePlaylistDialogVisible) {
        CreatePlaylistDialog(
            onDismiss = { isCreatePlaylistDialogVisible = false },
            onConfirm = { title ->
                isCreatePlaylistDialogVisible = false
                onCreatePlaylist(title)
            },
        )
    }
}

@Composable
fun MinimalMiniPlayerBar(
    track: Track,
    progress: Float,
    isPlaying: Boolean,
    onPlayPauseClick: () -> Unit,
    onSkipPreviousClick: () -> Unit,
    onSkipNextClick: () -> Unit,
    onPlayerClick: () -> Unit = {},
    applyNavigationBarsPadding: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable { onPlayerClick() }
            .testTag("mini_player_bar"),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        shadowElevation = 4.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.2f),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surface),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.MusicNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp),
                    )
                    if (!track.imageUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = track.imageUrl,
                            contentDescription = track.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                IconButton(
                    onClick = onSkipPreviousClick,
                    modifier = Modifier.testTag("mini_player_prev"),
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipPrevious,
                        contentDescription = stringResource(R.string.previous_content_description),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }

                IconButton(
                    onClick = onPlayPauseClick,
                    modifier = Modifier.testTag("mini_player_play_pause"),
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) {
                                stringResource(R.string.pause_content_description)
                            } else {
                                stringResource(R.string.play_content_description)
                            },
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                IconButton(
                    onClick = onSkipNextClick,
                    modifier = Modifier.testTag("mini_player_next"),
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipNext,
                        contentDescription = stringResource(R.string.next_content_description),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
fun LibraryPlaylistsContent(
    playlistsState: UiState<List<Playlist>>,
    likedTracksState: UiState<List<Track>>,
    onPlaylistClick: (Playlist) -> Unit,
    onCreatePlaylistClick: () -> Unit,
    onGoToSearchClick: () -> Unit,
    onLogoutClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (playlistsState) {
        is UiState.Loading -> {
            Column(
                modifier = modifier
                    .fillMaxSize()
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.home_loading_playlists),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }

        is UiState.Error -> {
            Column(
                modifier = modifier
                    .fillMaxSize()
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = playlistsState.message,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedButton(onClick = onLogoutClick) {
                    Text(text = stringResource(R.string.profile_logout))
                }
            }
        }

        is UiState.Success -> {
            val likedCount = (likedTracksState as? UiState.Success)?.data?.size ?: 0
            val favoritesPlaylist = Playlist(
                id = FAVORITES_PLAYLIST_ID,
                title = stringResource(R.string.favorites_playlist_title),
                trackCount = likedCount,
                imageUrl = null,
            )

            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 156.dp),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 12.dp,
                    bottom = 88.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = modifier.fillMaxSize(),
            ) {
                item(key = FAVORITES_PLAYLIST_ID) {
                    MinimalPlaylistCard(
                        playlist = favoritesPlaylist,
                        onClick = { onPlaylistClick(favoritesPlaylist) },
                    )
                }

                items(
                    items = playlistsState.data,
                    key = { it.id },
                ) { playlist ->
                    MinimalPlaylistCard(
                        playlist = playlist,
                        onClick = { onPlaylistClick(playlist) },
                    )
                }

                if (playlistsState.data.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 24.dp, bottom = 16.dp, start = 12.dp, end = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = stringResource(R.string.home_empty_playlists),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.home_empty_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Button(
                                    onClick = onCreatePlaylistClick,
                                    modifier = Modifier.testTag("empty_create_playlist_button"),
                                ) {
                                    Text(text = stringResource(R.string.home_create_playlist))
                                }
                                OutlinedButton(
                                    onClick = onGoToSearchClick,
                                    modifier = Modifier.testTag("empty_search_tracks_button"),
                                ) {
                                    Text(text = stringResource(R.string.home_search_tracks_cta))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CreatePlaylistDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var title by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.dialog_create_playlist_title)) },
        text = {
            OutlinedTextField(
                value = title,
                onValueChange = { if (it.length <= 100) title = it },
                label = { Text(stringResource(R.string.dialog_playlist_name_label)) },
                placeholder = { Text(stringResource(R.string.dialog_playlist_name_hint)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("create_playlist_name_input"),
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title) },
                enabled = title.trim().isNotEmpty(),
                modifier = Modifier.testTag("create_playlist_confirm_button"),
            ) {
                Text(text = stringResource(R.string.create))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
fun MinimalHeader(
    userName: String,
    avatarUrl: String?,
    onProfileClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onProfileClick,
                modifier = Modifier.testTag("profile_button"),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Person,
                        contentDescription = stringResource(R.string.profile_content_description),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                    if (!avatarUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = avatarUrl,
                            contentDescription = stringResource(R.string.profile_content_description),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Text(
                text = userName,
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )

            Icon(
                imageVector = Icons.Default.CloudDone,
                contentDescription = stringResource(R.string.profile_subtitle),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(end = 8.dp)
                    .size(20.dp),
            )
        }
    }
}

@Composable
fun MinimalPlaylistCard(
    playlist: Playlist,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .testTag("playlist_card_${playlist.id}"),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column {
            PlaylistCoverArt(
                playlist = playlist,
                iconSize = 44.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(12.dp)),
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 6.dp, start = 4.dp, end = 4.dp),
            ) {
                Text(
                    text = playlist.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = pluralStringResource(
                        R.plurals.track_count,
                        playlist.trackCount,
                        playlist.trackCount,
                    ),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    maxLines = 1,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun PlaylistCoverArt(
    playlist: Playlist,
    iconSize: Dp,
    modifier: Modifier = Modifier,
) {
    val isFavorites = playlist.isFavoritesPlaylist
    val covers = playlist.effectiveCoverUrls

    Box(
        modifier = modifier.then(
            if (isFavorites) {
                Modifier.background(
                    Brush.linearGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primary,
                            MaterialTheme.colorScheme.tertiary,
                        ),
                    ),
                )
            } else {
                Modifier.background(MaterialTheme.colorScheme.surfaceVariant)
            },
        ),
        contentAlignment = Alignment.Center,
    ) {
        when {
            isFavorites -> {
                Icon(
                    imageVector = Icons.Default.Favorite,
                    contentDescription = playlist.title,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(iconSize * 1.15f),
                )
            }

            covers.isEmpty() -> {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.size(iconSize),
                )
            }

            covers.size == 1 -> {
                PlaylistCoverTile(
                    imageUrl = covers[0],
                    contentDescription = playlist.title,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            covers.size == 2 -> {
                Row(modifier = Modifier.fillMaxSize()) {
                    PlaylistCoverTile(
                        imageUrl = covers[0],
                        contentDescription = playlist.title,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                    PlaylistCoverTile(
                        imageUrl = covers[1],
                        contentDescription = playlist.title,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
            }

            covers.size == 3 -> {
                Row(modifier = Modifier.fillMaxSize()) {
                    PlaylistCoverTile(
                        imageUrl = covers[0],
                        contentDescription = playlist.title,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    ) {
                        PlaylistCoverTile(
                            imageUrl = covers[1],
                            contentDescription = playlist.title,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                        )
                        PlaylistCoverTile(
                            imageUrl = covers[2],
                            contentDescription = playlist.title,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                        )
                    }
                }
            }

            else -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    ) {
                        PlaylistCoverTile(
                            imageUrl = covers[0],
                            contentDescription = playlist.title,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                        PlaylistCoverTile(
                            imageUrl = covers[1],
                            contentDescription = playlist.title,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    ) {
                        PlaylistCoverTile(
                            imageUrl = covers[2],
                            contentDescription = playlist.title,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                        PlaylistCoverTile(
                            imageUrl = covers[3],
                            contentDescription = playlist.title,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistCoverTile(
    imageUrl: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Default.MusicNote,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
            modifier = Modifier.size(20.dp),
        )
        AsyncImage(
            model = imageUrl,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileSheet(
    userName: String,
    email: String?,
    avatarUrl: String?,
    playlistsCount: Int,
    onDismiss: () -> Unit,
    onLogoutClick: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Person,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(28.dp),
                    )
                    if (!avatarUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = avatarUrl,
                            contentDescription = userName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = userName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    if (!email.isNullOrBlank()) {
                        Text(
                            text = email,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudDone,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.profile_subtitle),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(R.string.profile_sync_description),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = stringResource(R.string.profile_playlists_count, playlistsCount),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(modifier = Modifier.height(20.dp))

            OutlinedButton(
                onClick = onLogoutClick,
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("profile_logout_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Logout,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.profile_logout),
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Preview(name = "Home Light", showBackground = true)
@Composable
fun HomeScreenLightPreview() {
    SpotTheme(darkTheme = false) {
        HomeScreen(
            user = AppUser("u1", "Александр", "alex@gmail.com"),
            activeTab = HomeTab.LIBRARY,
            playlistsState = UiState.Success(previewSamplePlaylists),
            likedTracksState = UiState.Success(previewSampleTracks.filter { it.favorite }),
            playerState = GlobalPlayerState(
                currentTrack = previewSampleTracks.first(),
                currentPositionMs = 85_000L,
                isPlaying = true,
            ),
            searchQuery = "",
            searchState = SearchUiState.Idle,
            sourceTrackIdsByPlaylist = emptyMap(),
            snackbarHostState = remember { SnackbarHostState() },
            onTabSelected = {},
            onPlaylistClick = {},
            onCreatePlaylist = {},
            onRefreshPlaylistSourceIds = {},
            onSearchQueryChange = {},
            onSearchSubmit = {},
            onAddTrackToPlaylist = { _, _ -> },
            onAddTrackToNewPlaylist = { _, _ -> },
            onPlayPauseToggle = {},
            onSkipPrevious = {},
            onSkipNext = {},
            onPlayerClick = {},
            onLogoutClick = {},
        )
    }
}

@Preview(name = "Home Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
fun HomeScreenDarkPreview() {
    SpotTheme(darkTheme = true) {
        HomeScreen(
            user = AppUser("u1", "Александр", "alex@gmail.com"),
            activeTab = HomeTab.LIBRARY,
            playlistsState = UiState.Success(previewSamplePlaylists),
            likedTracksState = UiState.Success(previewSampleTracks.filter { it.favorite }),
            playerState = GlobalPlayerState(
                currentTrack = previewSampleTracks.first(),
                currentPositionMs = 85_000L,
                isPlaying = true,
            ),
            searchQuery = "",
            searchState = SearchUiState.Idle,
            sourceTrackIdsByPlaylist = emptyMap(),
            snackbarHostState = remember { SnackbarHostState() },
            onTabSelected = {},
            onPlaylistClick = {},
            onCreatePlaylist = {},
            onRefreshPlaylistSourceIds = {},
            onSearchQueryChange = {},
            onSearchSubmit = {},
            onAddTrackToPlaylist = { _, _ -> },
            onAddTrackToNewPlaylist = { _, _ -> },
            onPlayPauseToggle = {},
            onSkipPrevious = {},
            onSkipNext = {},
            onPlayerClick = {},
            onLogoutClick = {},
        )
    }
}
