package com.youandme.app.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import com.youandme.app.model.ChatMessage
import com.youandme.app.model.PlaybackSyncState
import com.youandme.app.model.RoomData
import com.youandme.app.model.VibeEvent
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom

class RoomRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseDatabase = FirebaseDatabase.getInstance()
) {
    private val roomsRef = db.getReference("rooms")
    private val random = SecureRandom()
    private val codeChars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    suspend fun ensureSignedIn(): Result<String> = runCatching {
        val current = auth.currentUser
        if (current != null) {
            current.uid
        } else {
            val result = auth.signInAnonymously().await()
            result.user?.uid ?: throw IllegalStateException("Authentication failed")
        }
    }

    fun currentUid(): String? = auth.currentUser?.uid

    fun generateRoomCode(): String {
        return (1..6)
            .map { codeChars[random.nextInt(codeChars.length)] }
            .joinToString("")
    }

    suspend fun createRoom(hostName: String): Result<RoomData> = runCatching {
        val uid = ensureSignedIn().getOrThrow()
        var roomId = generateRoomCode()

        var attempts = 0
        while (roomsRef.child(roomId).get().await().exists() && attempts < 5) {
            roomId = generateRoomCode()
            attempts++
        }

        val cleanName = hostName.trim().ifEmpty { "Host" }
        val room = RoomData(
            roomId = roomId,
            hostUid = uid,
            hostName = cleanName,
            leaderUid = uid,
            hostOnline = true,
            createdAt = System.currentTimeMillis(),
            active = true
        )

        val roomRef = roomsRef.child(roomId)
        roomRef.setValue(room).await()
        roomRef.child("hostOnline").onDisconnect().setValue(false)
        room
    }

    suspend fun joinRoom(rawCode: String, guestName: String): Result<RoomData> = runCatching {
        val uid = ensureSignedIn().getOrThrow()
        val roomId = extractRoomCode(rawCode)
        require(roomId.length == 6) { "Please enter a valid 6-character room code." }

        val roomRef = roomsRef.child(roomId)
        val snapshot = roomRef.get().await()
        if (!snapshot.exists()) {
            throw IllegalArgumentException("Room not found. Check the code or link and try again.")
        }

        val room = snapshot.getValue(RoomData::class.java)
            ?: throw IllegalStateException("Corrupted room state.")

        if (!room.active) {
            throw IllegalStateException("This watch room has already ended.")
        }

        if (room.hostUid == uid) {
            roomRef.child("hostOnline").setValue(true).await()
            roomRef.child("hostOnline").onDisconnect().setValue(false)
            return@runCatching room.copy(hostOnline = true)
        }

        if (room.guestUid != null && room.guestUid != uid) {
            throw IllegalStateException("This private room already has two participants.")
        }

        val cleanGuestName = guestName.trim().ifEmpty { "Guest" }
        val updates = mapOf(
            "guestUid" to uid,
            "guestName" to cleanGuestName,
            "guestOnline" to true
        )
        roomRef.updateChildren(updates).await()
        roomRef.child("guestOnline").onDisconnect().setValue(false)

        room.copy(guestUid = uid, guestName = cleanGuestName, guestOnline = true)
    }

    suspend fun transferLeadership(roomId: String, newLeaderUid: String) {
        if (newLeaderUid.isBlank()) return
        roomsRef.child(roomId).child("leaderUid").setValue(newLeaderUid).await()
    }

    fun observeRoom(roomId: String): Flow<RoomData?> = callbackFlow {
        val ref = roomsRef.child(roomId)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend(snapshot.getValue(RoomData::class.java))
            }

            override fun onCancelled(error: DatabaseError) {
                close(error.toException())
            }
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    suspend fun updatePlaybackState(roomId: String, state: PlaybackSyncState) {
        val map = mapOf(
            "isPlaying" to state.isPlaying,
            "positionMs" to state.positionMs,
            "durationMs" to state.durationMs,
            "playbackSpeed" to state.playbackSpeed,
            "isBuffering" to state.isBuffering,
            "sequenceNumber" to state.sequenceNumber,
            "updatedAtServerMs" to ServerValue.TIMESTAMP,
            "updatedByUid" to state.updatedByUid,
            "action" to state.action
        )
        roomsRef.child(roomId).child("playback").setValue(map).await()
    }

    suspend fun updatePlaybackPosition(roomId: String, positionMs: Long, durationMs: Long) {
        val updates = mapOf<String, Any>("positionMs" to positionMs, "durationMs" to durationMs)
        roomsRef.child(roomId).child("playback").updateChildren(updates).await()
    }

    fun observePlaybackState(roomId: String): Flow<PlaybackSyncState> = callbackFlow {
        val ref = roomsRef.child(roomId).child("playback")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val state = snapshot.getValue(PlaybackSyncState::class.java)
                if (state != null) trySend(state)
            }

            override fun onCancelled(error: DatabaseError) {
                close(error.toException())
            }
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    suspend fun sendMessage(
        roomId: String,
        senderName: String,
        text: String,
        isReaction: Boolean = false,
        isSticker: Boolean = false,
        stickerTitle: String = "",
        stickerImageBase64: String = "",
        replyTo: ChatMessage? = null
    ) {
        val uid = currentUid() ?: return
        val msgRef = roomsRef.child(roomId).child("messages").push()
        val msg = ChatMessage(
            id = msgRef.key ?: return,
            senderUid = uid,
            senderName = senderName,
            text = text.trim(),
            timestamp = System.currentTimeMillis(),
            isReaction = isReaction,
            isSticker = isSticker,
            stickerTitle = stickerTitle,
            stickerImageBase64 = stickerImageBase64,
            replyToId = replyTo?.id ?: "",
            replyToSender = replyTo?.senderName ?: "",
            replyToText = replyTo?.text ?: ""
        )
        msgRef.setValue(msg).await()
    }

    suspend fun reactToMessage(roomId: String, messageId: String, emoji: String) {
        val uid = currentUid() ?: return
        roomsRef.child(roomId)
            .child("messages")
            .child(messageId)
            .child("reactions")
            .child(uid)
            .setValue(emoji)
            .await()
    }

    fun observeMessages(roomId: String): Flow<List<ChatMessage>> = callbackFlow {
        val ref = roomsRef.child(roomId).child("messages").limitToLast(150)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val list = snapshot.children.mapNotNull { it.getValue(ChatMessage::class.java) }
                trySend(list)
            }

            override fun onCancelled(error: DatabaseError) {
                close(error.toException())
            }
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    suspend fun sendVibe(roomId: String, senderName: String, type: String, emoji: String) {
        val uid = currentUid() ?: return
        val vibeRef = roomsRef.child(roomId).child("vibes").push()
        val vibe = VibeEvent(
            id = vibeRef.key ?: return,
            senderUid = uid,
            senderName = senderName,
            type = type,
            emoji = emoji,
            timestamp = System.currentTimeMillis()
        )
        vibeRef.setValue(vibe).await()
    }

    fun observeVibes(roomId: String): Flow<VibeEvent> = callbackFlow {
        val ref = roomsRef.child(roomId).child("vibes").limitToLast(1)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val last = snapshot.children.lastOrNull()?.getValue(VibeEvent::class.java)
                if (last != null) trySend(last)
            }

            override fun onCancelled(error: DatabaseError) {}
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    suspend fun updateRoomMediaMetadata(
        roomId: String,
        sourceType: String,
        title: String,
        onlineUrl: String = "",
        durationMs: Long = 0L
    ) {
        val updates = mapOf(
            "sourceType" to sourceType,
            "videoTitle" to title,
            "onlineUrl" to onlineUrl,
            "durationMs" to durationMs
        )
        roomsRef.child(roomId).updateChildren(updates).await()
    }

    suspend fun leaveOrEndRoom(roomId: String, isHost: Boolean) {
        val roomRef = roomsRef.child(roomId)
        if (isHost) {
            roomRef.updateChildren(
                mapOf(
                    "active" to false,
                    "hostOnline" to false
                )
            ).await()
        } else {
            roomRef.updateChildren(
                mapOf(
                    "guestOnline" to false
                )
            ).await()
        }
    }

    companion object {
        fun extractRoomCode(input: String): String {
            val trimmed = input.trim().uppercase()
            if (trimmed.contains("JOIN/")) {
                return trimmed.substringAfterLast("JOIN/").filter { it.isLetterOrDigit() }.take(6)
            }
            return trimmed.filter { it.isLetterOrDigit() }.take(6)
        }
    }
}
