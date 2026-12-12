package com.youandme.app.model

enum class VideoSourceType {
    LOCAL_STREAM,
    ONLINE_URL
}

enum class ConnectionState {
    IDLE,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    DISCONNECTED,
    ERROR
}

data class RoomData(
    val roomId: String = "",
    val hostUid: String = "",
    val hostName: String = "Host",
    val leaderUid: String = "", // Who currently controls Play/Pause/Seek
    val guestUid: String? = null,
    val guestName: String? = null,
    val hostOnline: Boolean = true,
    val guestOnline: Boolean = false,
    val createdAt: Long = 0L,
    val active: Boolean = true,
    val sourceType: String = VideoSourceType.LOCAL_STREAM.name,
    val videoTitle: String = "",
    val onlineUrl: String = "",
    val durationMs: Long = 0L
)

data class PlaybackSyncState(
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val isBuffering: Boolean = false,
    val sequenceNumber: Long = 0L,
    val updatedAtServerMs: Long = 0L,
    val updatedByUid: String = "",
    val action: String = "PAUSE" // PLAY, PAUSE, SEEK, STOP, HEARTBEAT
)

data class ChatMessage(
    val id: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val text: String = "",
    val timestamp: Long = 0L,
    val isReaction: Boolean = false,
    val replyToId: String = "",
    val replyToSender: String = "",
    val replyToText: String = "",
    val reactions: Map<String, String> = emptyMap() // uid -> emoji
)

data class VibeEvent(
    val id: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val type: String = "HEARTBEAT", // HEARTBEAT or EMOJI_BURST
    val emoji: String = "💓",
    val timestamp: Long = 0L
)

data class OverlayPreferences(
    val enabled: Boolean = true,
    val durationSeconds: Int = 5
)