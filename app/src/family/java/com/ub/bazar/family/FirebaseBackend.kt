package com.ub.bazar.family

import android.content.Context
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.ub.bazar.BuildConfig
import com.ub.bazar.data.ChatMessageEntity
import com.ub.bazar.data.MemberRole
import com.ub.bazar.data.RequestStatus
import com.ub.bazar.data.ShoppingRequestEntity
import com.ub.bazar.data.SyncState
import com.ub.bazar.domain.Fetched
import com.ub.bazar.domain.InviteCodes
import com.ub.bazar.domain.RemoteFamilyStore
import com.ub.bazar.domain.RequestRules
import com.ub.bazar.domain.SyncException
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Firebase implementation (anonymous Auth + Firestore). The only file family flavor adds besides the push service. */
class FirebaseBackend(private val context: Context) : FamilyBackend {

    private val app: FirebaseApp? = try { FirebaseApp.initializeApp(context) ?: FirebaseApp.getInstance() } catch (_: IllegalStateException) { null }

    override val isConfigured: Boolean get() = app != null
    override val unavailableReason: UnavailableReason? get() = if (app == null) UnavailableReason.NOT_CONFIGURED else null

    private val auth get() = FirebaseAuth.getInstance()
    private val db get() = FirebaseFirestore.getInstance()
    private val random = SecureRandom()

    private suspend fun <T> Task<T>.await2(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { cont.resume(it) }
        addOnFailureListener { cont.resumeWithException(it) }
        addOnCanceledListener { cont.cancel() }
    }

    private fun map(e: Throwable): SyncException = when (e) {
        is SyncException -> e
        is FirebaseNetworkException, is IOException -> SyncException(SyncException.Code.NETWORK, "offline")
        is FirebaseTooManyRequestsException -> SyncException(SyncException.Code.OTHER, "too many requests")
        is FirebaseFirestoreException -> when (e.code) {
            FirebaseFirestoreException.Code.UNAVAILABLE, FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
                SyncException(SyncException.Code.NETWORK, "offline")
            FirebaseFirestoreException.Code.PERMISSION_DENIED -> SyncException(SyncException.Code.NOT_MEMBER, "not a member or not allowed")
            FirebaseFirestoreException.Code.INVALID_ARGUMENT, FirebaseFirestoreException.Code.FAILED_PRECONDITION ->
                SyncException(SyncException.Code.REJECTED, "rejected")
            else -> SyncException(SyncException.Code.OTHER, e.code.name)
        }
        else -> SyncException(SyncException.Code.OTHER, e.javaClass.simpleName)
    }

    private suspend fun <T> call(block: suspend () -> T): T =
        try { block() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) { throw map(e) }

    override suspend fun myUid(): String = call {
        if (app == null) throw SyncException(SyncException.Code.REJECTED, "Firebase is not configured")
        auth.currentUser?.uid ?: auth.signInAnonymously().await2().user!!.uid
    }

    override fun store(groupId: String, myUid: String): RemoteFamilyStore = Store(groupId)

    private fun inviteCode(): String = InviteCodes.generate { random.nextInt(it) }

    override suspend fun createGroup(groupName: String, myName: String): RemoteGroup = call {
        val uid = myUid()
        val now = System.currentTimeMillis()
        val ref = db.collection("groups").document()
        val code = inviteCode()
        val expires = now + InviteCodes.VALID_DAYS * 24L * 3600_000L
        // Separate writes on purpose: each security rule can then see the previous one.
        ref.set(mapOf("name" to groupName, "ownerUid" to uid, "createdAt" to now, "inviteCode" to code, "inviteExpiresAt" to expires)).await2()
        ref.collection("members").document(uid).set(mapOf("name" to myName, "role" to MemberRole.OWNER, "joinedAt" to now)).await2()
        db.collection("invites").document(code).set(mapOf("groupId" to ref.id, "expiresAt" to expires)).await2()
        RemoteGroup(ref.id, groupName, uid, code, expires, now)
    }

