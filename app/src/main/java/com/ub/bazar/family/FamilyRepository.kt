package com.ub.bazar.family

import androidx.room.withTransaction
import com.ub.bazar.data.AppDatabase
import com.ub.bazar.data.ChatMessageEntity
import com.ub.bazar.data.FamilyGroupEntity
import com.ub.bazar.data.FamilyMemberEntity
import com.ub.bazar.data.MemberRole
import com.ub.bazar.data.MessageKind
import com.ub.bazar.data.RequestStatus
import com.ub.bazar.data.RoomFamilyStore
import com.ub.bazar.data.SettingsRepository
import com.ub.bazar.data.ShoppingRepository
import com.ub.bazar.data.ShoppingRequestEntity
import com.ub.bazar.data.SyncState
import com.ub.bazar.domain.AddOutcome
import com.ub.bazar.domain.Categories
import com.ub.bazar.domain.InviteCodes
import com.ub.bazar.domain.Limits
import com.ub.bazar.domain.RequestRules
import com.ub.bazar.domain.SyncEngine
import com.ub.bazar.domain.SyncException
import com.ub.bazar.domain.SyncReport
import com.ub.bazar.domain.Validation
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

sealed interface FamilyResult {
    data object Ok : FamilyResult
    data class Added(val itemId: String) : FamilyResult
    data object AlreadyAdded : FamilyResult
    data object Invalid : FamilyResult
    data object NotAllowed : FamilyResult
    data object InvalidCode : FamilyResult
    data object Offline : FamilyResult
    data class Failed(val code: SyncException.Code) : FamilyResult
}

