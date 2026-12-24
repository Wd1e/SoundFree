package com.ktotogdeto.spot

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.FirebaseFirestoreException
import com.ktotogdeto.spot.data.audio.ArchiveAudioResolver
import com.ktotogdeto.spot.data.audio.MusifyAudioResolver
import com.ktotogdeto.spot.data.audio.PipedAudioResolverRepository
import com.ktotogdeto.spot.data.audio.SoundCloudAudioResolver
import com.ktotogdeto.spot.data.firestore.LibraryRepository
import com.ktotogdeto.spot.data.itunes.ItunesRepository
import com.ktotogdeto.spot.model.CatalogTrackSearchResult
import com.ktotogdeto.spot.model.FAVORITES_PLAYLIST_ID
import com.ktotogdeto.spot.model.GlobalPlayerState
import com.ktotogdeto.spot.model.Playlist
import com.ktotogdeto.spot.model.RepeatMode
import com.ktotogdeto.spot.model.Track
import com.ktotogdeto.spot.model.UiState
import com.ktotogdeto.spot.model.findTracksByArtist
import com.ktotogdeto.spot.model.isFavoritesPlaylist
import com.ktotogdeto.spot.player.SpotAudioPlayerManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random

sealed interface SearchUiState {
    data object Idle : SearchUiState
    data object Loading : SearchUiState
    data class Success(val results: List<CatalogTrackSearchResult>, val query: String) : SearchUiState
    data class Error(val message: String) : SearchUiState
}

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class SpotViewModel(
    private val libraryRepository: LibraryRepository,
    private val itunesRepository: ItunesRepository,
    private val currentUserId: String,
    applicationContext: Context? = null,
    private val pipedAudioResolverRepository: PipedAudioResolverRepository = PipedAudioResolverRepository(),
    private val soundCloudAudioResolver: SoundCloudAudioResolver = SoundCloudAudioResolver(),
    private val musifyAudioResolver: MusifyAudioResolver = MusifyAudioResolver(),
    private val archiveAudioResolver: ArchiveAudioResolver = ArchiveAudioResolver(),
) : ViewModel() {

    private val _playlistCoverUrls = MutableStateFlow<Map<String, List<String>>>(emptyMap())

    private val rawPlaylistsState: StateFlow<UiState<List<Playlist>>> =
        libraryRepository.observePlaylists(currentUserId)
            .map<List<Playlist>, UiState<List<Playlist>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                emit(UiState.Error(rootError.message ?: "Не удалось загрузить плейлисты"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading,
            )

    val playlistsState: StateFlow<UiState<List<Playlist>>> =
        combine(rawPlaylistsState, _playlistCoverUrls) { state, coversMap ->
            when (state) {
                is UiState.Success -> UiState.Success(
                    state.data.map { playlist ->
                        if (coversMap.containsKey(playlist.id)) {
                            val resolvedCovers = coversMap[playlist.id].orEmpty().take(4)
                            playlist.copy(
                                imageUrl = resolvedCovers.firstOrNull(),
                                coverUrls = resolvedCovers,
                            )
                        } else {
                            val fallbackCovers = listOfNotNull(playlist.imageUrl?.takeIf { it.isNotBlank() })
                            playlist.copy(coverUrls = fallbackCovers)
                        }
                    },
                )
                else -> state
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading,
        )

    private val _selectedPlaylistId = MutableStateFlow<String?>(null)

    val likedTracksState: StateFlow<UiState<List<Track>>> =
        rawPlaylistsState
            .flatMapLatest { state ->
                when (state) {
                    is UiState.Loading -> flowOf(UiState.Loading)
                    is UiState.Error -> flowOf(UiState.Error(state.message))
                    is UiState.Success -> {
                        val playlists = state.data
                        if (playlists.isEmpty()) {
                            syncPlayerWithFavoritesTracks(emptyList())
                            flowOf(UiState.Success(emptyList()))
                        } else {
                            val perPlaylistFlows = playlists.map { playlist ->
                                libraryRepository.observePlaylistTracks(currentUserId, playlist.id)
                                    .map { tracks ->
                                        loadedTracksCache[playlist.id] = tracks
                                        _sourceTrackIdsByPlaylist.update { current ->
                                            current + (playlist.id to tracks.mapNotNull { it.sourceTrackId }.toSet())
                                        }
                                        updatePlaylistCoverUrls(playlist.id, tracks)
                                        tracks.filter { it.favorite }
                                    }
                            }
                            combine<List<Track>, UiState<List<Track>>>(perPlaylistFlows) { likedLists ->
                                val combined = likedLists
                                    .asIterable()
                                    .flatten()
                                    .distinctBy { it.favoriteDedupKey() }
                                syncPlayerWithFavoritesTracks(combined)
                                UiState.Success(combined)
                            }
                        }
                    }
                }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                emit(UiState.Error(rootError.message ?: "Не удалось загрузить любимые треки"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading,
            )

    val selectedPlaylistTracksState: StateFlow<UiState<List<Track>>> =
        _selectedPlaylistId
            .flatMapLatest { playlistId ->
                when {
                    playlistId.isNullOrBlank() -> flowOf(UiState.Success(emptyList()))
                    playlistId == FAVORITES_PLAYLIST_ID -> likedTracksState
                    else -> {
                        libraryRepository.observePlaylistTracks(currentUserId, playlistId)
                            .map<List<Track>, UiState<List<Track>>> { tracks ->
                                loadedTracksCache[playlistId] = tracks
                                _sourceTrackIdsByPlaylist.update { current ->
                                    current + (playlistId to tracks.mapNotNull { it.sourceTrackId }.toSet())
                                }
                                updatePlaylistCoverUrls(playlistId, tracks)
                                syncPlayerWithPlaylistTracks(playlistId, tracks)
                                UiState.Success(tracks)
                            }
                            .catch { error ->
                                val firestoreError = generateSequence(error) { it.cause }
                                    .filterIsInstance<FirebaseFirestoreException>()
                                    .firstOrNull()
                                if (firestoreError == null && error is CancellationException) throw error
                                val rootError = firestoreError ?: error
                                emit(UiState.Error(rootError.message ?: "Не удалось загрузить треки"))
                            }
                    }
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading,
            )

    private val loadedTracksCache = ConcurrentHashMap<String, List<Track>>()

    private val _sourceTrackIdsByPlaylist = MutableStateFlow<Map<String, Set<String>>>(emptyMap())
    val sourceTrackIdsByPlaylist: StateFlow<Map<String, Set<String>>> =
        _sourceTrackIdsByPlaylist.asStateFlow()

    private fun updatePlaylistCoverUrls(playlistId: String, tracks: List<Track>) {
        val covers = tracks
            .mapNotNull { it.imageUrl?.trim()?.takeIf { url -> url.isNotEmpty() } }
            .distinct()
            .take(4)
        _playlistCoverUrls.update { current ->
            if (current[playlistId] == covers) current else current + (playlistId to covers)
        }
    }

    private val _playerState = MutableStateFlow(GlobalPlayerState())
    val playerState: StateFlow<GlobalPlayerState> = _playerState.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchState = MutableStateFlow<SearchUiState>(SearchUiState.Idle)
    val searchState: StateFlow<SearchUiState> = _searchState.asStateFlow()

    private val _isMutating = MutableStateFlow(false)
    val isMutating: StateFlow<Boolean> = _isMutating.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    private var activeSearchJob: Job? = null
    private var playbackTickerJob: Job? = null

    init {
        _searchQuery
            .map { it.trim() }
            .distinctUntilChanged()
            .debounce(450L)
            .onEach { query ->
                if (query.isEmpty()) {
                    activeSearchJob?.cancel()
                    _searchState.value = SearchUiState.Idle
                } else {
                    executeSearch(query)
                }
            }
            .launchIn(viewModelScope)
    }

    fun selectPlaylist(playlistId: String?) {
        _selectedPlaylistId.value = playlistId
    }

    fun refreshAllPlaylistSourceIds(playlists: List<Playlist>) {
        if (playlists.isEmpty()) return
        viewModelScope.launch {
            val updated = _sourceTrackIdsByPlaylist.value.toMutableMap()
            playlists.forEach { playlist ->
                libraryRepository.getPlaylistTrackSourceIds(currentUserId, playlist.id)
                    .onSuccess { ids -> updated[playlist.id] = ids }
            }
            _sourceTrackIdsByPlaylist.value = updated
        }
    }

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
        if (query.isBlank()) {
            activeSearchJob?.cancel()
            _searchState.value = SearchUiState.Idle
        }
    }

    fun resetSearch() {
        activeSearchJob?.cancel()
        _searchQuery.value = ""
        _searchState.value = SearchUiState.Idle
    }

    fun submitSearch(queryOverride: String? = null) {
        val target = (queryOverride ?: _searchQuery.value).trim()
        if (queryOverride != null) {
            _searchQuery.value = queryOverride
        }
        if (target.isEmpty()) {
            _searchState.value = SearchUiState.Idle
            return
        }
        executeSearch(target)
    }

    private fun executeSearch(query: String) {
        activeSearchJob?.cancel()
        activeSearchJob = viewModelScope.launch {
            _searchState.value = SearchUiState.Loading
            itunesRepository.searchTracks(query).fold(
                onSuccess = { results ->
                    _searchState.value = SearchUiState.Success(results = results, query = query)
                },
                onFailure = { error ->
                    _searchState.value = SearchUiState.Error(
                        error.localizedMessage ?: "Ошибка сети при поиске треков",
                    )
                },
            )
        }
    }

    fun createPlaylist(title: String, onCreated: (Playlist) -> Unit = {}) {
        val trimmed = title.trim()
        if (trimmed.isEmpty() || trimmed.length > 100) {
            _snackbarMessages.tryEmit("Название плейлиста должно быть от 1 до 100 символов")
            return
        }
        viewModelScope.launch {
            _isMutating.value = true
            libraryRepository.createPlaylist(currentUserId, trimmed).fold(
                onSuccess = { created ->
                    _isMutating.value = false
                    _sourceTrackIdsByPlaylist.update { it + (created.id to emptySet()) }
                    _snackbarMessages.tryEmit("Плейлист «${created.title}» создан")
                    onCreated(created)
                },
                onFailure = { error ->
                    _isMutating.value = false
                    _snackbarMessages.tryEmit(error.localizedMessage ?: "Не удалось создать плейлист")
                },
            )
        }
    }

    fun renamePlaylist(playlistId: String, newTitle: String) {
        val trimmed = newTitle.trim()
        if (trimmed.isEmpty() || trimmed.length > 100) {
            _snackbarMessages.tryEmit("Название плейлиста должно быть от 1 до 100 символов")
            return
        }
        viewModelScope.launch {
            _isMutating.value = true
            libraryRepository.renamePlaylist(currentUserId, playlistId, trimmed).fold(
                onSuccess = {
                    _isMutating.value = false
                    _playerState.update { state ->
                        if (state.currentPlaylist?.id == playlistId) {
                            state.copy(currentPlaylist = state.currentPlaylist.copy(title = trimmed))
                        } else {
                            state
                        }
                    }
                    _snackbarMessages.tryEmit("Плейлист переименован")
                },
                onFailure = { error ->
                    _isMutating.value = false
                    _snackbarMessages.tryEmit(error.localizedMessage ?: "Не удалось переименовать плейлист")
                },
            )
        }
    }

    fun deletePlaylist(playlistId: String, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            _isMutating.value = true
            libraryRepository.deletePlaylist(currentUserId, playlistId).fold(
                onSuccess = {
                    _isMutating.value = false
                    loadedTracksCache.remove(playlistId)
                    _sourceTrackIdsByPlaylist.update { it - playlistId }
                    if (_selectedPlaylistId.value == playlistId) {
                        _selectedPlaylistId.value = null
                    }
                    val currentPlayer = _playerState.value
                    if (currentPlayer.currentPlaylist?.id == playlistId ||
                        currentPlayer.currentTrack?.playlistId == playlistId
                    ) {
                        stopAudioEngine()
                        _playerState.value = GlobalPlayerState(
                            volume = currentPlayer.volume,
                            isShuffle = currentPlayer.isShuffle,
                            repeatMode = currentPlayer.repeatMode,
                        )
                    }
                    _snackbarMessages.tryEmit("Плейлист удалён")
                    onDeleted()
                },
                onFailure = { error ->
                    _isMutating.value = false
                    _snackbarMessages.tryEmit(error.localizedMessage ?: "Не удалось удалить плейлист")
                },
            )
        }
    }

    fun addTrackToPlaylist(playlist: Playlist, track: CatalogTrackSearchResult) {
        val existingIds = _sourceTrackIdsByPlaylist.value[playlist.id].orEmpty()
        if (track.sourceTrackId in existingIds) {
            _snackbarMessages.tryEmit("Трек «${track.title}» уже есть в плейлисте «${playlist.title}»")
            return
        }
        viewModelScope.launch {
            _isMutating.value = true
            libraryRepository.addTrackToPlaylist(currentUserId, playlist, track).fold(
                onSuccess = {
                    _isMutating.value = false
                    _sourceTrackIdsByPlaylist.update { current ->
                        val updatedSet = (current[playlist.id].orEmpty()) + track.sourceTrackId
                        current + (playlist.id to updatedSet)
                    }
                    _snackbarMessages.tryEmit("Трек «${track.title}» добавлен в «${playlist.title}»")
                },
                onFailure = { error ->
                    _isMutating.value = false
                    _snackbarMessages.tryEmit(error.localizedMessage ?: "Не удалось добавить трек")
                },
            )
        }
    }

    fun addTrackToNewPlaylist(playlistTitle: String, track: CatalogTrackSearchResult) {
        val trimmed = playlistTitle.trim()
        if (trimmed.isEmpty() || trimmed.length > 100) {
            _snackbarMessages.tryEmit("Название плейлиста должно быть от 1 до 100 символов")
            return
        }
        viewModelScope.launch {
            _isMutating.value = true
            libraryRepository.createPlaylist(currentUserId, trimmed).fold(
                onSuccess = { newPlaylist ->
                    libraryRepository.addTrackToPlaylist(currentUserId, newPlaylist, track).fold(
                        onSuccess = {
                            _isMutating.value = false
                            _sourceTrackIdsByPlaylist.update { current ->
                                current + (newPlaylist.id to setOf(track.sourceTrackId))
                            }
                            _snackbarMessages.tryEmit("Трек «${track.title}» добавлен в «${newPlaylist.title}»")
                        },
                        onFailure = { error ->
                            _isMutating.value = false
                            _snackbarMessages.tryEmit(error.localizedMessage ?: "Плейлист создан, но трек не добавлен")
                        },
                    )
                },
                onFailure = { error ->
                    _isMutating.value = false
                    _snackbarMessages.tryEmit(error.localizedMessage ?: "Не удалось создать плейлист")
                },
            )
        }
    }

    fun toggleTrackFavorite(playlistId: String, trackId: String, currentFavorite: Boolean) {
        val nextFavorite = !currentFavorite
        if (!nextFavorite && _playerState.value.currentPlaylist?.isFavoritesPlaylist == true) {
            val targetTrack = (_playerState.value.playlist + listOfNotNull(_playerState.value.currentTrack))
                .find { it.id == trackId }
                ?: loadedTracksCache[playlistId]?.find { it.id == trackId }
            if (targetTrack != null) {
                unlikeFromFavorites(targetTrack)
                return
            }
        }
        if (playlistId.isBlank() || playlistId == FAVORITES_PLAYLIST_ID) {
            return
        }
        // Optimistic update for responsive player heart
        _playerState.update { state ->
            val updatedCurrent = if (state.currentTrack?.id == trackId) {
                state.currentTrack.copy(favorite = nextFavorite)
            } else {
                state.currentTrack
            }
            val updatedList = state.playlist.map {
                if (it.id == trackId) it.copy(favorite = nextFavorite) else it
            }
            state.copy(currentTrack = updatedCurrent, playlist = updatedList)
        }
        viewModelScope.launch {
            libraryRepository.toggleTrackFavorite(
                userId = currentUserId,
                playlistId = playlistId,
                trackId = trackId,
                favorite = nextFavorite,
            ).onFailure { error ->
                _snackbarMessages.tryEmit(error.localizedMessage ?: "Не удалось обновить избранное")
            }
        }
    }

    fun unlikeFromFavorites(track: Track) {
        val targetKey = track.favoriteDedupKey()
        val matchingTracks = (loadedTracksCache.values
            .flatten()
            .filter { it.id == track.id || (it.favorite && it.favoriteDedupKey() == targetKey) } + track)
            .filter { it.playlistId.isNotBlank() && it.id.isNotBlank() }
            .distinctBy { "${it.playlistId}:${it.id}" }

        val matchingIds = matchingTracks.map { it.id }.toSet() + track.id

        val currentState = _playerState.value
        val currentInFavorites = currentState.currentPlaylist?.isFavoritesPlaylist == true
        val currentTrackRemoved = currentInFavorites && currentState.currentTrack?.id in matchingIds
        if (currentTrackRemoved) {
            stopAudioEngine()
        }

        _playerState.update { state ->
            if (state.currentPlaylist?.isFavoritesPlaylist == true) {
                val remaining = state.playlist.filterNot { it.id in matchingIds }
                if (state.currentTrack?.id in matchingIds) {
                    if (remaining.isEmpty()) {
                        GlobalPlayerState(
                            volume = state.volume,
                            isShuffle = state.isShuffle,
                            repeatMode = state.repeatMode,
                        )
                    } else {
                        state.copy(
                            currentTrack = null,
                            currentPositionMs = 0L,
                            isPlaying = false,
                            playlist = remaining,
                        )
                    }
                } else {
                    state.copy(playlist = remaining)
                }
            } else {
                val updatedCurrent = if (state.currentTrack?.id in matchingIds) {
                    state.currentTrack?.copy(favorite = false)
                } else {
                    state.currentTrack
                }
                val updatedList = state.playlist.map {
                    if (it.id in matchingIds) it.copy(favorite = false) else it
                }
                state.copy(currentTrack = updatedCurrent, playlist = updatedList)
            }
        }

        viewModelScope.launch {
            matchingTracks.forEach { target ->
                if (target.playlistId.isNotBlank() && target.id.isNotBlank()) {
                    libraryRepository.toggleTrackFavorite(
                        userId = currentUserId,
                        playlistId = target.playlistId,
                        trackId = target.id,
                        favorite = false,
                    ).onFailure { error ->
                        _snackbarMessages.tryEmit(error.localizedMessage ?: "Не удалось обновить избранное")
                    }
                }
            }
        }
    }

    fun removeTrackFromPlaylist(playlistId: String, trackId: String, onRemoved: () -> Unit = {}) {
        viewModelScope.launch {
            _isMutating.value = true
            libraryRepository.removeTrackFromPlaylist(currentUserId, playlistId, trackId).fold(
                onSuccess = {
                    _isMutating.value = false
                    val remaining = loadedTracksCache[playlistId].orEmpty().filterNot { it.id == trackId }
                    loadedTracksCache[playlistId] = remaining
                    _sourceTrackIdsByPlaylist.update { current ->
                        current + (playlistId to remaining.mapNotNull { it.sourceTrackId }.toSet())
                    }
                    updatePlaylistCoverUrls(playlistId, remaining)
                    syncPlayerAfterTrackRemoval(playlistId, trackId, remaining)
                    _snackbarMessages.tryEmit("Трек удалён из плейлиста")
                    onRemoved()
                },
                onFailure = { error ->
                    _isMutating.value = false
                    _snackbarMessages.tryEmit(error.localizedMessage ?: "Не удалось удалить трек")
                },
            )
        }
    }

    private var pendingFallbackUrls: List<String> = emptyList()
    private val resolvedAudioCache = ConcurrentHashMap<String, String>()

    private var audioPlayerManager: SpotAudioPlayerManager? = applicationContext?.let { ctx ->
        SpotAudioPlayerManager(
            context = ctx,
            onPlayerStateIsPlayingChanged = { isPlaying ->
                if (!(resolveAudioJob?.isActive == true && !isPlaying)) {
                    _playerState.update { it.copy(isPlaying = isPlaying) }
                }
            },
            onPlayerPositionUpdated = { currentMs, totalMs ->
                _playerState.update { state ->
                    val track = state.currentTrack
                    val updatedTrack = if (track != null && track.durationMs <= 0L && totalMs > 0L) {
                        track.copy(durationMs = totalMs)
                    } else {
                        track
                    }
                    state.copy(
                        currentTrack = updatedTrack,
                        currentPositionMs = currentMs,
                    )
                }
            },
            onPlayerTrackEnded = {
                skipNext(autoAdvance = true)
            },
            onPlayerErrorOccurred = { errorMsg ->
                val activeTrack = _playerState.value.currentTrack
                if (activeTrack == null || !_playerState.value.isPlaying) {
                    pendingFallbackUrls = emptyList()
                    return@SpotAudioPlayerManager
                }
                val nextFallback = pendingFallbackUrls.firstOrNull()
                if (nextFallback != null) {
                    pendingFallbackUrls = pendingFallbackUrls.drop(1)
                    resolvedAudioCache[activeTrack.id] = nextFallback
                    _playerState.update { state ->
                        if (state.currentTrack?.id == activeTrack.id) {
                            state.copy(
                                currentTrack = state.currentTrack.copy(audioUrl = nextFallback),
                                isPlaying = true,
                            )
                        } else {
                            state
                        }
                    }
                    audioPlayerManager?.playUrl(
                        audioUrl = nextFallback,
                        title = activeTrack.title,
                        artist = activeTrack.artist,
                        albumName = activeTrack.albumName,
                        artworkUrl = activeTrack.imageUrl,
                    )
                } else {
                    resolvedAudioCache.remove(activeTrack.id)
                    pipedAudioResolverRepository.invalidateCache(activeTrack.title, activeTrack.artist)
                    soundCloudAudioResolver.invalidateCache(activeTrack.title, activeTrack.artist)
                    musifyAudioResolver.invalidateCache(activeTrack.title, activeTrack.artist)
                    archiveAudioResolver.invalidateCache(activeTrack.title, activeTrack.artist)
                    _playerState.update { state ->
                        state.copy(
                            currentTrack = state.currentTrack?.copy(audioUrl = null),
                            isPlaying = false,
                        )
                    }
                    _snackbarMessages.tryEmit(errorMsg)
                }
            },
            onPlayerVolumeChanged = { newVol ->
                _playerState.update { it.copy(volume = newVol.coerceIn(0f, 1f)) }
            },
            onSkipNextRequested = { skipNext() },
            onSkipPreviousRequested = { skipPrevious() },
            onTaskRemovedRequested = { stopPlayback() },
        )
    }

    private var resolveAudioJob: Job? = null

    private fun playCurrentTrackAudio(track: Track) {
        resolveAudioJob?.cancel()
        pendingFallbackUrls = emptyList()
        val cachedOrDirectUrl = track.audioUrl?.takeIf { it.isNotBlank() }
            ?: resolvedAudioCache[track.id]?.takeIf { it.isNotBlank() }

        if (cachedOrDirectUrl != null) {
            _playerState.update { state ->
                if (state.currentTrack?.id == track.id) {
                    state.copy(currentTrack = state.currentTrack.copy(audioUrl = cachedOrDirectUrl))
                } else {
                    state
                }
            }
            if (audioPlayerManager != null) {
                stopPlaybackTicker()
                audioPlayerManager?.playUrl(
                    audioUrl = cachedOrDirectUrl,
                    title = track.title,
                    artist = track.artist,
                    albumName = track.albumName,
                    artworkUrl = track.imageUrl,
                )
            } else {
                startPlaybackTicker()
            }
            return
        }

        audioPlayerManager?.stop()
        resolveAudioJob = viewModelScope.launch {
            val candidates = coroutineScope {
                val musifyDeferred = async {
                    musifyAudioResolver.resolveFullAudioUrl(
                        title = track.title,
                        artist = track.artist,
                        targetDurationMs = track.durationMs,
                    )
                }
                val soundCloudDeferred = async {
                    soundCloudAudioResolver.resolveFullAudio(
                        title = track.title,
                        artist = track.artist,
                        targetDurationMs = track.durationMs,
                    )
                }
                val pipedDeferred = async {
                    pipedAudioResolverRepository.resolvePipedFullUrl(
                        title = track.title,
                        artist = track.artist,
                        targetDurationMs = track.durationMs,
                    )
                }
                val archiveDeferred = async {
                    archiveAudioResolver.resolveFullAudioUrl(
                        title = track.title,
                        artist = track.artist,
                        targetDurationMs = track.durationMs,
                    )
                }
                val deezerDeferred = async {
                    pipedAudioResolverRepository.resolveDeezerPreviewUrl(track.title, track.artist)
                }
                val itunesPreviewDeferred = async {
                    track.previewUrl?.takeIf { it.isNotBlank() }
                        ?: itunesRepository.findBestPreviewUrl(
                            title = track.title,
                            artist = track.artist,
                            sourceTrackId = track.sourceTrackId,
                        )
                }

                val soundCloudResolved = soundCloudDeferred.await()
                val soundCloudHighTrustUrl = soundCloudResolved?.takeIf { it.isHighTrust }?.url
                val soundCloudFallbackUrl = soundCloudResolved?.takeIf { !it.isHighTrust }?.url
                val musifyUrl = musifyDeferred.await()
                val pipedUrl = pipedDeferred.await()
                val archiveUrl = archiveDeferred.await()
                val itunesUrl = itunesPreviewDeferred.await()
                val deezerUrl = deezerDeferred.await()

                // Prefer official/verified full-length streams first, then general full-length, then 30s previews
                listOfNotNull(
                    soundCloudHighTrustUrl,
                    musifyUrl,
                    pipedUrl,
                    archiveUrl,
                    soundCloudFallbackUrl,
                    itunesUrl,
                    deezerUrl,
                )
                    .map { it.trim() }
                    .filter { it.startsWith("https://") || it.startsWith("http://") }
                    .distinct()
            }

            val latestState = _playerState.value
            if (latestState.currentTrack?.id != track.id || !latestState.isPlaying) {
                return@launch
            }

            if (candidates.isNotEmpty()) {
                val primaryUrl = candidates.first()
                pendingFallbackUrls = candidates.drop(1)
                resolvedAudioCache[track.id] = primaryUrl
                _playerState.update { state ->
                    if (state.currentTrack?.id == track.id) {
                        state.copy(currentTrack = state.currentTrack.copy(audioUrl = primaryUrl))
                    } else {
                        state
                    }
                }
                if (audioPlayerManager != null) {
                    stopPlaybackTicker()
                    audioPlayerManager?.playUrl(
                        audioUrl = primaryUrl,
                        title = track.title,
                        artist = track.artist,
                        albumName = track.albumName,
                        artworkUrl = track.imageUrl,
                    )
                } else {
                    startPlaybackTicker()
                }
            } else if (audioPlayerManager != null) {
                _playerState.update { state ->
                    if (state.currentTrack?.id == track.id) {
                        state.copy(isPlaying = false)
                    } else {
                        state
                    }
                }
                _snackbarMessages.tryEmit("Не удалось найти аудиопоток для «${track.title}»")
            } else {
                startPlaybackTicker()
            }
        }
    }

    // --- Player Controls (restored progress bar, play/pause, next/prev, shuffle, repeat) ---

    fun playTrack(clickedTrack: Track, fromPlaylist: Playlist? = null) {
        val current = _playerState.value
        if (current.currentTrack?.id == clickedTrack.id) {
            if (resolveAudioJob?.isActive == true) {
                return
            }
            val manager = audioPlayerManager
            if (manager == null || manager.hasPreparedMedia()) {
                togglePlayPause()
            } else {
                _playerState.update { it.copy(isPlaying = true) }
                playCurrentTrackAudio(current.currentTrack)
            }
            return
        }

        val resolvedPlaylist = fromPlaylist
            ?: current.currentPlaylist
            ?: (playlistsState.value as? UiState.Success)?.data?.find { it.id == clickedTrack.playlistId }

        val loadedPlaylistTracks = when {
            resolvedPlaylist?.isFavoritesPlaylist == true ->
                (likedTracksState.value as? UiState.Success)?.data.orEmpty()
            resolvedPlaylist != null -> {
                loadedTracksCache[resolvedPlaylist.id].orEmpty().ifEmpty {
                    if (_selectedPlaylistId.value == resolvedPlaylist.id) {
                        (selectedPlaylistTracksState.value as? UiState.Success)?.data.orEmpty()
                    } else {
                        emptyList()
                    }
                }
            }
            clickedTrack.playlistId.isNotBlank() ->
                loadedTracksCache[clickedTrack.playlistId].orEmpty()
            else -> emptyList()
        }

        val updatedPlaylistTracks = if (loadedPlaylistTracks.any { it.id == clickedTrack.id }) {
            loadedPlaylistTracks
        } else {
            listOf(clickedTrack)
        }

        _playerState.update {
            it.copy(
                currentTrack = clickedTrack,
                currentPositionMs = 0L,
                isPlaying = true,
                currentPlaylist = resolvedPlaylist,
                playlist = updatedPlaylistTracks,
            )
        }
        playCurrentTrackAudio(clickedTrack)
    }

    fun togglePlayPause() {
        val track = _playerState.value.currentTrack ?: return
        val willPlay = !_playerState.value.isPlaying
        _playerState.update { it.copy(isPlaying = willPlay) }
        val manager = audioPlayerManager
        if (manager != null) {
            if (willPlay) {
                if (resolveAudioJob?.isActive == true) return
                if (manager.hasPreparedMedia()) {
                    manager.togglePlayPause()
                } else {
                    playCurrentTrackAudio(track)
                }
            } else {
                resolveAudioJob?.cancel()
                manager.pause()
            }
        } else {
            if (willPlay) {
                startPlaybackTicker()
            } else {
                stopPlaybackTicker()
            }
        }
    }

    fun seekTo(progress: Float) {
        val duration = audioPlayerManager?.getDurationMs()?.takeIf { it > 0L }
            ?: _playerState.value.currentTrack?.durationMs?.takeIf { it > 0L }
            ?: return
        val newPosition = (progress.coerceIn(0f, 1f) * duration).toLong()
        _playerState.update { it.copy(currentPositionMs = newPosition) }
        audioPlayerManager?.seekTo(newPosition)
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        _playerState.update { it.copy(volume = clamped) }
        audioPlayerManager?.setVolume(clamped)
    }

    fun stopPlayback() {
        stopAudioEngine()
        _playerState.update { it.copy(isPlaying = false, currentTrack = null, currentPositionMs = 0L) }
    }

    fun toggleShuffle() {
        _playerState.update { it.copy(isShuffle = !it.isShuffle) }
    }

    fun cycleRepeatMode() {
        _playerState.update { state ->
            val nextMode = when (state.repeatMode) {
                RepeatMode.OFF -> RepeatMode.ALL
                RepeatMode.ALL -> RepeatMode.ONE
                RepeatMode.ONE -> RepeatMode.OFF
            }
            state.copy(repeatMode = nextMode)
        }
    }

    fun skipPrevious() {
        val state = _playerState.value
        val tracks = state.playlist
        if (tracks.isEmpty()) return

        if (state.currentPositionMs > 3_000L) {
            _playerState.update { it.copy(currentPositionMs = 0L) }
            audioPlayerManager?.seekTo(0L)
            return
        }

        val currentIndex = tracks.indexOfFirst { it.id == state.currentTrack?.id }
        val prevIndex = if (state.isShuffle && tracks.size > 1) {
            pickRandomIndex(tracks.size, currentIndex)
        } else if (currentIndex > 0) {
            currentIndex - 1
        } else {
            tracks.lastIndex
        }

        val targetTrack = tracks[prevIndex]
        _playerState.update {
            it.copy(
                currentTrack = targetTrack,
                currentPositionMs = 0L,
                isPlaying = true,
            )
        }
        playCurrentTrackAudio(targetTrack)
    }

    fun skipNext(autoAdvance: Boolean = false) {
        val nextTrack = advanceToNextTrack(autoAdvance = autoAdvance)
        if (nextTrack != null) {
            playCurrentTrackAudio(nextTrack)
        }
    }

    private fun advanceToNextTrack(autoAdvance: Boolean): Track? {
        val state = _playerState.value
        val tracks = state.playlist.ifEmpty {
            listOfNotNull(state.currentTrack)
        }
        if (tracks.isEmpty()) return null

        if (autoAdvance && state.repeatMode == RepeatMode.ONE) {
            _playerState.update { it.copy(currentPositionMs = 0L, isPlaying = true) }
            state.currentTrack?.let { audioPlayerManager?.seekTo(0L) }
            return state.currentTrack
        }

        val currentIndex = tracks.indexOfFirst { it.id == state.currentTrack?.id }
        val isLastTrack = currentIndex == tracks.lastIndex

        if (autoAdvance && !state.isShuffle && state.repeatMode == RepeatMode.OFF && isLastTrack) {
            _playerState.update { it.copy(currentPositionMs = 0L, isPlaying = false) }
            audioPlayerManager?.stop()
            stopPlaybackTicker()
            return null
        }

        val nextIndex = if (state.isShuffle && tracks.size > 1) {
            pickRandomIndex(tracks.size, currentIndex)
        } else if (currentIndex != -1 && currentIndex < tracks.lastIndex) {
            currentIndex + 1
        } else {
            0
        }

        val targetTrack = tracks[nextIndex]
        _playerState.update {
            it.copy(
                currentTrack = targetTrack,
                currentPositionMs = 0L,
                isPlaying = true,
                playlist = tracks,
            )
        }
        return targetTrack
    }

    private fun stopAudioEngine() {
        resolveAudioJob?.cancel()
        pendingFallbackUrls = emptyList()
        audioPlayerManager?.stop()
        stopPlaybackTicker()
    }

    private fun syncPlayerWithPlaylistTracks(playlistId: String, tracks: List<Track>) {
        val currentState = _playerState.value
        if (currentState.currentPlaylist?.id != playlistId) return
        val existingCurrent = currentState.currentTrack
        val updatedCurrent = existingCurrent?.let { current ->
            tracks.find { it.id == current.id }?.let { synced ->
                synced.copy(
                    audioUrl = synced.audioUrl ?: current.audioUrl,
                    durationMs = if (current.audioUrl != null && current.durationMs > 0L) {
                        current.durationMs
                    } else {
                        synced.durationMs
                    },
                )
            }
        }
        if (existingCurrent != null && updatedCurrent == null) {
            stopAudioEngine()
        }
        _playerState.update { state ->
            if (state.currentPlaylist?.id != playlistId) return@update state
            if (existingCurrent != null && updatedCurrent == null) {
                if (tracks.isEmpty()) {
                    GlobalPlayerState(
                        volume = state.volume,
                        isShuffle = state.isShuffle,
                        repeatMode = state.repeatMode,
                    )
                } else {
                    state.copy(
                        currentTrack = null,
                        currentPositionMs = 0L,
                        isPlaying = false,
                        playlist = tracks,
                    )
                }
            } else {
                state.copy(
                    currentTrack = updatedCurrent ?: state.currentTrack,
                    playlist = tracks,
                )
            }
        }
    }

    private fun syncPlayerWithFavoritesTracks(favorites: List<Track>) {
        val currentState = _playerState.value
        val currentPlaylist = currentState.currentPlaylist
        if (currentPlaylist == null || !currentPlaylist.isFavoritesPlaylist) return
        val existingCurrent = currentState.currentTrack
        val updatedCurrent = existingCurrent?.let { current ->
            favorites.find { it.id == current.id || it.favoriteDedupKey() == current.favoriteDedupKey() }?.let { synced ->
                synced.copy(
                    audioUrl = synced.audioUrl ?: current.audioUrl,
                    durationMs = if (current.audioUrl != null && current.durationMs > 0L) {
                        current.durationMs
                    } else {
                        synced.durationMs
                    },
                )
            }
        }
        if (existingCurrent != null && updatedCurrent == null) {
            stopAudioEngine()
        }
        _playerState.update { state ->
            val activePlaylist = state.currentPlaylist
            if (activePlaylist == null || !activePlaylist.isFavoritesPlaylist) return@update state
            val updatedPlaylist = activePlaylist.copy(trackCount = favorites.size)
            if (existingCurrent != null && updatedCurrent == null) {
                if (favorites.isEmpty()) {
                    GlobalPlayerState(
                        volume = state.volume,
                        isShuffle = state.isShuffle,
                        repeatMode = state.repeatMode,
                    )
                } else {
                    state.copy(
                        currentTrack = null,
                        currentPositionMs = 0L,
                        isPlaying = false,
                        currentPlaylist = updatedPlaylist,
                        playlist = favorites,
                    )
                }
            } else {
                state.copy(
                    currentTrack = updatedCurrent ?: state.currentTrack,
                    currentPlaylist = updatedPlaylist,
                    playlist = favorites,
                )
            }
        }
    }

    private fun syncPlayerAfterTrackRemoval(
        playlistId: String,
        removedTrackId: String,
        remainingTracks: List<Track>,
    ) {
        val state = _playerState.value
        val isMatchingTrack = state.currentTrack?.id == removedTrackId
        val isSamePlaylist = state.currentPlaylist?.id == playlistId
        if (!isSamePlaylist && !isMatchingTrack) return

        if (isMatchingTrack) {
            stopAudioEngine()
            _playerState.update { current ->
                if (isSamePlaylist && remainingTracks.isNotEmpty()) {
                    current.copy(
                        currentTrack = null,
                        currentPositionMs = 0L,
                        isPlaying = false,
                        playlist = remainingTracks,
                    )
                } else {
                    GlobalPlayerState(
                        volume = current.volume,
                        isShuffle = current.isShuffle,
                        repeatMode = current.repeatMode,
                    )
                }
            }
        } else {
            _playerState.update { it.copy(playlist = remainingTracks) }
        }
    }

    private fun startPlaybackTicker() {
        playbackTickerJob?.cancel()
        playbackTickerJob = viewModelScope.launch {
            while (isActive) {
                delay(500L)
                val state = _playerState.value
                val track = state.currentTrack
                if (!state.isPlaying || track == null) {
                    break
                }
                val effectiveDuration = if (track.durationMs > 0L) track.durationMs else 30_000L
                val nextPos = state.currentPositionMs + 500L
                if (nextPos >= effectiveDuration) {
                    val continued = advanceToNextTrack(autoAdvance = true)
                    if (continued == null) break
                } else {
                    _playerState.update { it.copy(currentPositionMs = nextPos) }
                }
            }
        }
    }

    private fun stopPlaybackTicker() {
        playbackTickerJob?.cancel()
        playbackTickerJob = null
    }

    private fun pickRandomIndex(size: Int, excludeIndex: Int): Int {
        if (size <= 1) return 0
        var candidate = Random.nextInt(size)
        while (candidate == excludeIndex) {
            candidate = Random.nextInt(size)
        }
        return candidate
    }

    fun getTracksForArtist(artistQuery: String): List<Track> {
        val currentTracks = (selectedPlaylistTracksState.value as? UiState.Success)?.data.orEmpty()
        return findTracksByArtist(
            artistQuery = artistQuery,
            loadedTracksByPlaylist = loadedTracksCache,
            fallbackTracks = currentTracks + _playerState.value.playlist,
        )
    }

    override fun onCleared() {
        super.onCleared()
        stopAudioEngine()
        audioPlayerManager?.release()
        audioPlayerManager = null
    }
}
