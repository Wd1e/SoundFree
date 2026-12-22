package com.ktotogdeto.spot.ui.playlist

import android.content.res.Configuration
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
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
import com.ktotogdeto.spot.ui.home.MinimalMiniPlayerBar
import com.ktotogdeto.spot.ui.theme.SpotTheme
import java.util.Locale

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
    var trackPendingDeletion by remember { mutableStateOf<Track?>(null) }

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
                ExtendedFloatingActionButton(
                    onClick = onAddTracksClick,
                    icon = { Icon(imageVector = Icons.Default.Add, contentDescription = null) },
                    text = { Text(text = stringResource(R.string.playlist_add_tracks)) },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("playlist_add_tracks_fab"),
                )
            }
        },
        bottomBar = {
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
                                key = { _, track -> track.id },
                            ) { index, track ->
                                val isSelected = playerState.currentTrack?.id == track.id
                                val isPlayingCurrent = isSelected && playerState.isPlaying
                                MinimalTrackListItem(
                                    index = index + 1,
                                    track = track,
                                    isSelected = isSelected,
                                    isPlaying = isPlayingCurrent,
                                    showDeleteAction = !isFavorites,
                                    onClick = { onTrackClick(track) },
                                    onToggleFavorite = { onToggleFavorite(track) },
                                    onDeleteClick = { trackPendingDeletion = track },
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

    trackPendingDeletion?.let { targetTrack ->
        AlertDialog(
            onDismissRequest = { trackPendingDeletion = null },
            title = { Text(stringResource(R.string.dialog_delete_track_title)) },
            text = {
                Text(stringResource(R.string.dialog_delete_track_message, targetTrack.title))
            },
            confirmButton = {
                Button(
                    onClick = {
                        trackPendingDeletion = null
                        onDeleteTrack(targetTrack)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier.testTag("confirm_delete_track_button"),
                ) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { trackPendingDeletion = null }) {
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
                IconButton(
                    onClick = onRenameClick,
                    modifier = Modifier.testTag("playlist_rename_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = stringResource(R.string.playlist_rename_content_description),
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
                IconButton(
                    onClick = onDeleteClick,
                    modifier = Modifier.testTag("playlist_delete_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = stringResource(R.string.playlist_delete_content_description),
                        tint = MaterialTheme.colorScheme.error,
                    )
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
        val isFavorites = playlist.isFavoritesPlaylist
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(14.dp))
                .then(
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
            if (isFavorites) {
                Icon(
                    imageVector = Icons.Default.Favorite,
                    contentDescription = playlist.title,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(34.dp),
                )
            } else {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.size(36.dp),
                )
                if (!playlist.imageUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = playlist.imageUrl,
                        contentDescription = playlist.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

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
fun MinimalTrackListItem(
    index: Int,
    track: Track,
    isSelected: Boolean,
    isPlaying: Boolean,
    showDeleteAction: Boolean = true,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDeleteClick: () -> Unit,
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
            .clickable { onClick() }
            .testTag("track_item_${track.id}"),
        color = backgroundColor,
        shape = RoundedCornerShape(12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Equalizer else Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                } else {
                    Text(
                        text = index.toString(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium,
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
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (isSelected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${track.artist} • ${track.formattedDuration}",
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier.testTag("track_fav_${track.id}"),
            ) {
                Icon(
                    imageVector = if (track.favorite) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = if (track.favorite) {
                        stringResource(R.string.remove_favorite_content_description)
                    } else {
                        stringResource(R.string.add_favorite_content_description)
                    },
                    tint = if (track.favorite) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(20.dp),
                )
            }

            if (showDeleteAction) {
                IconButton(
                    onClick = onDeleteClick,
                    modifier = Modifier.testTag("track_delete_${track.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = stringResource(R.string.track_remove_from_playlist),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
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
