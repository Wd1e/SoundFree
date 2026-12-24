package com.ktotogdeto.spot.ui.playlist

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ktotogdeto.spot.R
import com.ktotogdeto.spot.model.GlobalPlayerState
import com.ktotogdeto.spot.model.Playlist
import com.ktotogdeto.spot.model.Track
import com.ktotogdeto.spot.model.UiState
import com.ktotogdeto.spot.model.isFavoritesPlaylist
import com.ktotogdeto.spot.model.previewSampleTracks
import com.ktotogdeto.spot.ui.components.AnimatedEqualizerBars
import com.ktotogdeto.spot.ui.home.MinimalMiniPlayerBar
import com.ktotogdeto.spot.ui.home.PlaylistCoverArt
import com.ktotogdeto.spot.ui.theme.SpotTheme
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

fun formatTotalDuration(durationMs: Long): String {
    val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return when {
        hours > 0L -> String.format(Locale.US, "%d ч %d мин", hours, minutes)
        (minutes > 0L) && (seconds > 0L) -> String.format(Locale.US, "%d мин %d сек", minutes, seconds)
        minutes > 0L -> String.format(Locale.US, "%d мин", minutes)
        else -> String.format(Locale.US, "%d сек", seconds)
    }
}

@Composable
fun PlaylistDetailScreen(
    playlist: Playlist,
    tracksState: UiState<List<Track>>,
    playerState: GlobalPlayerState,
    snackbarHostState: SnackbarHostState,
    onTrackClick: (Track) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onDeleteTrack: (Track) -> Unit,
    onAddTracksClick: () -> Unit,
    onRenamePlaylist: (String) -> Unit,
    onDeletePlaylist: () -> Unit,
    onPlayPauseToggle: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onPlayerClick: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var isRenameDialogVisible by remember { mutableStateOf(false) }
    var isDeletePlaylistDialogVisible by remember { mutableStateOf(false) }
    var openedTrackId by remember { mutableStateOf<String?>(null) }
    var selectedTrackId by remember(playlist.id) {
        mutableStateOf(playerState.currentTrack?.id)
    }

    LaunchedEffect(playerState.currentTrack?.id, playerState.isPlaying) {
        val activeId = playerState.currentTrack?.id
        if (activeId == null) {
            if (selectedTrackId != null && !playerState.isPlaying) {
                selectedTrackId = null
            }
        } else if (playerState.isPlaying) {
            selectedTrackId = activeId
        }
    }

    val isFavorites = playlist.isFavoritesPlaylist
    val loadedTracks = (tracksState as? UiState.Success)?.data.orEmpty()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            PlaylistDetailHeader(
                isSystemPlaylist = isFavorites,
                onBackClick = onBackClick,
                onRenameClick = { isRenameDialogVisible = true },
                onDeleteClick = { isDeletePlaylistDialogVisible = true },
            )
        },
        floatingActionButton = {
            if (!isFavorites) {
                FloatingActionButton(
                    onClick = onAddTracksClick,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("playlist_add_tracks_fab"),
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = stringResource(R.string.playlist_add_tracks),
                    )
                }
            }
        },
        bottomBar = {
            AnimatedVisibility(
                visible = playerState.currentTrack != null,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
            ) {
                playerState.currentTrack?.let { track ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding(),
                        contentAlignment = Alignment.Center,
                    ) {
                        MinimalMiniPlayerBar(
                            track = track,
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
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = 88.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    PlaylistInfoSection(
                        playlist = playlist,
                        tracks = loadedTracks,
                    )
                }

                when (tracksState) {
                    is UiState.Loading -> {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 40.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = stringResource(R.string.playlist_loading_tracks),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    is UiState.Error -> {
                        item {
                            Text(
                                text = tracksState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 32.dp),
                            )
                        }
                    }

                    is UiState.Success -> {
                        if (tracksState.data.isEmpty()) {
                            item {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 32.dp, horizontal = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    if (isFavorites) {
                                        Icon(
                                            imageVector = Icons.Outlined.FavoriteBorder,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(44.dp),
                                        )
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Text(
                                            text = stringResource(R.string.favorites_empty_title),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onBackground,
                                            textAlign = TextAlign.Center,
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = stringResource(R.string.favorites_empty_hint),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center,
                                        )
                                    } else {
                                        Text(
                                            text = stringResource(R.string.playlist_empty),
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center,
                                        )
                                        Spacer(modifier = Modifier.height(14.dp))
                                        Button(onClick = onAddTracksClick) {
                                            Text(text = stringResource(R.string.playlist_add_tracks))
                                        }
                                    }
                                }
                            }
                        } else {
                            itemsIndexed(
                                items = tracksState.data,
                                key = { _, track -> "${track.playlistId}:${track.id}" },
                            ) { index, track ->
                                val isPlayingCurrent = playerState.currentTrack?.id == track.id && playerState.isPlaying
                                val isSelected = isPlayingCurrent || selectedTrackId == track.id
                                SwipeableTrackListItem(
                                    index = index + 1,
                                    track = track,
                                    isSelected = isSelected,
                                    isPlaying = isPlayingCurrent,
                                    deleteActionLabel = if (isFavorites) {
                                        stringResource(R.string.swipe_favorite_remove)
                                    } else {
                                        stringResource(R.string.swipe_delete)
                                    },
                                    isDeleteRevealed = openedTrackId == track.id,
                                    onRevealDeleteChange = { revealed ->
                                        openedTrackId = if (revealed) {
                                            track.id
                                        } else if (openedTrackId == track.id) {
                                            null
                                        } else {
                                            openedTrackId
                                        }
                                    },
                                    onSingleClick = {
                                        if (openedTrackId != null) {
                                            openedTrackId = null
                                        } else {
                                            selectedTrackId = track.id
                                        }
                                    },
                                    onDoubleClick = {
                                        openedTrackId = null
                                        selectedTrackId = track.id
                                        onTrackClick(track)
                                    },
                                    onToggleFavorite = {
                                        openedTrackId = null
                                        onToggleFavorite(track)
                                    },
                                    onDeleteClick = {
                                        openedTrackId = null
                                        if (selectedTrackId == track.id) {
                                            selectedTrackId = null
                                        }
                                        if (isFavorites) {
                                            onToggleFavorite(track)
                                        } else {
                                            onDeleteTrack(track)
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (isRenameDialogVisible) {
        var draftTitle by remember(playlist.title) { mutableStateOf(playlist.title) }
        AlertDialog(
            onDismissRequest = { isRenameDialogVisible = false },
            title = { Text(stringResource(R.string.dialog_rename_playlist_title)) },
            text = {
                OutlinedTextField(
                    value = draftTitle,
                    onValueChange = { if (it.length <= 100) draftTitle = it },
                    label = { Text(stringResource(R.string.dialog_playlist_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        isRenameDialogVisible = false
                        onRenamePlaylist(draftTitle)
                    },
                    enabled = draftTitle.trim().isNotEmpty(),
                ) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { isRenameDialogVisible = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (isDeletePlaylistDialogVisible) {
        AlertDialog(
            onDismissRequest = { isDeletePlaylistDialogVisible = false },
            title = { Text(stringResource(R.string.dialog_delete_playlist_title)) },
            text = {
                Text(stringResource(R.string.dialog_delete_playlist_message, playlist.title))
            },
            confirmButton = {
                Button(
                    onClick = {
                        isDeletePlaylistDialogVisible = false
                        onDeletePlaylist()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { isDeletePlaylistDialogVisible = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
fun PlaylistDetailHeader(
    isSystemPlaylist: Boolean,
    onBackClick: () -> Unit,
    onRenameClick: () -> Unit,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var isMenuExpanded by remember { mutableStateOf(false) }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBackClick,
                modifier = Modifier.testTag("playlist_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.back_content_description),
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
            Text(
                text = if (isSystemPlaylist) {
                    stringResource(R.string.favorites_header_title)
                } else {
                    stringResource(R.string.playlist_header_title)
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 8.dp),
            )
            if (!isSystemPlaylist) {
                Box {
                    IconButton(
                        onClick = { isMenuExpanded = true },
                        modifier = Modifier.testTag("playlist_more_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = stringResource(R.string.playlist_more_options),
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    DropdownMenu(
                        expanded = isMenuExpanded,
                        onDismissRequest = { isMenuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.playlist_rename_content_description)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = null,
                                )
                            },
                            onClick = {
                                isMenuExpanded = false
                                onRenameClick()
                            },
                            modifier = Modifier.testTag("playlist_rename_button"),
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.playlist_delete_content_description),
                                    color = MaterialTheme.colorScheme.error,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            },
                            onClick = {
                                isMenuExpanded = false
                                onDeleteClick()
                            },
                            modifier = Modifier.testTag("playlist_delete_button"),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PlaylistInfoSection(
    playlist: Playlist,
    tracks: List<Track>,
    modifier: Modifier = Modifier,
) {
    val displayCount = if (tracks.isNotEmpty()) tracks.size else playlist.trackCount
    val totalDurationMs = remember(tracks) { tracks.sumOf { it.durationMs } }
    val formattedTotalDuration = remember(totalDurationMs) { formatTotalDuration(totalDurationMs) }
    val trackCountText = pluralStringResource(R.plurals.track_count, displayCount, displayCount)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 12.dp, start = 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val effectivePlaylist = remember(playlist, tracks) {
            if (playlist.isFavoritesPlaylist || tracks.isEmpty()) {
                playlist
            } else {
                val trackCovers = tracks
                    .mapNotNull { it.imageUrl?.trim()?.takeIf { url -> url.isNotEmpty() } }
                    .distinct()
                    .take(4)
                playlist.copy(
                    imageUrl = trackCovers.firstOrNull() ?: playlist.imageUrl,
                    coverUrls = trackCovers,
                )
            }
        }

        PlaylistCoverArt(
            playlist = effectivePlaylist,
            iconSize = 36.dp,
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(14.dp)),
        )

        Spacer(modifier = Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = playlist.title,
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (totalDurationMs > 0L) "$trackCountText • $formattedTotalDuration" else trackCountText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun SwipeableTrackListItem(
    index: Int,
    track: Track,
    isSelected: Boolean,
    isPlaying: Boolean,
    deleteActionLabel: String,
    isDeleteRevealed: Boolean,
    onRevealDeleteChange: (Boolean) -> Unit,
    onSingleClick: () -> Unit,
    onDoubleClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val currentOnToggleFavorite by rememberUpdatedState(onToggleFavorite)
    val currentOnDeleteClick by rememberUpdatedState(onDeleteClick)
    val currentOnRevealDeleteChange by rememberUpdatedState(onRevealDeleteChange)

    val deleteRevealPx = with(density) { 88.dp.toPx() }
    val deleteSnapThresholdPx = with(density) { 40.dp.toPx() }
    val maxRightDragPx = with(density) { 108.dp.toPx() }
    val favoriteTriggerPx = with(density) { 54.dp.toPx() }
    val maxLeftDragPx = with(density) { 96.dp.toPx() }

    val offsetX = remember(track.id) { Animatable(0f) }
    var didHapticOnSwipeLeft by remember { mutableStateOf(false) }

    LaunchedEffect(isDeleteRevealed) {
        val target = if (isDeleteRevealed) deleteRevealPx else 0f
        if (offsetX.value != target) {
            offsetX.animateTo(
                targetValue = target,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
        }
    }

    val currentOffset = offsetX.value
    val isPastFavoriteThreshold = currentOffset <= -favoriteTriggerPx
    val favIconScale by animateFloatAsState(
        targetValue = if (isPastFavoriteThreshold) 1.24f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "SwipeFavScale",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp)),
    ) {
        // Background layer revealed behind the track card
        if (currentOffset > 1f) {
            // Swiping right -> reveals Delete/Remove button on the left
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(MaterialTheme.colorScheme.errorContainer),
                contentAlignment = Alignment.CenterStart,
            ) {
                Box(
                    modifier = Modifier
                        .width(88.dp)
                        .fillMaxHeight()
                        .clickable { currentOnDeleteClick() }
                        .testTag("track_delete_${track.id}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = deleteActionLabel,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = deleteActionLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
            }
        } else if (currentOffset < -1f) {
            // Swiping left -> Favorite action on the right
            val favContainerColor by animateColorAsState(
                targetValue = if (isPastFavoriteThreshold) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.primaryContainer
                },
                label = "SwipeFavContainer",
            )
            val favContentColor by animateColorAsState(
                targetValue = if (isPastFavoriteThreshold) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onPrimaryContainer
                },
                label = "SwipeFavContent",
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(favContainerColor),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Row(
                    modifier = Modifier.padding(end = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = if (track.favorite) {
                            stringResource(R.string.swipe_favorite_remove)
                        } else {
                            stringResource(R.string.swipe_favorite_add)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = favContentColor,
                    )
                    Icon(
                        imageVector = if (track.favorite) {
                            Icons.Outlined.FavoriteBorder
                        } else {
                            Icons.Default.Favorite
                        },
                        contentDescription = null,
                        tint = favContentColor,
                        modifier = Modifier
                            .size(22.dp)
                            .graphicsLayer {
                                scaleX = favIconScale
                                scaleY = favIconScale
                            },
                    )
                }
            }
        }

        // Foreground track item
        MinimalTrackListItem(
            index = index,
            track = track,
            isSelected = isSelected,
            isPlaying = isPlaying,
            onSingleClick = onSingleClick,
            onDoubleClick = onDoubleClick,
            modifier = Modifier
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .pointerInput(track.id) {
                    var syncOffset = 0f
                    detectHorizontalDragGestures(
                        onDragStart = {
                            syncOffset = offsetX.value
                            didHapticOnSwipeLeft = false
                        },
                        onDragEnd = {
                            val endOffset = syncOffset
                            scope.launch {
                                when {
                                    endOffset >= deleteSnapThresholdPx -> {
                                        currentOnRevealDeleteChange(true)
                                        offsetX.animateTo(
                                            targetValue = deleteRevealPx,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioNoBouncy,
                                                stiffness = Spring.StiffnessMediumLow,
                                            ),
                                        )
                                    }

                                    endOffset <= -favoriteTriggerPx -> {
                                        currentOnRevealDeleteChange(false)
                                        currentOnToggleFavorite()
                                        offsetX.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                                stiffness = Spring.StiffnessMedium,
                                            ),
                                        )
                                    }

                                    else -> {
                                        currentOnRevealDeleteChange(false)
                                        offsetX.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioNoBouncy,
                                                stiffness = Spring.StiffnessMedium,
                                            ),
                                        )
                                    }
                                }
                            }
                        },
                        onDragCancel = {
                            scope.launch {
                                currentOnRevealDeleteChange(false)
                                offsetX.animateTo(0f)
                            }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            syncOffset = (syncOffset + dragAmount).coerceIn(-maxLeftDragPx, maxRightDragPx)
                            if (syncOffset <= -favoriteTriggerPx && !didHapticOnSwipeLeft) {
                                didHapticOnSwipeLeft = true
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            } else if (syncOffset > -favoriteTriggerPx) {
                                didHapticOnSwipeLeft = false
                            }
                            val target = syncOffset
                            scope.launch {
                                offsetX.snapTo(target)
                            }
                        },
                    )
                },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MinimalTrackListItem(
    index: Int,
    track: Track,
    isSelected: Boolean,
    isPlaying: Boolean,
    onSingleClick: () -> Unit,
    onDoubleClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val backgroundColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.surfaceVariant
        } else {
            MaterialTheme.colorScheme.surface
        },
        label = "TrackBackgroundColor",
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(
                onClick = onSingleClick,
                onDoubleClick = onDoubleClick,
            )
            .testTag("track_item_${track.id}"),
        color = backgroundColor,
        shape = RoundedCornerShape(12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (isPlaying) {
                    AnimatedEqualizerBars(
                        isPlaying = true,
                        barColor = MaterialTheme.colorScheme.primary,
                        maxHeight = 16.dp,
                        barWidth = 3.dp,
                        spacing = 2.dp,
                    )
                } else {
                    Text(
                        text = index.toString(),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (isSelected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = if (isSelected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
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
                val marqueeModifier = if (isSelected || isPlaying) {
                    Modifier.basicMarquee(
                        iterations = Int.MAX_VALUE,
                        repeatDelayMillis = 1800,
                        initialDelayMillis = 800,
                        spacing = MarqueeSpacing(28.dp),
                        velocity = 36.dp,
                    )
                } else {
                    Modifier
                }

                Text(
                    text = track.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = if (isSelected || isPlaying) TextOverflow.Clip else TextOverflow.Ellipsis,
                    color = if (isSelected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface,
                    modifier = marqueeModifier,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = if (isSelected || isPlaying) TextOverflow.Clip else TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .then(
                                if (isSelected || isPlaying) {
                                    Modifier.basicMarquee(
                                        iterations = Int.MAX_VALUE,
                                        repeatDelayMillis = 1800,
                                        initialDelayMillis = 800,
                                        spacing = MarqueeSpacing(28.dp),
                                        velocity = 36.dp,
                                    )
                                } else {
                                    Modifier
                                },
                            ),
                    )
                    Text(
                        text = " • ${track.formattedDuration}",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (track.favorite) {
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Default.Favorite,
                    contentDescription = stringResource(R.string.favorites_header_title),
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Preview(name = "Playlist Detail Light", showBackground = true)
@Composable
fun PlaylistDetailScreenLightPreview() {
    SpotTheme(darkTheme = false) {
        PlaylistDetailScreen(
            playlist = Playlist("1", "Любимые треки", previewSampleTracks.size),
            tracksState = UiState.Success(previewSampleTracks),
            playerState = GlobalPlayerState(
                currentTrack = previewSampleTracks.first(),
                currentPositionMs = 85_000L,
                isPlaying = true,
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onTrackClick = {},
            onToggleFavorite = {},
            onDeleteTrack = {},
            onAddTracksClick = {},
            onRenamePlaylist = {},
            onDeletePlaylist = {},
            onPlayPauseToggle = {},
            onSkipPrevious = {},
            onSkipNext = {},
            onPlayerClick = {},
            onBackClick = {},
        )
    }
}

@Preview(name = "Playlist Detail Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
fun PlaylistDetailScreenDarkPreview() {
    SpotTheme(darkTheme = true) {
        PlaylistDetailScreen(
            playlist = Playlist("1", "Любимые треки", previewSampleTracks.size),
            tracksState = UiState.Success(previewSampleTracks),
            playerState = GlobalPlayerState(
                currentTrack = previewSampleTracks.first(),
                currentPositionMs = 85_000L,
                isPlaying = true,
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onTrackClick = {},
            onToggleFavorite = {},
            onDeleteTrack = {},
            onAddTracksClick = {},
            onRenamePlaylist = {},
            onDeletePlaylist = {},
            onPlayPauseToggle = {},
            onSkipPrevious = {},
            onSkipNext = {},
            onPlayerClick = {},
            onBackClick = {},
        )
    }
}
