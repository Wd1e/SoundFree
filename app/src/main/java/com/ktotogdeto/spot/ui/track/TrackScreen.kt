package com.ktotogdeto.spot.ui.track

import android.content.Intent
import android.content.res.Configuration
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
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
import com.ktotogdeto.spot.model.RepeatMode
import com.ktotogdeto.spot.model.Track
import com.ktotogdeto.spot.model.isFavoritesPlaylist
import com.ktotogdeto.spot.model.previewSampleTracks
import com.ktotogdeto.spot.ui.components.AnimatedEqualizerBars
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
    LaunchedEffect(currentTrack == null) {
        if (currentTrack == null) {
            onBackClick()
        }
    }
    if (currentTrack == null) {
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
            runCatching {
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, shareText)
                }
                context.startActivity(Intent.createChooser(sendIntent, shareSubject))
            }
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
                isPlaying = uiState.isPlaying,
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
                            trackId = uiState.track.id,
                            imageUrl = uiState.track.imageUrl,
                            title = uiState.track.title,
                            isPlaying = uiState.isPlaying,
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

                        TrackVolumeBar(
                            volume = uiState.volume,
                            onVolumeChange = onVolumeChange,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .widthIn(max = 520.dp)
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Spacer(modifier = Modifier.height(4.dp))

                    TrackArtwork(
                        trackId = uiState.track.id,
                        imageUrl = uiState.track.imageUrl,
                        title = uiState.track.title,
                        isPlaying = uiState.isPlaying,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .padding(horizontal = 12.dp),
                    )

                    Spacer(modifier = Modifier.height(14.dp))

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

                    TrackVolumeBar(
                        volume = uiState.volume,
                        onVolumeChange = onVolumeChange,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Spacer(modifier = Modifier.height(6.dp))
                }
            }
        }
    }

    if (uiState.isMenuVisible) {
        TrackOptionsMenuSheet(
            track = uiState.track,
            isFavorite = uiState.isFavorite,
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
    isPlaying: Boolean,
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

            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isPlaying) {
                    AnimatedEqualizerBars(
                        isPlaying = true,
                        maxHeight = 14.dp,
                        barWidth = 2.5.dp,
                        spacing = 2.dp,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = playlistTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
            }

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
    trackId: String,
    imageUrl: String?,
    title: String,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    val artworkScale by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0.91f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "ArtworkScale",
    )
    val artworkShadow by animateDpAsState(
        targetValue = if (isPlaying) 18.dp else 4.dp,
        animationSpec = tween(durationMillis = 320),
        label = "ArtworkShadow",
    )

    AnimatedContent(
        targetState = trackId to imageUrl,
        transitionSpec = {
            (fadeIn(tween(240)) + scaleIn(initialScale = 0.94f, animationSpec = tween(240)))
                .togetherWith(fadeOut(tween(180)) + scaleOut(targetScale = 0.96f, animationSpec = tween(180)))
        },
        label = "ArtworkTrackChange",
        modifier = modifier,
    ) { (_, url) ->
        Box(
            modifier = Modifier
                .aspectRatio(1f)
                .graphicsLayer {
                    scaleX = artworkScale
                    scaleY = artworkScale
                }
                .shadow(
                    elevation = artworkShadow,
                    shape = RoundedCornerShape(24.dp),
                    clip = false,
                )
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
            if (!url.isNullOrBlank()) {
                AsyncImage(
                    model = url,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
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
        AnimatedContent(
            targetState = track,
            contentKey = { it.id to it.title },
            transitionSpec = {
                fadeIn(tween(220)).togetherWith(fadeOut(tween(160)))
            },
            label = "TrackTitleTransition",
            modifier = Modifier.weight(1f),
        ) { animatedTrack ->
            Column {
                Text(
                    text = animatedTrack.title,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.basicMarquee(
                        iterations = Int.MAX_VALUE,
                        repeatDelayMillis = 1800,
                        initialDelayMillis = 800,
                        spacing = MarqueeSpacing(28.dp),
                        velocity = 36.dp,
                    ),
                )
                Spacer(modifier = Modifier.height(4.dp))
                val subtitle = buildString {
                    append(animatedTrack.artist)
                    if (!animatedTrack.albumName.isNullOrBlank()) {
                        append(" • ")
                        append(animatedTrack.albumName)
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyLarge,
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

        val heartScale by animateFloatAsState(
            targetValue = if (isFavorite) 1.12f else 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium,
            ),
            label = "FavoriteHeartScale",
        )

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
                modifier = Modifier
                    .size(26.dp)
                    .graphicsLayer {
                        scaleX = heartScale
                        scaleY = heartScale
                    },
            )
        }
    }
}

@Composable
fun SpotSleekSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit = {},
    modifier: Modifier = Modifier,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    inactiveColor: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f),
    thumbColor: Color = MaterialTheme.colorScheme.primary,
    showThumbAlways: Boolean = true,
) {
    val clampedValue = value.coerceIn(0f, 1f)
    var isDragging by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnValueChangeFinished by rememberUpdatedState(onValueChangeFinished)

    val trackHeight by animateDpAsState(
        targetValue = if (isDragging) 6.dp else 4.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "SleekSliderTrackHeight",
    )
    val thumbRadius by animateDpAsState(
        targetValue = when {
            isDragging -> 8.dp
            showThumbAlways -> 5.5.dp
            else -> 0.dp
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "SleekSliderThumbRadius",
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp),
        contentAlignment = Alignment.Center,
    ) {
        val widthPx = with(density) { maxWidth.toPx().coerceAtLeast(1f) }
        val thumbPadPx = with(density) { 8.dp.toPx() }
        val usableWidthPx = (widthPx - thumbPadPx * 2f).coerceAtLeast(1f)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(usableWidthPx) {
                    detectTapGestures { offset ->
                        val next = ((offset.x - thumbPadPx) / usableWidthPx).coerceIn(0f, 1f)
                        currentOnValueChange(next)
                        currentOnValueChangeFinished()
                    }
                }
                .pointerInput(usableWidthPx) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            val next = ((offset.x - thumbPadPx) / usableWidthPx).coerceIn(0f, 1f)
                            currentOnValueChange(next)
                        },
                        onDragEnd = {
                            isDragging = false
                            currentOnValueChangeFinished()
                        },
                        onDragCancel = {
                            isDragging = false
                            currentOnValueChangeFinished()
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val next = ((change.position.x - thumbPadPx) / usableWidthPx).coerceIn(0f, 1f)
                            currentOnValueChange(next)
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val trackHeightPx = trackHeight.toPx()
                val centerY = size.height / 2f
                val startX = thumbPadPx
                val endX = (size.width - thumbPadPx).coerceAtLeast(startX + 1f)
                val trackWidth = endX - startX
                val cornerRadius = CornerRadius(trackHeightPx / 2f, trackHeightPx / 2f)

                drawRoundRect(
                    color = inactiveColor,
                    topLeft = Offset(startX, centerY - trackHeightPx / 2f),
                    size = Size(trackWidth, trackHeightPx),
                    cornerRadius = cornerRadius,
                )

                val activeWidth = (trackWidth * clampedValue).coerceIn(0f, trackWidth)
                if (activeWidth > 0f) {
                    drawRoundRect(
                        color = activeColor,
                        topLeft = Offset(startX, centerY - trackHeightPx / 2f),
                        size = Size(activeWidth, trackHeightPx),
                        cornerRadius = cornerRadius,
                    )
                }

                val thumbX = startX + activeWidth
                val radiusPx = thumbRadius.toPx()
                if (radiusPx > 0.5f) {
                    if (isDragging) {
                        drawCircle(
                            color = thumbColor.copy(alpha = 0.20f),
                            radius = radiusPx * 1.75f,
                            center = Offset(thumbX, centerY),
                        )
                    }
                    drawCircle(
                        color = thumbColor,
                        radius = radiusPx,
                        center = Offset(thumbX, centerY),
                    )
                }
            }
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
        SpotSleekSlider(
            value = clampedProgress,
            onValueChange = onProgressChange,
            onValueChangeFinished = onProgressChangeFinished,
            showThumbAlways = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("track_seek_slider"),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = formatTime(currentPositionMs),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFeatureSettings = "tnum",
                    fontSize = 12.sp,
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = formatTime(durationMs),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFeatureSettings = "tnum",
                    fontSize = 12.sp,
                ),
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

        val playButtonScale by animateFloatAsState(
            targetValue = if (isPlaying) 1.04f else 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium,
            ),
            label = "PlayButtonScale",
        )

        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(68.dp)
                .graphicsLayer {
                    scaleX = playButtonScale
                    scaleY = playButtonScale
                }
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
                .clickable { onPlayPauseClick() }
                .testTag("track_play_pause_button"),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState = isPlaying,
                transitionSpec = {
                    (scaleIn(initialScale = 0.72f, animationSpec = tween(160)) + fadeIn(tween(160)))
                        .togetherWith(scaleOut(targetScale = 0.72f, animationSpec = tween(120)) + fadeOut(tween(120)))
                },
                label = "PlayPauseIcon",
            ) { playing ->
                Icon(
                    imageVector = if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (playing) {
                        stringResource(R.string.pause_content_description)
                    } else {
                        stringResource(R.string.play_content_description)
                    },
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(36.dp),
                )
            }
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

@Composable
fun TrackVolumeBar(
    volume: Float,
    onVolumeChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    var lastNonZeroVolume by remember { mutableFloatStateOf(volume.takeIf { it > 0.01f } ?: 0.7f) }
    if (volume > 0.01f) {
        lastNonZeroVolume = volume
    }
    val clamped = volume.coerceIn(0f, 1f)
    val isMuted = clamped <= 0.01f

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        shape = RoundedCornerShape(20.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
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
                        clamped < 0.45f -> Icons.AutoMirrored.Filled.VolumeDown
                        else -> Icons.AutoMirrored.Filled.VolumeUp
                    },
                    contentDescription = if (isMuted) {
                        stringResource(R.string.track_volume_unmute)
                    } else {
                        stringResource(R.string.track_volume_mute)
                    },
                    tint = if (isMuted) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.size(20.dp),
                )
            }

            SpotSleekSlider(
                value = clamped,
                onValueChange = onVolumeChange,
                showThumbAlways = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("track_volume_slider"),
            )

            Text(
                text = "${(clamped * 100f).roundToInt()}%",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFeatureSettings = "tnum",
                    fontSize = 12.sp,
                ),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier
                    .width(42.dp)
                    .padding(end = 10.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackOptionsMenuSheet(
    track: Track,
    isFavorite: Boolean,
    showRemoveFromPlaylist: Boolean = true,
    modifier: Modifier = Modifier,
    onDismiss: () -> Unit = {},
    onFavoriteToggle: () -> Unit = {},
    onNavigateToPlaylist: () -> Unit = {},
    onShareTrack: () -> Unit = {},
    onOpenArtistTracks: () -> Unit = {},
    onRemoveFromPlaylist: () -> Unit = {},
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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
                    key = { "${it.playlistId}:${it.id}" },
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