    override suspend fun joinGroup(code: String, myName: String): RemoteGroup = call {
        val uid = myUid()
        val invite = db.collection("invites").document(code).get().await2()
        val gid = invite.getString("groupId") ?: throw SyncException(SyncException.Code.REJECTED, "invalid code")
        val expires = invite.getLong("expiresAt") ?: 0L
        if (expires <= System.currentTimeMillis()) throw SyncException(SyncException.Code.REJECTED, "expired")
        val ref = db.collection("groups").document(gid)
        ref.collection("members").document(uid)
            .set(mapOf("name" to myName, "role" to MemberRole.MEMBER, "joinedAt" to System.currentTimeMillis(), "inviteCode" to code)).await2()
        val g = ref.get().await2()
        RemoteGroup(
            gid, g.getString("name") ?: "", g.getString("ownerUid") ?: "", g.getString("inviteCode") ?: code,
            g.getLong("inviteExpiresAt") ?: expires, g.getLong("createdAt") ?: 0L
        )
    }

    override suspend fun members(groupId: String): List<RemoteMember> = call {
        db.collection("groups").document(groupId).collection("members").get().await2().documents.map {
            RemoteMember(it.id, it.getString("name") ?: "", it.getString("role") ?: MemberRole.MEMBER, it.getLong("joinedAt") ?: 0L)
        }
    }

    override suspend fun leaveGroup(groupId: String) = call {
        val uid = myUid()
        val ref = db.collection("groups").document(groupId)
        val group = ref.get().await2()
        if (group.getString("ownerUid") == uid) {
            // The owner leaving ends the group for everyone: all members are removed, others are then signed out on next sync.
            ref.collection("members").get().await2().documents.filter { it.id != uid }.forEach { it.reference.delete().await2() }
            group.getString("inviteCode")?.let { db.collection("invites").document(it).delete().await2() }
            ref.collection("members").document(uid).delete().await2()
            ref.delete().await2()
        } else {
            ref.collection("tokens").document(uid).delete().await2()
            ref.collection("members").document(uid).delete().await2()
        }
        Unit
    }

    override suspend fun removeMember(groupId: String, uid: String) = call {
        val ref = db.collection("groups").document(groupId)
        ref.collection("members").document(uid).delete().await2()
        Unit
    }

    override suspend fun newInvite(groupId: String): RemoteGroup = call {
        val ref = db.collection("groups").document(groupId)
        val old = ref.get().await2()
        val now = System.currentTimeMillis()
        val code = inviteCode()
        val expires = now + InviteCodes.VALID_DAYS * 24L * 3600_000L
        db.collection("invites").document(code).set(mapOf("groupId" to groupId, "expiresAt" to expires)).await2()
        ref.update(mapOf("inviteCode" to code, "inviteExpiresAt" to expires)).await2()
        old.getString("inviteCode")?.let { db.collection("invites").document(it).delete().await2() }
        RemoteGroup(groupId, old.getString("name") ?: "", old.getString("ownerUid") ?: "", code, expires, old.getLong("createdAt") ?: 0L)
    }

    override suspend fun registerPushToken(groupId: String, token: String) = call {
        val uid = myUid()
        db.collection("groups").document(groupId).collection("tokens").document(uid)
            .set(mapOf("token" to token, "updatedAt" to System.currentTimeMillis())).await2()
        Unit
    }

    override suspend fun notifyOthers(groupId: String, kind: String, senderName: String) {
        val relay = BuildConfig.PUSH_RELAY_URL
        if (relay.isBlank() || !relay.startsWith("https://")) return
        try {
            val idToken = auth.currentUser?.getIdToken(false)?.await2()?.token ?: return
            val body = org.json.JSONObject().put("groupId", groupId).put("kind", kind).put("senderName", senderName.take(30)).toString()
            withContext(Dispatchers.IO) {
                val c = URL(relay.trimEnd('/') + "/notify").openConnection() as HttpURLConnection
                try {
                    c.requestMethod = "POST"
                    c.connectTimeout = 8000; c.readTimeout = 8000
                    c.doOutput = true
                    c.setRequestProperty("Content-Type", "application/json")
                    c.setRequestProperty("Authorization", "Bearer $idToken")
                    c.outputStream.use { it.write(body.toByteArray()) }
                    c.responseCode // result is best effort; the message is already stored safely
                } finally {
                    c.disconnect()
                }
            }
        } catch (_: Exception) {
            // Push is a convenience. The message itself is already in Firestore.
        }
    }

    override suspend fun forgetMe() {
        try { auth.signOut() } catch (_: Exception) {}
    }

