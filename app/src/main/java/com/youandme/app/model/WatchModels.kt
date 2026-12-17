package com.youandme.app.model

enum class VideoSourceType {
    LOCAL_STREAM,
    ONLINE_URL,
    REELS_SCREEN_SHARE
}

enum class ConnectionState {
    IDLE,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    DISCONNECTED,
    ERROR
}

enum class ChatThemeStyle(val displayName: String) {
    MIDNIGHT_ROMANCE("Midnight Pink"),
    ROSE_VELVET("Rose Velvet"),
    STARLIGHT_LAVENDER("Starlight Purple"),
    SUNSET_GOLD("Sunset Gold")
}

data class CoupleProfile(
    val uid: String = "",
    val name: String = "",
    val bio: String = "",
    val linkCode: String = "",
    val partnerUid: String = "",
    val partnerName: String = "",
    val couplePairId: String = "",
    val online: Boolean = true,
    val lastSeen: Long = 0L
)

data class VaultNote(
    val id: String = "",
    val authorUid: String = "",
    val authorName: String = "",
    val title: String = "",
    val body: String = "",
    val dateLabel: String = "",
    val timestamp: Long = 0L
)

data class VaultMediaItem(
    val id: String = "",
    val authorUid: String = "",
    val authorName: String = "",
    val mediaType: String = "PHOTO", // "PHOTO" or "VIDEO"
    val caption: String = "",
    val base64Data: String = "",
    val mimeType: String = "image/jpeg",
    val timestamp: Long = 0L
)

data class WatchHistoryItem(
    val id: String = "",
    val title: String = "",
    val sourceType: String = "",
    val watchedWith: String = "",
    val timestamp: Long = 0L
)

data class PuzzleSessionState(
    val imagePresetIndex: Int = 0,
    val customImageBase64: String = "",
    val gridSize: Int = 3,
    val solvedIndices: List<Int> = emptyList(),
    val pieceContributors: Map<String, String> = emptyMap(), // pieceIndex -> playerName
    val playerScores: Map<String, Int> = emptyMap(), // playerName -> piecesPlacedCount
    val lastMovedBy: String = "",
    val status: String = "IDLE", // IDLE / INVITED / ACTIVE
    val invitedBy: String = "",
    val piecePositions: Map<String, String> = emptyMap(), // pieceIndex -> "fx,fy" (arena fraction)
    val joined: List<String> = emptyList(), // "a-b" = pieces a and b are joined together
    val draggingBy: Map<String, String> = emptyMap(), // pieceIndex -> playerName currently moving it
    val updatedAt: Long = 0L
)

data class RoomData(
    val roomId: String = "",
    val hostUid: String = "",
    val hostName: String = "Host",
    val leaderUid: String = "",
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
    val action: String = "PAUSE"
)

data class ChatMessage(
    val id: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val text: String = "",
    val timestamp: Long = 0L,
    val isReaction: Boolean = false,
    val isSticker: Boolean = false,
    val stickerTitle: String = "",
    val stickerImageBase64: String = "",
    val stickerPack: String = "BUBU_DUDU",
    val replyToId: String = "",
    val replyToSender: String = "",
    val replyToText: String = "",
    val reactions: Map<String, String> = emptyMap()
)

data class VibeEvent(
    val id: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val type: String = "HEARTBEAT",
    val emoji: String = "💓",
    val timestamp: Long = 0L
)

data class OverlayPreferences(
    val enabled: Boolean = true,
    val durationSeconds: Int = 5
)
