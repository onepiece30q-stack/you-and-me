package com.youandme.app.streaming

import com.google.firebase.database.ChildEventListener
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import org.webrtc.IceCandidate
import org.webrtc.SessionDescription

class WebRtcSignalingClient(
    private val roomId: String,
    db: FirebaseDatabase = FirebaseDatabase.getInstance()
) {
    private val signalingRef = db.getReference("rooms").child(roomId).child("signaling")

    suspend fun clearSignaling() {
        signalingRef.removeValue().await()
    }

    suspend fun sendOffer(sdp: SessionDescription) {
        val map = mapOf(
            "type" to sdp.type.canonicalForm(),
            "sdp" to sdp.description
        )
        signalingRef.child("offer").setValue(map).await()
    }

    suspend fun sendAnswer(sdp: SessionDescription) {
        val map = mapOf(
            "type" to sdp.type.canonicalForm(),
            "sdp" to sdp.description
        )
        signalingRef.child("answer").setValue(map).await()
    }

    suspend fun sendIceCandidate(isHost: Boolean, candidate: IceCandidate) {
        val node = if (isHost) "hostCandidates" else "guestCandidates"
        val map = mapOf(
            "sdpMid" to candidate.sdpMid,
            "sdpMLineIndex" to candidate.sdpMLineIndex,
            "sdp" to candidate.sdp
        )
        signalingRef.child(node).push().setValue(map).await()
    }

    fun observeOffer(): Flow<SessionDescription> = callbackFlow {
        val ref = signalingRef.child("offer")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val type = snapshot.child("type").getValue(String::class.java)
                val sdp = snapshot.child("sdp").getValue(String::class.java)
                if (!type.isNullOrEmpty() && !sdp.isNullOrEmpty()) {
                    trySend(SessionDescription(SessionDescription.Type.fromCanonicalForm(type), sdp))
                }
            }

            override fun onCancelled(error: DatabaseError) {}
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    fun observeAnswer(): Flow<SessionDescription> = callbackFlow {
        val ref = signalingRef.child("answer")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val type = snapshot.child("type").getValue(String::class.java)
                val sdp = snapshot.child("sdp").getValue(String::class.java)
                if (!type.isNullOrEmpty() && !sdp.isNullOrEmpty()) {
                    trySend(SessionDescription(SessionDescription.Type.fromCanonicalForm(type), sdp))
                }
            }

            override fun onCancelled(error: DatabaseError) {}
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    fun observeRemoteIceCandidates(listeningAsHost: Boolean): Flow<IceCandidate> = callbackFlow {
        val remoteNode = if (listeningAsHost) "guestCandidates" else "hostCandidates"
        val ref = signalingRef.child(remoteNode)
        val listener = object : ChildEventListener {
            override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                val sdpMid = snapshot.child("sdpMid").getValue(String::class.java) ?: return
                val mLine = snapshot.child("sdpMLineIndex").getValue(Int::class.java) ?: return
                val sdp = snapshot.child("sdp").getValue(String::class.java) ?: return
                trySend(IceCandidate(sdpMid, mLine, sdp))
            }

            override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) {}
            override fun onChildRemoved(snapshot: DataSnapshot) {}
            override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) {}
            override fun onCancelled(error: DatabaseError) {}
        }
        ref.addChildEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }
}