    private inner class Store(private val gid: String) : RemoteFamilyStore {
        private val group get() = db.collection("groups").document(gid)

        override suspend fun pushMessage(message: ChatMessageEntity) = call {
            group.collection("messages").document(message.id).set(
                mapOf(
                    "senderUid" to message.senderUid, "senderName" to message.senderName, "text" to message.text,
                    "createdAt" to message.createdAt, "replyToId" to message.replyToId, "kind" to message.kind,
                    "requestId" to message.requestId, "ts" to FieldValue.serverTimestamp()
                )
            ).await2()
            Unit
        }

        override suspend fun pushRequest(request: ShoppingRequestEntity) = call {
            val ref = group.collection("requests").document(request.id)
            db.runTransaction { tx ->
                val snap = tx.get(ref)
                if (!snap.exists()) {
                    tx.set(
                        ref,
                        mapOf(
                            "requesterUid" to request.requesterUid, "requesterName" to request.requesterName,
                            "productName" to request.productName, "quantityMilli" to request.quantityMilli, "unit" to request.unit,
                            "note" to request.note, "status" to request.status, "createdAt" to request.createdAt,
                            "updatedAt" to request.updatedAt, "ts" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    val remoteUpdated = snap.getLong("updatedAt") ?: 0L
                    val remoteStatus = snap.getString("status") ?: RequestStatus.REQUESTED
                    val localIsNewer = request.updatedAt > remoteUpdated ||
                        (request.updatedAt == remoteUpdated && RequestRules.rank(request.status) > RequestRules.rank(remoteStatus))
                    if (localIsNewer) {
                        tx.update(ref, mapOf("status" to request.status, "updatedAt" to request.updatedAt, "ts" to FieldValue.serverTimestamp()))
                    }
                }
                null
            }.await2()
            Unit
        }

        override suspend fun fetchMessages(afterCursor: Long): Fetched<ChatMessageEntity> = call {
            val snap = group.collection("messages").whereGreaterThan("ts", java.util.Date(afterCursor))
                .orderBy("ts", Query.Direction.ASCENDING).limit(200).get(Source.SERVER).await2()
            var cursor = afterCursor
            val items = snap.documents.mapNotNull { d ->
                val ts = d.getTimestamp("ts")?.toDate()?.time ?: return@mapNotNull null
                if (ts > cursor) cursor = ts
                ChatMessageEntity(
                    id = d.id, groupId = gid, senderUid = d.getString("senderUid") ?: return@mapNotNull null,
                    senderName = d.getString("senderName") ?: "", text = d.getString("text") ?: "",
                    createdAt = d.getLong("createdAt") ?: ts, replyToId = d.getString("replyToId"),
                    kind = d.getString("kind") ?: "TEXT", requestId = d.getString("requestId"), syncState = SyncState.SENT
                )
            }
            Fetched(items, cursor)
        }

        override suspend fun fetchRequests(afterCursor: Long): Fetched<ShoppingRequestEntity> = call {
            val snap = group.collection("requests").whereGreaterThan("ts", java.util.Date(afterCursor))
                .orderBy("ts", Query.Direction.ASCENDING).limit(200).get(Source.SERVER).await2()
            var cursor = afterCursor
            val items = snap.documents.mapNotNull { d ->
                val ts = d.getTimestamp("ts")?.toDate()?.time ?: return@mapNotNull null
                if (ts > cursor) cursor = ts
                ShoppingRequestEntity(
                    id = d.id, groupId = gid, requesterUid = d.getString("requesterUid") ?: return@mapNotNull null,
                    requesterName = d.getString("requesterName") ?: "", productName = d.getString("productName") ?: return@mapNotNull null,
                    quantityMilli = d.getLong("quantityMilli") ?: 1000L, unit = d.getString("unit") ?: "",
                    note = d.getString("note") ?: "", status = d.getString("status") ?: RequestStatus.REQUESTED,
                    createdAt = d.getLong("createdAt") ?: ts, updatedAt = d.getLong("updatedAt") ?: ts, syncState = SyncState.SENT
                )
            }
            Fetched(items, cursor)
        }

        override suspend fun memberUids(): Set<String> = call {
            group.collection("members").get(Source.SERVER).await2().documents.map { it.id }.toSet()
        }
    }
}