class FamilyRepository(
    private val db: AppDatabase,
    private val settings: SettingsRepository,
    private val shopping: ShoppingRepository,
    val backend: FamilyBackend
) {
    private val dao = db.familyDao()
    private val syncLock = Mutex()

    fun observeGroup(): Flow<FamilyGroupEntity?> = dao.observeGroup()

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeMembers(): Flow<List<FamilyMemberEntity>> =
        dao.observeGroup().flatMapLatest { g -> if (g == null) flowOf(emptyList()) else dao.observeMembers(g.id) }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeMessages(): Flow<List<ChatMessageEntity>> =
        dao.observeGroup().flatMapLatest { g -> if (g == null) flowOf(emptyList()) else dao.observeMessages(g.id) }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeRequests(): Flow<List<ShoppingRequestEntity>> =
        dao.observeGroup().flatMapLatest { g -> if (g == null) flowOf(emptyList()) else dao.observeRequests(g.id) }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeUnread(myUid: String): Flow<Int> =
        dao.observeGroup().flatMapLatest { g ->
            if (g == null) flowOf(0)
            else kotlinx.coroutines.flow.flow {
                settings.lastRead(g.id).collect { last -> emit(last) }
            }.flatMapLatest { last -> dao.observeUnread(g.id, last, myUid) }
        }

    suspend fun markRead() {
        val g = dao.getGroup() ?: return
        settings.markRead(g.id, System.currentTimeMillis())
    }

    private suspend fun <T> guarded(block: suspend () -> T): Pair<T?, FamilyResult?> =
        try {
            block() to null
        } catch (e: SyncException) {
            null to (if (e.code == SyncException.Code.NETWORK) FamilyResult.Offline else FamilyResult.Failed(e.code))
        }

    // ---- group management (these need the internet; everything after is offline-first)

    suspend fun createGroup(groupName: String, myName: String): FamilyResult {
        if (!Validation.isValidName(groupName) || !Validation.isValidName(myName)) return FamilyResult.Invalid
        if (dao.getGroup() != null) return FamilyResult.NotAllowed
        val (g, err) = guarded { backend.createGroup(Validation.cleanName(groupName), Validation.cleanName(myName)) }
        if (g == null) return err!!
        return saveGroup(g, myName)
    }

    suspend fun joinGroup(rawCode: String, myName: String): FamilyResult {
        val code = InviteCodes.normalize(rawCode)
        if (!InviteCodes.isValid(code)) return FamilyResult.InvalidCode
        if (!Validation.isValidName(myName)) return FamilyResult.Invalid
        if (dao.getGroup() != null) return FamilyResult.NotAllowed
        val (g, err) = guarded { backend.joinGroup(code, Validation.cleanName(myName)) }
        if (g == null) return if (err is FamilyResult.Failed) FamilyResult.InvalidCode else err!!
        return saveGroup(g, myName)
    }

    private suspend fun saveGroup(g: RemoteGroup, myName: String): FamilyResult {
        db.withTransaction {
            dao.upsertGroup(FamilyGroupEntity(g.id, g.name, g.ownerUid, g.inviteCode, g.inviteExpiresAt, g.createdAt))
        }
        settings.setProfileName(myName)
        refreshMembers()
        syncNow()
        return FamilyResult.Ok
    }

    suspend fun refreshMembers() {
        val g = dao.getGroup() ?: return
        try {
            val members = backend.members(g.id).map { FamilyMemberEntity("${g.id}:${it.uid}", g.id, it.uid, it.name, it.role, it.joinedAt) }
            dao.replaceMembers(g.id, members)
        } catch (_: SyncException) {
            // Keep the last known list while offline.
        }
    }

    suspend fun myUid(): String? = try { backend.myUid() } catch (_: SyncException) { null }

    suspend fun isOwner(): Boolean {
        val g = dao.getGroup() ?: return false
        return g.ownerUid == myUid()
    }

    suspend fun newInvite(): FamilyResult {
        val g = dao.getGroup() ?: return FamilyResult.NotAllowed
        if (g.ownerUid != myUid()) return FamilyResult.NotAllowed
        val (r, err) = guarded { backend.newInvite(g.id) }
        if (r == null) return err!!
        dao.upsertGroup(g.copy(inviteCode = r.inviteCode, inviteExpiresAt = r.inviteExpiresAt))
        return FamilyResult.Ok
    }

    suspend fun removeMember(uid: String): FamilyResult {
        val g = dao.getGroup() ?: return FamilyResult.NotAllowed
        if (g.ownerUid != myUid() || uid == g.ownerUid) return FamilyResult.NotAllowed
        val (_, err) = guarded { backend.removeMember(g.id, uid) }
        if (err != null) return err
        refreshMembers()
        return FamilyResult.Ok
    }

    /** Leaves the group. Local family data is removed even when the server could not be reached. */
    suspend fun leave(): FamilyResult {
        val g = dao.getGroup() ?: return FamilyResult.Ok
        val (_, err) = guarded { backend.leaveGroup(g.id) }
        wipeLocal()
        return err ?: FamilyResult.Ok
    }

    suspend fun wipeLocal() {
        db.withTransaction { dao.wipeFamily() }
        settings.clearFamilyState()
    }

    // ---- chat and requests: always saved locally first, then synced

    suspend fun sendMessage(text: String, myName: String): FamilyResult {
        val g = dao.getGroup() ?: return FamilyResult.NotAllowed
        if (!Validation.isValidMessage(text)) return FamilyResult.Invalid
        val clean = text.trim()
        val uid = myUid() ?: cachedUid(g)
        dao.insertMessagesIgnore(
            listOf(
                ChatMessageEntity(
                    id = UUID.randomUUID().toString(), groupId = g.id, senderUid = uid, senderName = myName,
                    text = clean, createdAt = System.currentTimeMillis()
                )
            )
        )
        return FamilyResult.Ok
    }

    suspend fun createRequest(product: String, quantityMilli: Long, unit: String, note: String, myName: String): FamilyResult {
        val g = dao.getGroup() ?: return FamilyResult.NotAllowed
        if (!Validation.isValidName(product) || !Validation.isValidQuantity(quantityMilli)) return FamilyResult.Invalid
        val uid = myUid() ?: cachedUid(g)
        val now = System.currentTimeMillis()
        val req = ShoppingRequestEntity(
            id = UUID.randomUUID().toString(), groupId = g.id, requesterUid = uid, requesterName = myName,
            productName = Validation.cleanName(product), quantityMilli = quantityMilli, unit = unit,
            note = note.trim().take(Limits.MAX_NOTE), status = RequestStatus.REQUESTED, createdAt = now, updatedAt = now
        )
        db.withTransaction {
            dao.upsertRequest(req)
            dao.insertMessagesIgnore(
                listOf(
                    ChatMessageEntity(
                        id = UUID.randomUUID().toString(), groupId = g.id, senderUid = uid, senderName = myName,
                        text = req.productName, createdAt = now, kind = MessageKind.REQUEST, requestId = req.id
                    )
                )
            )
        }
        return FamilyResult.Ok
    }

    private suspend fun cachedUid(g: FamilyGroupEntity): String =
        dao.getMembers(g.id).firstOrNull { it.name.isNotEmpty() && it.role == MemberRole.OWNER }?.uid ?: ""

    /** Changes a request's status if the move is allowed (for example Requested -> Unavailable). */
    suspend fun setStatus(request: ShoppingRequestEntity, status: String): FamilyResult {
        val current = dao.getRequest(request.id) ?: return FamilyResult.Invalid
        if (!RequestRules.canTransition(current.status, status)) return FamilyResult.NotAllowed
        dao.setRequestStatus(current.id, status, System.currentTimeMillis())
        return FamilyResult.Ok
    }

    /** "Add to shopping list". Safe to tap twice: the second tap changes nothing. */
    suspend fun addToList(requestId: String): FamilyResult {
        val request = dao.getRequest(requestId) ?: return FamilyResult.Invalid
        val session = shopping.activeSession()
        val items = shopping.itemsOfActive()
        val outcome = RequestRules.addToList(request, items, session.id, Categories.all.last(), UUID.randomUUID().toString(), System.currentTimeMillis())
        return when (outcome) {
            is AddOutcome.Added -> {
                db.withTransaction {
                    shopping.saveItem(outcome.item)
                    dao.setRequestItem(request.id, outcome.item.id)
                    if (request.status != RequestStatus.ADDED) dao.setRequestStatus(request.id, RequestStatus.ADDED, System.currentTimeMillis())
                }
                FamilyResult.Added(outcome.item.id)
            }
            is AddOutcome.AlreadyAdded -> FamilyResult.AlreadyAdded
            is AddOutcome.Rejected -> FamilyResult.NotAllowed
        }
    }

    /** Called when the linked shopping item is bought. Moves the request to Purchased and returns it for the "tell them" prompt. */
    suspend fun onItemPurchased(requestId: String): ShoppingRequestEntity? {
        val r = dao.getRequest(requestId) ?: return null
        if (r.status == RequestStatus.PURCHASED) return null
        if (!RequestRules.canTransition(r.status, RequestStatus.PURCHASED)) return null
        dao.setRequestStatus(r.id, RequestStatus.PURCHASED, System.currentTimeMillis())
        return dao.getRequest(requestId)
    }

    /** If the bought item is un-ticked again the request goes back to "added". */
    suspend fun onItemUnpurchased(requestId: String) {
        val r = dao.getRequest(requestId) ?: return
        if (r.status == RequestStatus.PURCHASED) dao.setRequestStatus(r.id, RequestStatus.ADDED, System.currentTimeMillis())
    }

    // ---- sync

    /** One full round. Safe to call from anywhere at any time; concurrent calls are serialised. */
    suspend fun syncNow(): SyncReport = syncLock.withLock {
        val g = dao.getGroup() ?: return SyncReport()
        if (!backend.isConfigured) return SyncReport(offline = true)
        val uid = try { backend.myUid() } catch (e: SyncException) { return SyncReport(offline = e.code == SyncException.Code.NETWORK) }
        val engine = SyncEngine(RoomFamilyStore(dao, settings), backend.store(g.id, uid), uid)
        val report = engine.syncOnce()
        if (report.removedFromGroup) {
            wipeLocal()
        } else if (!report.offline) {
            refreshMembers()
            if (report.pushedMessages > 0 || report.pushedRequests > 0) {
                try { backend.notifyOthers(g.id, if (report.pushedMessages > 0) "message" else "request", settings.current().profileName) } catch (_: SyncException) {}
            }
        }
        report
    }

    suspend fun retryFailed() {
        dao.retryFailedMessages()
        syncNow()
    }

    suspend fun registerToken(token: String) {
        val g = dao.getGroup() ?: return
        try { backend.registerPushToken(g.id, token) } catch (_: SyncException) {}
    }
}
