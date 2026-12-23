package com.ktotogdeto.spot.ui.track

import android.content.Intent
import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.ktotogdeto.spot.R
import com.ktotogdeto.spot.model.GlobalPlayerState
import com.ktotogdeto.spot.model.RepeatMode
import com.ktotogdeto.spot.model.Track
import com.ktotogdeto.spot.model.isFavoritesPlaylist
import com.ktotogdeto.spot.model.previewSampleTracks
import com.ktotogdeto.spot.ui.theme.SpotTheme
import java.util.Locale
import kotlin.math.roundToInt

data class TrackUiState(
    val track: Track = previewSampleTracks.first(),
    val playlistTitle: String = "Любимые треки",
    val progress: Float = 0f,
    val volume: Float = 1f,
    val isPlaying: Boolean = false,
    val isFavorite: Boolean = false,
    val isShuffle: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val isMenuVisible: Boolean = false,
    val showRemoveFromPlaylist: Boolean = true,
)

fun formatTime(timeMs: Long): String {
    val totalSeconds = (timeMs / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.US, "%d:%02d", minutes, seconds)
}

@Composable
fun TrackScreen(
    playerState: GlobalPlayerState,
    artistTracksProvider: (String) -> List<Track> = { emptyList() },
    onPlayPauseToggle: () -> Unit = {},
    onSkipPrevious: () -> Unit = {},
    onSkipNext: () -> Unit = {},
    onSeek: (Float) -> Unit = {},
    onVolumeChange: (Float) -> Unit = {},
    onFavoriteToggle: (Track) -> Unit = {},
    onRemoveFromPlaylist: (Track) -> Unit = {},
    onShuffleToggle: () -> Unit = {},
    onRepeatToggle: () -> Unit = {},
    onNavigateToPlaylist: () -> Unit = {},
    onArtistTrackClick: (Track) -> Unit = {},
    onBackClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val currentTrack = playerState.currentTrack
    if (currentTrack == null) {
        onBackClick()
        return
    }
    val playlistTitle = playerState.currentPlaylist?.title ?: stringResource(R.string.playlist_header_title)
    var isMenuVisible by remember { mutableStateOf(false) }
    var isArtistSheetVisible by remember { mutableStateOf(false) }

    val uiState = TrackUiState(
        track = currentTrack,
        playlistTitle = playlistTitle,
        progress = playerState.currentProgress,
        volume = playerState.volume,
        isPlaying = playerState.isPlaying,
        isFavorite = currentTrack.favorite,
        isShuffle = playerState.isShuffle,
        repeatMode = playerState.repeatMode,
        isMenuVisible = isMenuVisible,
        showRemoveFromPlaylist = playerState.currentPlaylist?.isFavoritesPlaylist != true,
    )

    val shareSubject = stringResource(R.string.share_track_chooser)
    val shareText = if (!currentTrack.externalUrl.isNullOrBlank()) {
        stringResource(
            R.string.share_track_with_url,
            currentTrack.title,
            currentTrack.artist,
            currentTrack.formattedDuration,
            currentTrack.externalUrl,
        )
    } else {
        stringResource(
            R.string.share_track_text,
            currentTrack.title,
            currentTrack.artist,
            currentTrack.formattedDuration,
        )
    }

    TrackContent(
        uiState = uiState,
        onBackClick = onBackClick,
        onMenuClick = { isMenuVisible = true },
        onDismissMenu = { isMenuVisible = false },
        onPlayPauseClick = onPlayPauseToggle,
        onSkipPreviousClick = onSkipPrevious,
        onSkipNextClick = onSkipNext,
        onSeek = onSeek,
        onVolumeChange = onVolumeChange,
        onFavoriteToggle = { onFavoriteToggle(currentTrack) },
        onShuffleToggle = onShuffleToggle,
        onRepeatToggle = onRepeatToggle,
        onNavigateToPlaylist = onNavigateToPlaylist,
        onShareTrack = {
            isMenuVisible = false
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, shareText)
            }
            context.startActivity(Intent.createChooser(sendIntent, shareSubject))
        },
        onOpenArtistTracks = {
            isMenuVisible = false
            isArtistSheetVisible = true
        },
        onRemoveFromPlaylist = {
            isMenuVisible = false
            onRemoveFromPlaylist(currentTrack)
        },
        modifier = modifier,
    )

    if (isArtistSheetVisible) {
        val artistTracks = remember(currentTrack.artist) { artistTracksProvider(currentTrack.artist) }
        ArtistTracksSheet(
            artistName = currentTrack.artist,
            tracks = artistTracks,
            currentTrackId = currentTrack.id,
            onTrackClick = { track ->
                isArtistSheetVisible = false
                onArtistTrackClick(track)
            },
            onDismiss = { isArtistSheetVisible = false },
        )
    }
}

