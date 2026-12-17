package com.youandme.app.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.youandme.app.model.ChatMessage
import com.youandme.app.model.CoupleProfile
import com.youandme.app.model.PuzzleSessionState
import com.youandme.app.model.VaultMediaItem
import com.youandme.app.model.VaultNote
import com.youandme.app.model.WatchHistoryItem
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom

class CoupleHubRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseDatabase = FirebaseDatabase.getInstance()
) {
    private val usersRef = db.getReference("users")
    private val linkCodesRef = db.getReference("coupleLinks")
    private val couplesRef = db.getReference("couples")
    private val random = SecureRandom()
    private val codeChars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    suspend fun ensureUid(): String {
        auth.currentUser?.uid?.let { return it }
        return auth.signInAnonymously().await().user?.uid
            ?: throw IllegalStateException("Authentication failed")
    }

    suspend fun syncMyProfile(name: String, bio: String): CoupleProfile {
        val uid = ensureUid()
        val snap = usersRef.child(uid).get().await()
        val existing = snap.getValue(CoupleProfile::class.java)
        val linkCode = existing?.linkCode?.ifBlank { null } ?: generateCode().also { code ->
            linkCodesRef.child(code).setValue(uid).await()
        }
        val pairId = existing?.couplePairId?.ifBlank { null } ?: "solo_$uid"

        val updated = CoupleProfile(
            uid = uid,
            name = name.ifBlank { existing?.name ?: "Me" },
            bio = bio.ifBlank { existing?.bio ?: "" },
            linkCode = linkCode,
            partnerUid = existing?.partnerUid ?: "",
            partnerName = existing?.partnerName ?: "",
            couplePairId = pairId,
            online = true,
            lastSeen = System.currentTimeMillis()
        )
        usersRef.child(uid).setValue(updated).await()
        usersRef.child(uid).child("online").onDisconnect().setValue(false)
        return updated
    }

    suspend fun linkWithPartnerCode(rawCode: String, myName: String): Result<CoupleProfile> = runCatching {
        val myUid = ensureUid()
        val code = rawCode.trim().uppercase().filter { it.isLetterOrDigit() }.take(6)
        require(code.length == 6) { "Enter a valid 6-character Partner Code." }

        val targetUid = linkCodesRef.child(code).get().await().getValue(String::class.java)
            ?: throw IllegalArgumentException("Partner code not found.")
        require(targetUid != myUid) { "You cannot link your own code!" }

        val partnerSnap = usersRef.child(targetUid).get().await()
        val partnerProfile = partnerSnap.getValue(CoupleProfile::class.java)
            ?: CoupleProfile(uid = targetUid, name = "My Love")

        val pairId = listOf(myUid, targetUid).sorted().joinToString("_")
        val cleanMyName = myName.ifBlank { "My Love" }

        usersRef.child(myUid).updateChildren(
            mapOf(
                "name" to cleanMyName,
                "partnerUid" to targetUid,
                "partnerName" to partnerProfile.name.ifBlank { "My Love" },
                "couplePairId" to pairId
            )
        ).await()

        usersRef.child(targetUid).updateChildren(
            mapOf(
                "partnerUid" to myUid,
                "partnerName" to cleanMyName,
                "couplePairId" to pairId
            )
        ).await()

        usersRef.child(myUid).get().await().getValue(CoupleProfile::class.java)
            ?: throw IllegalStateException("Failed to read updated profile")
    }

    fun observeMyProfile(uid: String): Flow<CoupleProfile?> = callbackFlow {
        val ref = usersRef.child(uid)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend(snapshot.getValue(CoupleProfile::class.java))
            }

            override fun onCancelled(error: DatabaseError) {}
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    suspend fun setMyAvatar(uid: String, base64: String) {
        usersRef.root.child("avatars").child(uid).setValue(base64).await()
    }

    fun observeAvatar(uid: String): Flow<String> = callbackFlow {
        val ref = usersRef.root.child("avatars").child(uid)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend(runCatching { snapshot.getValue(String::class.java) }.getOrNull() ?: "")
            }
            override fun onCancelled(error: DatabaseError) {}
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    fun observeDirectMessages(pairId: String): Flow<List<ChatMessage>> = callbackFlow {
        val ref = couplesRef.child(pairId).child("directChat").limitToLast(200)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend(snapshot.children.mapNotNull { it.getValue(ChatMessage::class.java) })
            }

            override fun onCancelled(error: DatabaseError) {}
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    suspend fun sendDirectMessage(
        pairId: String,
        senderName: String,
        text: String,
        isSticker: Boolean = false,
        stickerTitle: String = "",
        stickerImageBase64: String = "",
        replyTo: ChatMessage? = null
    ) {
        val uid = auth.currentUser?.uid ?: return
        val ref = couplesRef.child(pairId).child("directChat").push()
        val msg = ChatMessage(
            id = ref.key ?: return,
            senderUid = uid,
            senderName = senderName,
            text = text.trim(),
            timestamp = System.currentTimeMillis(),
            isSticker = isSticker,
            stickerTitle = stickerTitle,
            stickerImageBase64 = stickerImageBase64,
            replyToId = replyTo?.id ?: "",
            replyToSender = replyTo?.senderName ?: "",
            replyToText = replyTo?.text ?: ""
        )
        ref.setValue(msg).await()
    }

    suspend fun reactToDirectMessage(pairId: String, messageId: String, emoji: String) {
        val uid = auth.currentUser?.uid ?: return
        couplesRef.child(pairId).child("directChat").child(messageId)
            .child("reactions").child(uid).setValue(emoji).await()
    }

    fun observeVaultNotes(pairId: String): Flow<List<VaultNote>> = callbackFlow {
        val ref = couplesRef.child(pairId).child("vaultNotes")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val list = snapshot.children.mapNotNull { it.getValue(VaultNote::class.java) }
                    .sortedByDescending { it.timestamp }
                trySend(list)
            }

            override fun onCancelled(error: DatabaseError) {}
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    suspend fun addVaultNote(
        pairId: String,
        authorName: String,
        title: String,
        body: String,
        dateLabel: String
    ) {
        val uid = auth.currentUser?.uid ?: return
        val ref = couplesRef.child(pairId).child("vaultNotes").push()
        val note = VaultNote(
            id = ref.key ?: return,
            authorUid = uid,
            authorName = authorName,
            title = title.trim(),
            body = body.trim(),
            dateLabel = dateLabel.ifBlank { "Forever ❤️" },
            timestamp = System.currentTimeMillis()
        )
        ref.setValue(note).await()
    }

    fun observeVaultMedia(pairId: String): Flow<List<VaultMediaItem>> = callbackFlow {
        val ref = couplesRef.child(pairId).child("vaultMedia")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val list = snapshot.children.mapNotNull { it.getValue(VaultMediaItem::class.java) }
                    .sortedByDescending { it.timestamp }
                trySend(list)
            }

            override fun onCancelled(error: DatabaseError) {}
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    suspend fun addVaultMedia(
        pairId: String,
        authorName: String,
        mediaType: String,
        caption: String,
        base64Data: String,
        mimeType: String
    ) {
        val uid = auth.currentUser?.uid ?: return
        val ref = couplesRef.child(pairId).child("vaultMedia").push()
        val item = VaultMediaItem(
            id = ref.key ?: return,
            authorUid = uid,
            authorName = authorName,
            mediaType = mediaType,
            caption = caption.trim(),
            base64Data = base64Data,
            mimeType = mimeType,
            timestamp = System.currentTimeMillis()
        )
        ref.setValue(item).await()
    }

    fun observeWatchHistory(pairId: String): Flow<List<WatchHistoryItem>> = callbackFlow {
        val ref = couplesRef.child(pairId).child("watchHistory").limitToLast(50)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val list = snapshot.children.mapNotNull { it.getValue(WatchHistoryItem::class.java) }
                    .sortedByDescending { it.timestamp }
                trySend(list)
            }

            override fun onCancelled(error: DatabaseError) {}
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    suspend fun recordWatchHistory(
        pairId: String,
        title: String,
        sourceType: String,
        watchedWith: String
    ) {
        if (title.isBlank()) return
        val ref = couplesRef.child(pairId).child("watchHistory").push()
        val item = WatchHistoryItem(
            id = ref.key ?: return,
            title = title,
            sourceType = sourceType,
            watchedWith = watchedWith.ifBlank { "My Partner" },
            timestamp = System.currentTimeMillis()
        )
        ref.setValue(item).await()
    }

    fun observePuzzleState(pairId: String): Flow<PuzzleSessionState> = callbackFlow {
        val ref = couplesRef.child(pairId).child("puzzle")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                // Purana/kharab data ho to crash ki jagah saaf karke naye sire se shuru
                val state = runCatching { snapshot.getValue(PuzzleSessionState::class.java) }
                    .getOrElse { ref.removeValue(); null } ?: PuzzleSessionState()
                trySend(state)
            }

            override fun onCancelled(error: DatabaseError) {}
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    suspend fun updatePuzzleState(pairId: String, state: PuzzleSessionState) {
        couplesRef.child(pairId).child("puzzle")
            .setValue(state.copy(updatedAt = System.currentTimeMillis()))
            .await()
    }

    suspend fun movePuzzlePieces(pairId: String, positions: Map<String, String>, draggingBy: String) {
        val updates = HashMap<String, Any?>()
        positions.forEach { (idx, pos) ->
            updates["piecePositions/$idx"] = pos
            updates["draggingBy/$idx"] = if (draggingBy.isBlank()) null else draggingBy
        }
        couplesRef.child(pairId).child("puzzle").updateChildren(updates).await()
    }

    private fun generateCode(): String =
        (1..6).map { codeChars[random.nextInt(codeChars.length)] }.joinToString("")
}
