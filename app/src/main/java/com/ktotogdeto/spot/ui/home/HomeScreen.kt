package com.ktotogdeto.spot.ui.home

import android.content.res.Configuration
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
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
import com.ktotogdeto.spot.ui.components.AnimatedEqualizerBars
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
    onUpdateProfile: (String, Uri?) -> Unit = { _, _ -> },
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
                    AnimatedVisibility(
                        visible = playerState.currentTrack != null,
                        enter = slideInVertically { it } + fadeIn(),
                        exit = slideOutVertically { it } + fadeOut(),
                    ) {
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
                                    modifier = Modifier.widthIn(max = 760.dp),
                                )
                            }
                        }
                    }

                    if (!useNavigationRail) {
                        SpotCompactBottomBar(
                            activeTab = activeTab,
                            onTabSelected = onTabSelected,
                        )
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
                    AnimatedContent(
                        targetState = activeTab,
                        transitionSpec = {
                            (fadeIn(tween(220)) + scaleIn(initialScale = 0.985f, animationSpec = tween(220)))
                                .togetherWith(fadeOut(tween(160)))
                        },
                        label = "HomeTabTransition",
                    ) { tab ->
                        when (tab) {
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
    }

    if (isProfileSheetVisible) {
        ProfileSheet(
            userName = displayName,
            avatarUrl = user.avatarUrl,
            onDismiss = { isProfileSheetVisible = false },
            onSaveProfile = { newName, newAvatarUri ->
                isProfileSheetVisible = false
                onUpdateProfile(newName, newAvatarUri)
            },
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
fun SpotCompactBottomBar(
    activeTab: HomeTab,
    onTabSelected: (HomeTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .height(54.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SpotCompactNavItem(
                    selected = activeTab == HomeTab.LIBRARY,
                    icon = if (activeTab == HomeTab.LIBRARY) Icons.Filled.LibraryMusic else Icons.Outlined.LibraryMusic,
                    label = stringResource(R.string.tab_library),
                    onClick = { onTabSelected(HomeTab.LIBRARY) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("nav_tab_library"),
                )
                SpotCompactNavItem(
                    selected = activeTab == HomeTab.SEARCH,
                    icon = if (activeTab == HomeTab.SEARCH) Icons.Filled.Search else Icons.Outlined.Search,
                    label = stringResource(R.string.tab_search),
                    onClick = { onTabSelected(HomeTab.SEARCH) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("nav_tab_search"),
                )
            }
        }
    }
}

@Composable
private fun SpotCompactNavItem(
    selected: Boolean,
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pillColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        animationSpec = tween(200),
        label = "NavPillColor",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(200),
        label = "NavContentColor",
    )

    Column(
        modifier = modifier
            .fillMaxHeight()
            .clickable(role = Role.Tab, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(pillColor)
                .padding(horizontal = 16.dp, vertical = 3.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(21.dp),
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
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
                    if (isPlaying) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.42f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            AnimatedEqualizerBars(
                                isPlaying = true,
                                barColor = Color.White,
                                maxHeight = 14.dp,
                                barWidth = 2.5.dp,
                                spacing = 2.dp,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                AnimatedContent(
                    targetState = track,
                    contentKey = { it.id },
                    transitionSpec = {
                        fadeIn(tween(200)).togetherWith(fadeOut(tween(150)))
                    },
                    label = "MiniPlayerTrackInfo",
                    modifier = Modifier.weight(1f),
                ) { animatedTrack ->
                    Column {
                        Text(
                            text = animatedTrack.title,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Clip,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.basicMarquee(
                                iterations = Int.MAX_VALUE,
                                repeatDelayMillis = 1800,
                                initialDelayMillis = 800,
                                spacing = MarqueeSpacing(28.dp),
                                velocity = 36.dp,
                            ),
                        )
                        Text(
                            text = animatedTrack.artist,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Clip,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.basicMarquee(
                                iterations = Int.MAX_VALUE,
                                repeatDelayMillis = 1800,
                                initialDelayMillis = 800,
                                spacing = MarqueeSpacing(28.dp),
                                velocity = 36.dp,
                            ),
                        )
                    }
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
    avatarUrl: String?,
    onDismiss: () -> Unit,
    onSaveProfile: (String, Uri?) -> Unit,
    onLogoutClick: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draftName by remember(userName) { mutableStateOf(userName) }
    var pickedAvatarUri by remember { mutableStateOf<Uri?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            pickedAvatarUri = uri
        }
    }

    val displayedAvatarModel: Any? = pickedAvatarUri ?: avatarUrl?.takeIf { it.isNotBlank() }
    val hasChanges = (draftName.trim().isNotEmpty() && draftName.trim() != userName) || pickedAvatarUri != null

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
                .padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.profile_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.Start),
            )

            Spacer(modifier = Modifier.height(16.dp))

            Box(
                modifier = Modifier
                    .size(88.dp)
                    .clickable {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    }
                    .testTag("profile_avatar_picker"),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Person,
                        contentDescription = stringResource(R.string.profile_change_avatar),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(38.dp),
                    )
                    if (displayedAvatarModel != null) {
                        AsyncImage(
                            model = displayedAvatarModel,
                            contentDescription = draftName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.PhotoCamera,
                        contentDescription = stringResource(R.string.profile_change_avatar),
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            OutlinedTextField(
                value = draftName,
                onValueChange = { if (it.length <= 50) draftName = it },
                label = { Text(stringResource(R.string.profile_name_label)) },
                placeholder = { Text(stringResource(R.string.profile_name_hint)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_name_input"),
            )

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = { onSaveProfile(draftName.trim(), pickedAvatarUri) },
                enabled = hasChanges && draftName.trim().isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("profile_save_button"),
            ) {
                Text(
                    text = stringResource(R.string.save),
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            TextButton(
                onClick = onLogoutClick,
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
                    fontWeight = FontWeight.Medium,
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