@Composable
fun TrackContent(
    uiState: TrackUiState,
    onBackClick: () -> Unit,
    onMenuClick: () -> Unit,
    onDismissMenu: () -> Unit,
    onPlayPauseClick: () -> Unit,
    onSkipPreviousClick: () -> Unit,
    onSkipNextClick: () -> Unit,
    onSeek: (Float) -> Unit,
    onVolumeChange: (Float) -> Unit = {},
    onFavoriteToggle: () -> Unit,
    onShuffleToggle: () -> Unit,
    onRepeatToggle: () -> Unit,
    onNavigateToPlaylist: () -> Unit = onBackClick,
    onShareTrack: () -> Unit = {},
    onOpenArtistTracks: () -> Unit = {},
    onRemoveFromPlaylist: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var dragProgress by remember(uiState.track.id) { mutableStateOf<Float?>(null) }
    val displayedProgress = dragProgress ?: uiState.progress

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TrackHeader(
                playlistTitle = uiState.playlistTitle,
                onBackClick = onBackClick,
                onMenuClick = onMenuClick,
            )
        },
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentAlignment = Alignment.Center,
        ) {
            val isLandscapeOrWide = maxWidth > maxHeight && maxWidth >= 560.dp

            if (isLandscapeOrWide) {
                Row(
                    modifier = Modifier
                        .widthIn(max = 920.dp)
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(0.9f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center,
                    ) {
                        TrackArtwork(
                            imageUrl = uiState.track.imageUrl,
                            title = uiState.track.title,
                            modifier = Modifier.fillMaxHeight(0.85f),
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1.1f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.SpaceEvenly,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        TrackMetadataSection(
                            track = uiState.track,
                            isFavorite = uiState.isFavorite,
                            onFavoriteToggle = onFavoriteToggle,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        TrackProgressSection(
                            progress = displayedProgress,
                            durationMs = uiState.track.durationMs,
                            onProgressChange = { dragProgress = it },
                            onProgressChangeFinished = {
                                dragProgress?.let { onSeek(it) }
                                dragProgress = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )

                        TrackPlaybackControls(
                            isPlaying = uiState.isPlaying,
                            isShuffle = uiState.isShuffle,
                            repeatMode = uiState.repeatMode,
                            onPlayPauseClick = onPlayPauseClick,
                            onSkipPreviousClick = onSkipPreviousClick,
                            onSkipNextClick = onSkipNextClick,
                            onShuffleToggle = onShuffleToggle,
                            onRepeatToggle = onRepeatToggle,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .widthIn(max = 520.dp)
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Spacer(modifier = Modifier.height(8.dp))

                    TrackArtwork(
                        imageUrl = uiState.track.imageUrl,
                        title = uiState.track.title,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .padding(horizontal = 12.dp),
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    TrackMetadataSection(
                        track = uiState.track,
                        isFavorite = uiState.isFavorite,
                        onFavoriteToggle = onFavoriteToggle,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    TrackProgressSection(
                        progress = displayedProgress,
                        durationMs = uiState.track.durationMs,
                        onProgressChange = { dragProgress = it },
                        onProgressChangeFinished = {
                            dragProgress?.let { onSeek(it) }
                            dragProgress = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )

                    TrackPlaybackControls(
                        isPlaying = uiState.isPlaying,
                        isShuffle = uiState.isShuffle,
                        repeatMode = uiState.repeatMode,
                        onPlayPauseClick = onPlayPauseClick,
                        onSkipPreviousClick = onSkipPreviousClick,
                        onSkipNextClick = onSkipNextClick,
                        onShuffleToggle = onShuffleToggle,
                        onRepeatToggle = onRepeatToggle,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }
    }

    if (uiState.isMenuVisible) {
        TrackOptionsMenuSheet(
            track = uiState.track,
            isFavorite = uiState.isFavorite,
            volume = uiState.volume,
            onVolumeChange = onVolumeChange,
            onDismiss = onDismissMenu,
            onFavoriteToggle = {
                onFavoriteToggle()
                onDismissMenu()
            },
            onNavigateToPlaylist = {
                onDismissMenu()
                onNavigateToPlaylist()
            },
            onShareTrack = onShareTrack,
            onOpenArtistTracks = onOpenArtistTracks,
            showRemoveFromPlaylist = uiState.showRemoveFromPlaylist,
            onRemoveFromPlaylist = onRemoveFromPlaylist,
        )
    }
}

@Composable
fun TrackHeader(
    playlistTitle: String,
    onBackClick: () -> Unit,
    onMenuClick: () -> Unit,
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
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(
                onClick = onBackClick,
                modifier = Modifier.testTag("track_back_button"),
            ) {
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = stringResource(R.string.collapse_content_description),
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(30.dp),
                )
            }

            Text(
                text = playlistTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
                textAlign = TextAlign.Center,
            )

            IconButton(
                onClick = onMenuClick,
                modifier = Modifier.testTag("track_menu_button"),
            ) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = stringResource(R.string.track_menu_content_description),
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
        }
    }
}

@Composable
fun TrackArtwork(
    imageUrl: String?,
    title: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Default.MusicNote,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.size(96.dp),
        )
        if (!imageUrl.isNullOrBlank()) {
            AsyncImage(
                model = imageUrl,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
fun TrackMetadataSection(
    track: Track,
    isFavorite: Boolean,
    onFavoriteToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(modifier = Modifier.height(4.dp))
            val subtitle = buildString {
                append(track.artist)
                if (!track.albumName.isNullOrBlank()) {
                    append(" • ")
                    append(track.albumName)
                }
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        IconButton(
            onClick = onFavoriteToggle,
            modifier = Modifier.testTag("track_favorite_button"),
        ) {
            Icon(
                imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                contentDescription = if (isFavorite) {
                    stringResource(R.string.remove_favorite_content_description)
                } else {
                    stringResource(R.string.add_favorite_content_description)
                },
                tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(26.dp),
            )
        }
    }
}

@Composable
fun TrackProgressSection(
    progress: Float,
    durationMs: Long,
    onProgressChange: (Float) -> Unit,
    onProgressChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val clampedProgress = progress.coerceIn(0f, 1f)
    val currentPositionMs = (clampedProgress * durationMs).toLong()

    Column(modifier = modifier) {
        Slider(
            value = clampedProgress,
            onValueChange = onProgressChange,
            onValueChangeFinished = onProgressChangeFinished,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("track_seek_slider"),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = formatTime(currentPositionMs),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = formatTime(durationMs),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun TrackPlaybackControls(
    isPlaying: Boolean,
    isShuffle: Boolean,
    repeatMode: RepeatMode,
    onPlayPauseClick: () -> Unit,
    onSkipPreviousClick: () -> Unit,
    onSkipNextClick: () -> Unit,
    onShuffleToggle: () -> Unit,
    onRepeatToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onShuffleToggle,
            modifier = Modifier.testTag("track_shuffle_button"),
        ) {
            Icon(
                imageVector = Icons.Default.Shuffle,
                contentDescription = stringResource(R.string.shuffle_content_description),
                tint = if (isShuffle) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                },
                modifier = Modifier.size(22.dp),
            )
        }

        IconButton(
            onClick = onSkipPreviousClick,
            modifier = Modifier.testTag("track_prev_button"),
        ) {
            Icon(
                imageVector = Icons.Default.SkipPrevious,
                contentDescription = stringResource(R.string.previous_content_description),
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(34.dp),
            )
        }

        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(68.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
                .clickable { onPlayPauseClick() }
                .testTag("track_play_pause_button"),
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
                modifier = Modifier.size(36.dp),
            )
        }

        IconButton(
            onClick = onSkipNextClick,
            modifier = Modifier.testTag("track_next_button"),
        ) {
            Icon(
                imageVector = Icons.Default.SkipNext,
                contentDescription = stringResource(R.string.next_content_description),
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(34.dp),
            )
        }

        IconButton(
            onClick = onRepeatToggle,
            modifier = Modifier.testTag("track_repeat_button"),
        ) {
            Icon(
                imageVector = if (repeatMode == RepeatMode.ONE) {
                    Icons.Default.RepeatOne
                } else {
                    Icons.Default.Repeat
                },
                contentDescription = stringResource(R.string.repeat_content_description),
                tint = if (repeatMode != RepeatMode.OFF) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                },
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackOptionsMenuSheet(
    track: Track,
    isFavorite: Boolean,
    volume: Float = 1f,
    showRemoveFromPlaylist: Boolean = true,
    modifier: Modifier = Modifier,
    onVolumeChange: (Float) -> Unit = {},
    onDismiss: () -> Unit = {},
    onFavoriteToggle: () -> Unit = {},
    onNavigateToPlaylist: () -> Unit = {},
    onShareTrack: () -> Unit = {},
    onOpenArtistTracks: () -> Unit = {},
    onRemoveFromPlaylist: () -> Unit = {},
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var lastNonZeroVolume by remember { mutableStateOf(volume.takeIf { it > 0.01f } ?: 0.7f) }
    if (volume > 0.01f) {
        lastNonZeroVolume = volume
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.MusicNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp),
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

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 4.dp, end = 14.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val isMuted = volume <= 0.01f
                    IconButton(
                        onClick = {
                            if (isMuted) {
                                onVolumeChange(lastNonZeroVolume)
                            } else {
                                onVolumeChange(0f)
                            }
                        },
                        modifier = Modifier.testTag("track_volume_mute_button"),
                    ) {
                        Icon(
                            imageVector = when {
                                isMuted -> Icons.AutoMirrored.Filled.VolumeOff
                                volume < 0.45f -> Icons.AutoMirrored.Filled.VolumeDown
                                else -> Icons.AutoMirrored.Filled.VolumeUp
                            },
                            contentDescription = if (isMuted) {
                                stringResource(R.string.track_volume_unmute)
                            } else {
                                stringResource(R.string.track_volume_mute)
                            },
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.track_volume_label),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "${(volume.coerceIn(0f, 1f) * 100f).roundToInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Slider(
                            value = volume.coerceIn(0f, 1f),
                            onValueChange = onVolumeChange,
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                                inactiveTrackColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f),
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("track_volume_slider"),
                        )
                    }
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
            )

            TrackMenuItem(
                icon = if (isFavorite) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                title = if (isFavorite) {
                    stringResource(R.string.menu_remove_favorite)
                } else {
                    stringResource(R.string.menu_add_favorite)
                },
                onClick = onFavoriteToggle,
            )

            TrackMenuItem(
                icon = Icons.AutoMirrored.Filled.PlaylistAdd,
                title = stringResource(R.string.menu_go_to_playlist),
                onClick = onNavigateToPlaylist,
            )

            TrackMenuItem(
                icon = Icons.Default.Share,
                title = stringResource(R.string.menu_share_track),
                onClick = onShareTrack,
            )

            TrackMenuItem(
                icon = Icons.Default.Person,
                title = stringResource(R.string.menu_go_to_artist),
                onClick = onOpenArtistTracks,
            )

            if (showRemoveFromPlaylist) {
                TrackMenuItem(
                    icon = Icons.Default.DeleteOutline,
                    title = stringResource(R.string.track_remove_from_playlist),
                    onClick = onRemoveFromPlaylist,
                    isDestructive = true,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArtistTracksSheet(
    artistName: String,
    tracks: List<Track>,
    currentTrackId: String,
    onTrackClick: (Track) -> Unit,
    onDismiss: () -> Unit,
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
            Text(
                text = stringResource(R.string.artist_tracks_title, artistName),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(modifier = Modifier.height(12.dp))

            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(
                    items = tracks,
                    key = { it.id },
                ) { track ->
                    val isSelected = track.id == currentTrackId
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onTrackClick(track) },
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.surfaceVariant
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Default.MusicNote,
                                contentDescription = null,
                                tint = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = track.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = track.formattedDuration,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TrackMenuItem(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
    isDestructive: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val contentColor = if (isDestructive) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() },
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.width(16.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = contentColor,
            )
        }
    }
}

@Preview(name = "Track Player Light", showBackground = true)
@Composable
fun TrackScreenLightPreview() {
    SpotTheme(darkTheme = false) {
        TrackContent(
            uiState = TrackUiState(progress = 0.42f, isPlaying = true),
            onBackClick = {},
            onMenuClick = {},
            onDismissMenu = {},
            onPlayPauseClick = {},
            onSkipPreviousClick = {},
            onSkipNextClick = {},
            onSeek = {},
            onFavoriteToggle = {},
            onShuffleToggle = {},
            onRepeatToggle = {},
        )
    }
}

@Preview(name = "Track Player Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
fun TrackScreenDarkPreview() {
    SpotTheme(darkTheme = true) {
        TrackContent(
            uiState = TrackUiState(progress = 0.42f, isPlaying = true),
            onBackClick = {},
            onMenuClick = {},
            onDismissMenu = {},
            onPlayPauseClick = {},
            onSkipPreviousClick = {},
            onSkipNextClick = {},
            onSeek = {},
            onFavoriteToggle = {},
            onShuffleToggle = {},
            onRepeatToggle = {},
        )
    }
}
