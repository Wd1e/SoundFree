package com.ktotogdeto.spot.ui.track

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ktotogdeto.spot.model.GlobalPlayerState
import com.ktotogdeto.spot.model.Track
import com.ktotogdeto.spot.model.samplePlaylistTracks
import com.ktotogdeto.spot.ui.theme.SpotTheme
import java.util.Locale

/**
 * Состояние экрана проигрывателя трека
 */
data class TrackUiState(
    val track: Track = samplePlaylistTracks.first(),
    val playlistTitle: String = "Любимые треки",
    val isPlaying: Boolean = true,
    val isFavorite: Boolean = false,
    val isShuffle: Boolean = false,
    val isRepeat: Boolean = false,
    val isMenuVisible: Boolean = false,
)

/**
 * Вспомогательная функция форматирования времени в миллисекундах (мм:сс)
 */
fun formatTime(timeMs: Long): String {
    val totalSeconds = (timeMs / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format(Locale.US, "%d:%02d", minutes, seconds)
}

/**
 * Экран плеера текущего трека (Stateful)
 */
@Composable
fun TrackScreen(
    modifier: Modifier = Modifier,
    playerState: GlobalPlayerState = GlobalPlayerState(),
    onPlayPauseToggle: () -> Unit = {},
    onSkipPrevious: () -> Unit = {},
    onSkipNext: () -> Unit = {},
    onBackClick: () -> Unit = {},
) {
    val currentTrack = playerState.currentTrack ?: samplePlaylistTracks.first()
    val playlistTitle = playerState.currentPlaylist?.title ?: "Плейлист"
    var isFavorite by remember(currentTrack.id) { mutableStateOf(currentTrack.isFavorite) }
    var isShuffle by remember { mutableStateOf(value = false) }
    var isRepeat by remember { mutableStateOf(value = false) }
    var isMenuVisible by remember { mutableStateOf(value = false) }

    val uiState = TrackUiState(
        track = currentTrack,
        playlistTitle = playlistTitle,
        isPlaying = playerState.isPlaying,
        isFavorite = isFavorite,
        isShuffle = isShuffle,
        isRepeat = isRepeat,
        isMenuVisible = isMenuVisible,
    )

    TrackContent(
        uiState = uiState,
        onBackClick = onBackClick,
        onMenuClick = { isMenuVisible = true },
        onDismissMenu = { isMenuVisible = false },
        onPlayPauseClick = onPlayPauseToggle,
        onSkipPreviousClick = onSkipPrevious,
        onSkipNextClick = onSkipNext,
        onFavoriteToggle = { isFavorite = !isFavorite },
        onShuffleToggle = { isShuffle = !isShuffle },
        onRepeatToggle = { isRepeat = !isRepeat },
        modifier = modifier,
    )
}

/**
 * Чистый UI экрана трека (Stateless)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackContent(
    uiState: TrackUiState,
    onBackClick: () -> Unit,
    onMenuClick: () -> Unit,
    onDismissMenu: () -> Unit,
    onPlayPauseClick: () -> Unit,
    onSkipPreviousClick: () -> Unit,
    onSkipNextClick: () -> Unit,
    onFavoriteToggle: () -> Unit,
    onShuffleToggle: () -> Unit,
    onRepeatToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var sliderPosition by remember(uiState.track.id, uiState.track.currentPositionMs) {
        mutableFloatStateOf(uiState.track.progress)
    }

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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            // 1. Минималистичная обложка трека
            TrackArtwork(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
            )

            Spacer(modifier = Modifier.height(16.dp))

            // 2. Информация о треке и кнопка «Избранное»
            TrackMetadataSection(
                track = uiState.track,
                isFavorite = uiState.isFavorite,
                onFavoriteToggle = onFavoriteToggle,
                modifier = Modifier.fillMaxWidth(),
            )

            // 3. Интерактивный слайдер времени трека
            TrackProgressSection(
                progress = sliderPosition,
                durationMs = uiState.track.durationMs,
                onProgressChange = { sliderPosition = it },
                modifier = Modifier.fillMaxWidth(),
            )

            // 4. Панель управления воспроизведением
            TrackPlaybackControls(
                isPlaying = uiState.isPlaying,
                isShuffle = uiState.isShuffle,
                isRepeat = uiState.isRepeat,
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

    // Минималистичное контекстное меню трека (ModalBottomSheet)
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
                onBackClick()
            },
        )
    }
}

/**
 * Минималистичная шапка экрана трека
 */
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
            IconButton(onClick = onBackClick) {
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = "Свернуть",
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

            IconButton(onClick = onMenuClick) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = "Меню трека",
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
        }
    }
}

/**
 * Серый квадрат обложки в минималистичном стиле приложения
 */
@Composable
fun TrackArtwork(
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
    }
}

