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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ktotogdeto.spot.model.GlobalPlayerState
import com.ktotogdeto.spot.model.Playlist
import com.ktotogdeto.spot.model.Track
import com.ktotogdeto.spot.model.getTracksForPlaylist
import com.ktotogdeto.spot.ui.home.MinimalMiniPlayerBar
import com.ktotogdeto.spot.ui.theme.SpotTheme
import java.util.Locale

/**
 * Состояние экрана просмотра плейлиста
 */
data class PlaylistDetailUiState(
    val playlist: Playlist,
    val tracks: List<Track> = getTracksForPlaylist(playlist.id),
    val currentTrack: Track? = null,
    val isPlaying: Boolean = false,
)

/**
 * Вспомогательная функция форматирования общей продолжительности треков
 */
fun formatTotalDuration(durationMs: Long): String {
    val totalSeconds = durationMs / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return when {
        hours > 0 -> String.format(Locale.US, "%d ч %d мин", hours, minutes)
        (minutes > 0) && (seconds > 0) -> String.format(Locale.US, "%d мин %d сек", minutes, seconds)
        minutes > 0 -> String.format(Locale.US, "%d мин", minutes)
        else -> String.format(Locale.US, "%d сек", seconds)
    }
}

/**
 * Экран плейлиста с треками (Stateful)
 */
@Composable
fun PlaylistDetailScreen(
    playlist: Playlist,
    playerState: GlobalPlayerState = GlobalPlayerState(),
    onTrackClick: (Track) -> Unit = {},
    onPlayPauseToggle: () -> Unit = {},
    onSkipPrevious: () -> Unit = {},
    onSkipNext: () -> Unit = {},
    onBackClick: () -> Unit = {},
    onPlayerClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val playlistTracks = remember(playlist.id) { getTracksForPlaylist(playlist.id) }

    PlaylistDetailContent(
        uiState = PlaylistDetailUiState(
            playlist = playlist,
            tracks = playlistTracks,
            currentTrack = playerState.currentTrack,
            isPlaying = playerState.isPlaying,
        ),
        onBackClick = onBackClick,
        onTrackClick = onTrackClick,
        onPlayPauseToggle = onPlayPauseToggle,
        onSkipPrevious = onSkipPrevious,
        onSkipNext = onSkipNext,
        onPlayerClick = onPlayerClick,
        modifier = modifier,
    )
}

/**
 * Чистый UI экрана плейлиста (Stateless)
 */
@Composable
fun PlaylistDetailContent(
    uiState: PlaylistDetailUiState,
    onBackClick: () -> Unit,
    onTrackClick: (Track) -> Unit,
    onPlayPauseToggle: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    modifier: Modifier = Modifier,
    onPlayerClick: () -> Unit = {},
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            PlaylistDetailHeader(onBackClick = onBackClick)
        },
        bottomBar = {
            uiState.currentTrack?.let { track ->
                MinimalMiniPlayerBar(
                    track = track,
                    isPlaying = uiState.isPlaying,
                    onPlayPauseClick = onPlayPauseToggle,
                    onSkipPreviousClick = onSkipPrevious,
                    onSkipNextClick = onSkipNext,
                    onPlayerClick = onPlayerClick,
                )
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Компактная шапка плейлиста
            item {
                PlaylistInfoSection(
                    playlist = uiState.playlist,
                    tracks = uiState.tracks,
                )
            }

            // Список треков с обложками
            itemsIndexed(
                items = uiState.tracks,
                key = { _, track -> track.id },
            ) { index, track ->
                val isSelected = uiState.currentTrack?.id == track.id
                val isPlayingCurrent = isSelected && uiState.isPlaying

                MinimalTrackListItem(
                    index = index + 1,
                    track = track,
                    isSelected = isSelected,
                    isPlaying = isPlayingCurrent,
                    onClick = { onTrackClick(track) },
                )
            }
        }
    }
}

/**
 * Верхняя панель с кнопкой "Назад"
 */
@Composable
fun PlaylistDetailHeader(
    onBackClick: () -> Unit,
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
            IconButton(onClick = onBackClick) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Назад",
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
            Text(
                text = "Плейлист",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}

/**
 * Компактный блок описания плейлиста: аватарка слева, название и детали справа
 */
@Composable
fun PlaylistInfoSection(
    playlist: Playlist,
    tracks: List<Track>,
    modifier: Modifier = Modifier,
) {
    val totalDurationMs = remember(tracks) { tracks.sumOf { it.durationMs } }
    val formattedTotalDuration = remember(totalDurationMs) { formatTotalDuration(totalDurationMs) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 12.dp, start = 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Аватарка / обложка плейлиста слева (компактная)
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Default.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(36.dp),
            )
        }

        Spacer(modifier = Modifier.width(16.dp))

        // Справа: Название крупным текстом + количество треков и их общая длительность
        Column(
            modifier = Modifier.weight(1f),
        ) {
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
                text = "${tracks.size} треков • $formattedTotalDuration",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Минималистичная строчка трека в плейлисте с обложкой
 */
@Composable
fun MinimalTrackListItem(
    index: Int,
    track: Track,
    isSelected: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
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
            .clickable { onClick() },
        color = backgroundColor,
        shape = RoundedCornerShape(12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Номер по порядку или иконка активного состояния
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

            // Обложка трека
            Box(
                modifier = Modifier
                    .size(42.dp)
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
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Название трека и исполнитель
            Column(
                modifier = Modifier.weight(1f),
            ) {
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
                    text = track.artist,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Время звучания
            Text(
                text = track.formattedDuration,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// =========================================================================
// ПРЕДПРОСМОТРЫ (COMPOSE PREVIEWS)
// =========================================================================

@Preview(
    name = "1. Экран плейлиста — Светлая тема",
    showBackground = true,
)
@Composable
fun PlaylistDetailScreenLightPreview() {
    SpotTheme(darkTheme = false) {
        PlaylistDetailContent(
            uiState = PlaylistDetailUiState(
                playlist = Playlist("1", "Любимые треки", 12),
            ),
            onBackClick = {},
            onTrackClick = {},
            onPlayPauseToggle = {},
            onSkipPrevious = {},
            onSkipNext = {},
        )
    }
}

@Preview(
    name = "2. Экран плейлиста — Тёмная тема",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
fun PlaylistDetailScreenDarkPreview() {
    SpotTheme(darkTheme = true) {
        PlaylistDetailContent(
            uiState = PlaylistDetailUiState(
                playlist = Playlist("1", "Любимые треки", 12),
            ),
            onBackClick = {},
            onTrackClick = {},
            onPlayPauseToggle = {},
            onSkipPrevious = {},
            onSkipNext = {},
        )
    }
}
