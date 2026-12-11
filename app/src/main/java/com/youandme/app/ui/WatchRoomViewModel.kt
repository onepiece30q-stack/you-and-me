package com.youandme.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.youandme.app.data.RoomRepository
import com.youandme.app.model.*
import com.youandme.app.streaming.WebRtcWatchClient
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class WatchRoomUiState(
    val room: RoomData? = null,
    val isHost: Boolean = false,
    val currentUid: String = "",
    val playbackState: PlaybackSyncState = PlaybackSyncState(),
    val messages: List<ChatMessage> = emptyList(),
    val floatingQueue: List<ChatMessage> = emptyList(),
    val errorMessage: String? = null,
    val roomEnded: Boolean = false
)

class WatchRoomViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = RoomRepository()

    private val _uiState = MutableStateFlow(WatchRoomUiState())
    val uiState: StateFlow<WatchRoomUiState> = _uiState.asStateFlow()

    var webRtcClient: WebRtcWatchClient? = null
        private set

    private var roomJob: Job? = null
    private var playbackJob: Job? = null
    private var chatJob: Job? = null
    private var sequenceCounter = 0L
    private var lastSeenMessageId: String? = null

    fun initializeRoom(roomId: String, overlayPrefs: OverlayPreferences) {
        val uid = repository.currentUid() ?: return
        _uiState.update { it.copy(currentUid = uid, roomEnded = false, errorMessage = null) }

        roomJob?.cancel()
        roomJob = viewModelScope.launch {
            repository.observeRoom(roomId).collect { room ->
                if (room == null) return@collect
                val isHost = room.hostUid == uid

                if (webRtcClient == null) {
                    webRtcClient = WebRtcWatchClient(
                        context = getApplication(),
                        roomId = roomId,
                        isHost = isHost,
                        onLocalPlaybackProgress = { pos, dur, playing ->
                            if (isHost) {
                                syncHostPlayback(roomId, playing, pos, dur, "HEARTBEAT")
                            }
                        },
                        onStreamError = { err ->
                            _uiState.update { it.copy(errorMessage = err) }
                        }
                    ).also { it.startSession() }
                }

                _uiState.update {
                    it.copy(
                        room = room,
                        isHost = isHost,
                        roomEnded = !room.active
                    )
                }
            }
        }

        playbackJob?.cancel()
        playbackJob = viewModelScope.launch {
            repository.observePlaybackState(roomId).collect { remotePlayback ->
                _uiState.update { it.copy(playbackState = remotePlayback) }
            }
        }

        chatJob?.cancel()
        chatJob = viewModelScope.launch {
            repository.observeMessages(roomId).collect { msgs ->
                val newest = msgs.lastOrNull()
                if (
                    newest != null &&
                    newest.id != lastSeenMessageId &&
                    newest.senderUid != uid &&
                    overlayPrefs.enabled
                ) {
                    lastSeenMessageId = newest.id
                    enqueueFloatingMessage(newest, overlayPrefs.durationSeconds)
                } else if (newest != null) {
                    lastSeenMessageId = newest.id
                }
                _uiState.update { it.copy(messages = msgs) }
            }
        }
    }

    private fun enqueueFloatingMessage(message: ChatMessage, durationSeconds: Int) {
        viewModelScope.launch {
            // Keep max 3 stacked floating messages so video view remains unobstructed
            _uiState.update { state ->
                val updated = (state.floatingQueue + message).takeLast(3)
                state.copy(floatingQueue = updated)
            }
            delay(durationSeconds * 1000L)
            _uiState.update { state ->
                state.copy(floatingQueue = state.floatingQueue.filterNot { it.id == message.id })
            }
        }
    }

    fun selectLocalVideo(uri: Uri) {
        val room = _uiState.value.room ?: return
        if (!_uiState.value.isHost) return

        val meta = webRtcClient?.startLocalFileStream(uri) ?: return
        viewModelScope.launch {
            repository.updateRoomMediaMetadata(
                roomId = room.roomId,
                sourceType = VideoSourceType.LOCAL_STREAM.name,
                title = meta.title,
                durationMs = meta.durationMs
            )
            syncHostPlayback(room.roomId, isPlaying = true, positionMs = 0L, durationMs = meta.durationMs, action = "PLAY")
        }
    }

    fun selectOnlineVideoUrl(url: String) {
        val room = _uiState.value.room ?: return
        if (!_uiState.value.isHost) return

        val trimmed = url.trim()
        if (!isSupportedDirectVideoUrl(trimmed)) {
            _uiState.update {
                it.copy(
                    errorMessage = "Unsupported URL. Please enter a direct MP4, WebM, or HLS (.m3u8) video link. DRM-protected sites cannot be bypassed."
                )
            }
            return
        }

        webRtcClient?.pauseLocalStream()
        viewModelScope.launch {
            repository.updateRoomMediaMetadata(
                roomId = room.roomId,
                sourceType = VideoSourceType.ONLINE_URL.name,
                title = trimmed.substringAfterLast('/').substringBefore('?').ifEmpty { "Online Video" },
                onlineUrl = trimmed,
                durationMs = 0L
            )
            syncHostPlayback(room.roomId, isPlaying = true, positionMs = 0L, durationMs = 0L, action = "PLAY")
        }
    }

    fun togglePlayPause() {
        val state = _uiState.value
        val room = state.room ?: return
        if (!state.isHost) return

        val targetPlay = !state.playbackState.isPlaying
        if (room.sourceType == VideoSourceType.LOCAL_STREAM.name) {
            if (targetPlay) webRtcClient?.playLocalStream() else webRtcClient?.pauseLocalStream()
        }
        syncHostPlayback(
            roomId = room.roomId,
            isPlaying = targetPlay,
            positionMs = state.playbackState.positionMs,
            durationMs = state.playbackState.durationMs,
            action = if (targetPlay) "PLAY" else "PAUSE"
        )
    }

    fun seekTo(positionMs: Long) {
        val state = _uiState.value
        val room = state.room ?: return
        if (!state.isHost) return

        if (room.sourceType == VideoSourceType.LOCAL_STREAM.name) {
            webRtcClient?.seekLocalStream(positionMs)
        }
        syncHostPlayback(
            roomId = room.roomId,
            isPlaying = state.playbackState.isPlaying,
            positionMs = positionMs,
            durationMs = state.playbackState.durationMs,
            action = "SEEK"
        )
    }

    fun stopPlayback() {
        val state = _uiState.value
        val room = state.room ?: return
        if (!state.isHost) return

        webRtcClient?.pauseLocalStream()
        webRtcClient?.seekLocalStream(0L)
        syncHostPlayback(
            roomId = room.roomId,
            isPlaying = false,
            positionMs = 0L,
            durationMs = state.playbackState.durationMs,
            action = "STOP"
        )
    }

    private fun syncHostPlayback(
        roomId: String,
        isPlaying: Boolean,
        positionMs: Long,
        durationMs: Long,
        action: String
    ) {
        sequenceCounter++
        val sync = PlaybackSyncState(
            isPlaying = isPlaying,
            positionMs = positionMs,
            durationMs = durationMs,
            sequenceNumber = sequenceCounter,
            action = action
        )
        _uiState.update { it.copy(playbackState = sync) }
        viewModelScope.launch {
            repository.updatePlaybackState(roomId, sync)
        }
    }

    fun sendChatMessage(text: String, senderName: String, isReaction: Boolean = false) {
        val roomId = _uiState.value.room?.roomId ?: return
        if (text.isBlank()) return
        viewModelScope.launch {
            repository.sendMessage(roomId, senderName, text, isReaction)
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun leaveRoom(onComplete: () -> Unit) {
        val state = _uiState.value
        val roomId = state.room?.roomId
        viewModelScope.launch {
            if (roomId != null) {
                runCatching { repository.leaveOrEndRoom(roomId, state.isHost) }
            }
            cleanup()
            onComplete()
        }
    }

    private fun cleanup() {
        roomJob?.cancel()
        playbackJob?.cancel()
        chatJob?.cancel()
        webRtcClient?.release()
        webRtcClient = null
    }

    override fun onCleared() {
        cleanup()
        super.onCleared()
    }

    private fun isSupportedDirectVideoUrl(url: String): Boolean {
        if (!url.startsWith("https://") && !url.startsWith("http://")) return false
        val lower = url.lowercase()
        val blockedDomains = listOf("netflix.com", "primevideo.com", "hotstar.com", "disneyplus.com")
        if (blockedDomains.any { lower.contains(it) }) return false
        return lower.contains(".mp4") || lower.contains(".m3u8") || lower.contains(".webm") || lower.contains(".mpd")
    }
}