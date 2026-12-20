package com.youandme.app.ui

import android.app.Application
import android.content.Intent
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
    val canControlPlayback: Boolean = false,
    val currentUid: String = "",
    val playbackState: PlaybackSyncState = PlaybackSyncState(),
    val messages: List<ChatMessage> = emptyList(),
    val floatingQueue: List<ChatMessage> = emptyList(),
    val activeEmojiBursts: List<VibeEvent> = emptyList(),
    val heartbeatPulseTrigger: Long = 0L,
    val laughPulseTrigger: Long = 0L,
    val subtleMessageVibrateTrigger: Long = 0L,
    val replyingToMessage: ChatMessage? = null,
    val welcomePartnerName: String? = null,
    val partnerDisconnectedBanner: Boolean = false,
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
    private var vibeJob: Job? = null
    private var sequenceCounter = 0L
    private var lastAppliedCommand = ""
    private var lastSeenMessageId: String? = null
    private var lastSeenVibeId: String? = null
    private var wasGuestOnline = false
    private var welcomedGuestUid: String? = null

    fun initializeRoom(roomId: String, overlayPrefs: OverlayPreferences) {
        val uid = repository.currentUid() ?: return
        _uiState.update { it.copy(currentUid = uid, roomEnded = false, errorMessage = null) }

        roomJob?.cancel()
        roomJob = viewModelScope.launch {
            repository.observeRoom(roomId).collect { room ->
                if (room == null) return@collect
                val isHost = room.hostUid == uid
                val effectiveLeader = room.leaderUid.ifBlank { room.hostUid }
                val canControl = (effectiveLeader == uid) || isHost

                if (room.guestOnline && !room.guestUid.isNullOrBlank() && room.guestUid != welcomedGuestUid) {
                    welcomedGuestUid = room.guestUid
                    val partnerDisplayName = room.guestName?.ifBlank { "Your Partner" } ?: "Your Partner"
                    triggerPartnerWelcome(partnerDisplayName)
                }

                if (isHost && wasGuestOnline && !room.guestOnline && _uiState.value.playbackState.isPlaying) {
                    webRtcClient?.pauseLocalStream()
                    syncPlaybackCommand(
                        roomId = room.roomId,
                        isPlaying = false,
                        positionMs = _uiState.value.playbackState.positionMs,
                        durationMs = _uiState.value.playbackState.durationMs,
                        action = "PAUSE"
                    )
                }
                wasGuestOnline = room.guestOnline

                if (webRtcClient == null) {
                    webRtcClient = WebRtcWatchClient(
                        context = getApplication(),
                        roomId = roomId,
                        isHost = isHost,
                        onLocalPlaybackProgress = { pos, dur, playing ->
                            if (isHost) {
                                viewModelScope.launch {
                                    repository.updatePlaybackPosition(roomId, pos, dur)
                                }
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
                        canControlPlayback = canControl,
                        partnerDisconnectedBanner = room.guestUid != null && !room.guestOnline,
                        roomEnded = !room.active
                    )
                }
            }
        }

        playbackJob?.cancel()
        playbackJob = viewModelScope.launch {
            repository.observePlaybackState(roomId).collect { remotePlayback ->
                val state = _uiState.value
                if (remotePlayback.updatedByUid == uid && remotePlayback.sequenceNumber < sequenceCounter) {
                    return@collect
                }
                val command = "${remotePlayback.updatedByUid}:${remotePlayback.sequenceNumber}:${remotePlayback.action}"
                if (state.isHost && remotePlayback.updatedByUid != uid && command != lastAppliedCommand) {
                    lastAppliedCommand = command
                    when (remotePlayback.action) {
                        "PLAY" -> webRtcClient?.playLocalStream()
                        "PAUSE", "STOP" -> webRtcClient?.pauseLocalStream()
                        "SEEK" -> webRtcClient?.seekLocalStream(remotePlayback.positionMs)
                    }
                }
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
                    newest.senderUid != uid
                ) {
                    lastSeenMessageId = newest.id
                    if (!newest.isReaction) {
                        _uiState.update { it.copy(subtleMessageVibrateTrigger = System.currentTimeMillis()) }
                    }
                    if (overlayPrefs.enabled) {
                        enqueueFloatingMessage(newest, overlayPrefs.durationSeconds)
                    }
                } else if (newest != null) {
                    lastSeenMessageId = newest.id
                }
                _uiState.update { it.copy(messages = msgs) }
            }
        }

        vibeJob?.cancel()
        vibeJob = viewModelScope.launch {
            repository.observeVibes(roomId).collect { vibe ->
                if (vibe.id != lastSeenVibeId) {
                    lastSeenVibeId = vibe.id
                    if (vibe.type == "HEARTBEAT" && vibe.senderUid != uid) {
                        _uiState.update { it.copy(heartbeatPulseTrigger = System.currentTimeMillis()) }
                    } else if (vibe.type == "EMOJI_BURST") {
                        triggerEmojiBurst(vibe)
                        if (vibe.emoji == "😂" || vibe.emoji == "🤣") {
                            _uiState.update { it.copy(laughPulseTrigger = System.currentTimeMillis()) }
                        } else if (vibe.emoji == "❤️" || vibe.emoji == "😍" || vibe.emoji == "💓") {
                            _uiState.update { it.copy(heartbeatPulseTrigger = System.currentTimeMillis()) }
                        }
                    }
                }
            }
        }
    }

    private fun triggerPartnerWelcome(name: String) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    welcomePartnerName = name,
                    heartbeatPulseTrigger = System.currentTimeMillis()
                )
            }
            delay(4500L)
            _uiState.update { it.copy(welcomePartnerName = null) }
        }
    }

    fun dismissWelcomeBanner() {
        _uiState.update { it.copy(welcomePartnerName = null) }
    }

    private fun triggerEmojiBurst(vibe: VibeEvent) {
        viewModelScope.launch {
            _uiState.update { it.copy(activeEmojiBursts = (it.activeEmojiBursts + vibe).takeLast(12)) }
            delay(2600L)
            _uiState.update { it.copy(activeEmojiBursts = it.activeEmojiBursts.filterNot { item -> item.id == vibe.id }) }
        }
    }

    private fun enqueueFloatingMessage(message: ChatMessage, durationSeconds: Int) {
        viewModelScope.launch {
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

    fun transferLeadership(toPartner: Boolean) {
        val room = _uiState.value.room ?: return
        if (!_uiState.value.isHost) return
        val targetUid = if (toPartner) (room.guestUid ?: return) else room.hostUid
        viewModelScope.launch {
            repository.transferLeadership(room.roomId, targetUid)
        }
    }

    fun sendHeartbeat(senderName: String) {
        val roomId = _uiState.value.room?.roomId ?: return
        viewModelScope.launch {
            repository.sendVibe(roomId, senderName, "HEARTBEAT", "💓")
        }
    }

    fun sendFloatingEmoji(emoji: String, senderName: String) {
        val roomId = _uiState.value.room?.roomId ?: return
        viewModelScope.launch {
            repository.sendVibe(roomId, senderName, "EMOJI_BURST", emoji.ifBlank { "❤️" })
        }
    }

    fun sendSticker(
        stickerEmoji: String,
        stickerTitle: String,
        senderName: String,
        stickerImageBase64: String = ""
    ) {
        val roomId = _uiState.value.room?.roomId ?: return
        viewModelScope.launch {
            repository.sendMessage(
                roomId = roomId,
                senderName = senderName,
                text = stickerEmoji.ifBlank { "Sticker" },
                isReaction = false,
                isSticker = true,
                stickerTitle = stickerTitle,
                stickerImageBase64 = stickerImageBase64
            )
        }
    }

    fun startReelsScreenShare(permissionData: Intent) {
        val room = _uiState.value.room ?: return
        if (!_uiState.value.isHost) return
        val started = runCatching { webRtcClient?.startScreenShare(permissionData) }
        if (started.isFailure) {
            _uiState.update { it.copy(errorMessage = "Screen share start nahi hua: ${started.exceptionOrNull()?.message}") }
            return
        }
        viewModelScope.launch {
            repository.updateRoomMediaMetadata(
                roomId = room.roomId,
                sourceType = VideoSourceType.REELS_SCREEN_SHARE.name,
                title = "Reels Together • Live Screen",
                durationMs = 0L
            )
            syncPlaybackCommand(room.roomId, isPlaying = true, positionMs = 0L, durationMs = 0L, action = "PLAY")
        }
    }

    fun selectLocalVideo(uri: Uri) {
        val room = _uiState.value.room ?: return
        if (!_uiState.value.isHost) return

        val meta = runCatching { webRtcClient?.startLocalFileStream(uri) }
            .onFailure { _uiState.update { s -> s.copy(errorMessage = "Ye video file nahi chal payi") } }
            .getOrNull() ?: return
        viewModelScope.launch {
            repository.updateRoomMediaMetadata(
                roomId = room.roomId,
                sourceType = VideoSourceType.LOCAL_STREAM.name,
                title = meta.title,
                durationMs = meta.durationMs
            )
            syncPlaybackCommand(room.roomId, isPlaying = true, positionMs = 0L, durationMs = meta.durationMs, action = "PLAY")
        }
    }

    fun selectOnlineVideoUrl(url: String) {
        val room = _uiState.value.room ?: return
        if (!_uiState.value.isHost) return

        val trimmed = url.trim()
        if (!isSupportedDirectVideoUrl(trimmed)) {
            _uiState.update {
                it.copy(
                    errorMessage = "Unsupported URL. Please enter a direct MP4, WebM, or HLS (.m3u8) video link."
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
            syncPlaybackCommand(room.roomId, isPlaying = true, positionMs = 0L, durationMs = 0L, action = "PLAY")
        }
    }

    fun togglePlayPause() {
        val state = _uiState.value
        val room = state.room ?: return
        if (!state.canControlPlayback) return
        if (room.sourceType == VideoSourceType.REELS_SCREEN_SHARE.name) {
            _uiState.update { it.copy(errorMessage = "Screen share me play/pause usi app me karo (jaise Instagram)") }
            return
        }

        val actuallyPlaying = if (state.isHost && room.sourceType == VideoSourceType.LOCAL_STREAM.name)
            (webRtcClient?.isLocalPlaying() ?: state.playbackState.isPlaying)
        else state.playbackState.isPlaying
        val targetPlay = !actuallyPlaying
        if (state.isHost && room.sourceType == VideoSourceType.LOCAL_STREAM.name) {
            if (targetPlay) webRtcClient?.playLocalStream() else webRtcClient?.pauseLocalStream()
        }
        syncPlaybackCommand(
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
        if (!state.canControlPlayback) return

        val clamped = positionMs.coerceAtLeast(0L)
        if (state.isHost && room.sourceType == VideoSourceType.LOCAL_STREAM.name) {
            webRtcClient?.seekLocalStream(clamped)
        }
        syncPlaybackCommand(
            roomId = room.roomId,
            isPlaying = state.playbackState.isPlaying,
            positionMs = clamped,
            durationMs = state.playbackState.durationMs,
            action = "SEEK"
        )
    }

    fun stopPlayback() {
        val state = _uiState.value
        val room = state.room ?: return
        if (!state.canControlPlayback) return

        if (state.isHost) {
            webRtcClient?.stopScreenShare()
            webRtcClient?.pauseLocalStream()
            webRtcClient?.seekLocalStream(0L)
        }
        syncPlaybackCommand(
            roomId = room.roomId,
            isPlaying = false,
            positionMs = 0L,
            durationMs = state.playbackState.durationMs,
            action = "STOP"
        )
    }

    private fun syncPlaybackCommand(
        roomId: String,
        isPlaying: Boolean,
        positionMs: Long,
        durationMs: Long,
        action: String
    ) {
        val uid = _uiState.value.currentUid
        sequenceCounter++
        val sync = PlaybackSyncState(
            isPlaying = isPlaying,
            positionMs = positionMs,
            durationMs = durationMs,
            sequenceNumber = sequenceCounter,
            updatedByUid = uid,
            action = action
        )
        _uiState.update { it.copy(playbackState = sync) }
        viewModelScope.launch {
            repository.updatePlaybackState(roomId, sync)
        }
    }

    fun setReplyingTo(message: ChatMessage?) {
        _uiState.update { it.copy(replyingToMessage = message) }
    }

    fun sendChatMessage(text: String, senderName: String, isReaction: Boolean = false) {
        val roomId = _uiState.value.room?.roomId ?: return
        if (text.isBlank()) return
        val replyTarget = _uiState.value.replyingToMessage
        _uiState.update { it.copy(replyingToMessage = null) }
        viewModelScope.launch {
            repository.sendMessage(
                roomId = roomId,
                senderName = senderName,
                text = text,
                isReaction = isReaction,
                replyTo = replyTarget
            )
        }
    }

    fun reactToMessage(messageId: String, emoji: String) {
        val roomId = _uiState.value.room?.roomId ?: return
        viewModelScope.launch {
            repository.reactToMessage(roomId, messageId, emoji)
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
        vibeJob?.cancel()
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