/**
 * Заголовок трека, исполнитель и кнопка "Избранное"
 */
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
        Column(
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        IconButton(onClick = onFavoriteToggle) {
            Icon(
                imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                contentDescription = if (isFavorite) "Убрать из избранного" else "В избранное",
                tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(26.dp),
            )
        }
    }
}

/**
 * Слайдер воспроизведения и метки времени
 */
@Composable
fun TrackProgressSection(
    progress: Float,
    durationMs: Long,
    onProgressChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentPositionMs = (progress * durationMs).toLong()

    Column(modifier = modifier) {
        Slider(
            value = progress,
            onValueChange = onProgressChange,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
            ),
            modifier = Modifier.fillMaxWidth(),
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

/**
 * Кнопки управления воспроизведением (Перемешать, Назад, Плей/Пауза, Вперед, Повтор)
 */
@Composable
fun TrackPlaybackControls(
    isPlaying: Boolean,
    isShuffle: Boolean,
    isRepeat: Boolean,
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
        IconButton(onClick = onShuffleToggle) {
            Icon(
                imageVector = Icons.Default.Shuffle,
                contentDescription = "Перемешать",
                tint = if (isShuffle) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.size(22.dp),
            )
        }

        IconButton(onClick = onSkipPreviousClick) {
            Icon(
                imageVector = Icons.Default.SkipPrevious,
                contentDescription = "Предыдущий",
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(34.dp),
            )
        }

        // Крупная главная кнопка Play / Pause
        Box(
            modifier = Modifier
                .size(68.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
                .clickable { onPlayPauseClick() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = if (isPlaying) "Пауза" else "Воспроизвести",
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(36.dp),
            )
        }

        IconButton(onClick = onSkipNextClick) {
            Icon(
                imageVector = Icons.Default.SkipNext,
                contentDescription = "Следующий",
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(34.dp),
            )
        }

        IconButton(onClick = onRepeatToggle) {
            Icon(
                imageVector = Icons.Default.Repeat,
                contentDescription = "Повтор",
                tint = if (isRepeat) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/**
 * Минималистичное меню трека (Bottom Sheet)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackOptionsMenuSheet(
    track: Track,
    isFavorite: Boolean,
    modifier: Modifier = Modifier,
    onDismiss: () -> Unit = {},
    onFavoriteToggle: () -> Unit = {},
    onNavigateToPlaylist: () -> Unit = {},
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
            // Мини-шапка трека в меню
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

            Spacer(modifier = Modifier.height(12.dp))

            // Минималистичный список опций
            TrackMenuItem(
                icon = if (isFavorite) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                title = if (isFavorite) "Удалить из любимых" else "Добавить в любимые",
                onClick = onFavoriteToggle,
            )

            TrackMenuItem(
                icon = Icons.AutoMirrored.Filled.PlaylistAdd,
                title = "Перейти к плейлисту",
                onClick = onNavigateToPlaylist,
            )

            TrackMenuItem(
                icon = Icons.Default.Share,
                title = "Поделиться треком",
                onClick = onDismiss,
            )

            TrackMenuItem(
                icon = Icons.Default.Person,
                title = "Перейти к артисту",
                onClick = onDismiss,
            )
        }
    }
}

/**
 * Минималистичный элемент меню
 */
@Composable
fun TrackMenuItem(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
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
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.width(16.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

// =========================================================================
// ПРЕДПРОСМОТРЫ (COMPOSE PREVIEWS)
// =========================================================================

@Preview(
    name = "1. Экран трека — Светлая тема",
    showBackground = true,
)
@Composable
fun TrackScreenLightPreview() {
    SpotTheme(darkTheme = false) {
        TrackContent(
            uiState = TrackUiState(),
            onBackClick = {},
            onMenuClick = {},
            onDismissMenu = {},
            onPlayPauseClick = {},
            onSkipPreviousClick = {},
            onSkipNextClick = {},
            onFavoriteToggle = {},
            onShuffleToggle = {},
            onRepeatToggle = {},
        )
    }
}

@Preview(
    name = "2. Экран трека — Тёмная тема",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
fun TrackScreenDarkPreview() {
    SpotTheme(darkTheme = true) {
        TrackContent(
            uiState = TrackUiState(),
            onBackClick = {},
            onMenuClick = {},
            onDismissMenu = {},
            onPlayPauseClick = {},
            onSkipPreviousClick = {},
            onSkipNextClick = {},
            onFavoriteToggle = {},
            onShuffleToggle = {},
            onRepeatToggle = {},
        )
    }
}

@Preview(
    name = "3. Меню трека — Тёмная тема",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
fun TrackMenuDarkPreview() {
    SpotTheme(darkTheme = true) {
        TrackOptionsMenuSheet(
            track = samplePlaylistTracks.first(),
            isFavorite = true,
            onDismiss = {},
            onFavoriteToggle = {},
        )
    }
}
