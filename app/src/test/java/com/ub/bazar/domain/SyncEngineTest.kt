package com.ub.bazar.domain

import com.ub.bazar.data.ChatMessageEntity
import com.ub.bazar.data.RequestStatus
import com.ub.bazar.data.ShoppingRequestEntity
import com.ub.bazar.data.SyncState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeLocal : LocalFamilyStore {
    val messages = LinkedHashMap<String, ChatMessageEntity>()
    val requests = LinkedHashMap<String, ShoppingRequestEntity>()
    val cursors = HashMap<String, Long>()

    override suspend fun pendingMessages() = messages.values.filter { it.syncState == SyncState.PENDING }
    override suspend fun pendingRequests() = requests.values.filter { it.syncState == SyncState.PENDING }
    override suspend fun setMessageSync(id: String, state: String, attempts: Int, error: String?) {
        messages[id] = messages.getValue(id).copy(syncState = state, attempts = attempts, lastError = error)
    }
    override suspend fun setRequestSync(id: String, state: String, attempts: Int, error: String?) {
        requests[id] = requests.getValue(id).copy(syncState = state, attempts = attempts, lastError = error)
    }
    override suspend fun insertMessagesIfAbsent(messages: List<ChatMessageEntity>): Int {
        var n = 0
        for (m in messages) if (!this.messages.containsKey(m.id)) { this.messages[m.id] = m; n++ }
        return n
    }
    override suspend fun getRequest(id: String) = requests[id]
    override suspend fun saveRequest(request: ShoppingRequestEntity) { requests[request.id] = request }
    override suspend fun cursor(name: String) = cursors[name] ?: 0L
    override suspend fun setCursor(name: String, value: Long) { cursors[name] = value }
}

private class FakeRemote : RemoteFamilyStore {
    var online = true
    var failMessageWith: SyncException? = null
    var failRequestWith: SyncException? = null
    var members = mutableSetOf("me", "dad")
    val messages = LinkedHashMap<String, Pair<Long, ChatMessageEntity>>()
    val requests = LinkedHashMap<String, Pair<Long, ShoppingRequestEntity>>()
    val pushOrder = mutableListOf<String>()
    var writeCount = 0
    private var seq = 0L

    private fun checkOnline() {
        if (!online) throw SyncException(SyncException.Code.NETWORK, "offline")
    }

    override suspend fun pushMessage(message: ChatMessageEntity) {
        checkOnline()
        failMessageWith?.let { throw it }
        writeCount++
        pushOrder.add(message.id)
        val old = messages[message.id]
        messages[message.id] = (old?.first ?: ++seq) to message.copy(syncState = SyncState.SENT)
    }

    override suspend fun pushRequest(request: ShoppingRequestEntity) {
        checkOnline()
        failRequestWith?.let { throw it }
        requests[request.id] = ++seq to request.copy(syncState = SyncState.SENT)
    }

    override suspend fun fetchMessages(afterCursor: Long): Fetched<ChatMessageEntity> {
        checkOnline()
        val fresh = messages.values.filter { it.first > afterCursor }
        return Fetched(fresh.map { it.second }, fresh.maxOfOrNull { it.first } ?: afterCursor)
    }

    override suspend fun fetchRequests(afterCursor: Long): Fetched<ShoppingRequestEntity> {
        checkOnline()
        val fresh = requests.values.filter { it.first > afterCursor }
        return Fetched(fresh.map { it.second }, fresh.maxOfOrNull { it.first } ?: afterCursor)
    }

    override suspend fun memberUids(): Set<String> {
        checkOnline()
        return members
    }

    /** A message sent by someone else directly into the cloud. */
    fun inject(id: String, from: String, at: Long) {
        messages[id] = ++seq to ChatMessageEntity(id, "g1", from, "Dad", "hello $id", at, syncState = SyncState.SENT)
    }
}

class SyncEngineTest {

    private fun msg(id: String, at: Long) = ChatMessageEntity(id, "g1", "me", "Me", "text $id", at)

    private fun req(id: String, status: String = RequestStatus.REQUESTED, updated: Long = 100, state: String = SyncState.PENDING) =
        ShoppingRequestEntity(id, "g1", "me", "Me", "আলু", 2000, Units.KG, "", status, 100, updated, state)

    private fun setup(): Triple<FakeLocal, FakeRemote, SyncEngine> {
        val l = FakeLocal()
        val r = FakeRemote()
        return Triple(l, r, SyncEngine(l, r, "me", maxAttempts = 3))
    }

    @Test
    fun offline_messagesStayPending_andNothingIsLost_orCountedAsAttempts() {
        val (l, r, e) = setup()
        r.online = false
        l.messages["a"] = msg("a", 1)
        val report = runSuspend { e.syncOnce() }
        assertTrue(report.offline)
        assertEquals(SyncState.PENDING, l.messages.getValue("a").syncState)
        assertEquals(0, l.messages.getValue("a").attempts)
        assertEquals(0, r.messages.size)
    }

    @Test
    fun afterReconnect_messageIsSentExactlyOnce_andNeverRepushed() {
        val (l, r, e) = setup()
        r.online = false
        l.messages["a"] = msg("a", 1)
        runSuspend { e.syncOnce() }
        r.online = true
        val first = runSuspend { e.syncOnce() }
        assertEquals(1, first.pushedMessages)
        assertEquals(SyncState.SENT, l.messages.getValue("a").syncState)
        runSuspend { e.syncOnce() }
        runSuspend { e.syncOnce() }
        assertEquals(1, r.writeCount)
        assertEquals(1, r.messages.size)
        assertEquals(1, l.messages.size)
    }

    @Test
    fun messagesArePushedOldestFirst() {
        val (l, _, e) = setup()
        l.messages["c"] = msg("c", 30)
        l.messages["a"] = msg("a", 10)
        l.messages["b"] = msg("b", 20)
        val remote = FakeRemote()
        runSuspend { SyncEngine(l, remote, "me").syncOnce() }
        assertEquals(listOf("a", "b", "c"), remote.pushOrder)
    }

    @Test
    fun incomingMessages_areStoredOnce_evenWhenDeliveredAgain() {
        val (l, r, e) = setup()
        r.inject("x1", "dad", 5)
        r.inject("x2", "dad", 6)
        val first = runSuspend { e.syncOnce() }
        assertEquals(2, first.newMessages)
        // Force the same documents to be fetched again.
        l.cursors.clear()
        val second = runSuspend { e.syncOnce() }
        assertEquals(0, second.newMessages)
        assertEquals(2, l.messages.size)
    }

    @Test
    fun ownMessageEchoedBackFromCloud_isNotDuplicated() {
        val (l, r, e) = setup()
        l.messages["a"] = msg("a", 1)
        runSuspend { e.syncOnce() }
        l.cursors.clear()
        runSuspend { e.syncOnce() }
        assertEquals(1, l.messages.size)
    }

    @Test
    fun transientFailure_countsAttempts_thenMarksFailed() {
        val (l, r, e) = setup()
        r.failMessageWith = SyncException(SyncException.Code.OTHER, "boom")
        l.messages["a"] = msg("a", 1)
        runSuspend { e.syncOnce() }
        assertEquals(SyncState.PENDING, l.messages.getValue("a").syncState)
        assertEquals(1, l.messages.getValue("a").attempts)
        runSuspend { e.syncOnce() }
        val last = runSuspend { e.syncOnce() }
        assertEquals(SyncState.FAILED, l.messages.getValue("a").syncState)
        assertEquals(3, l.messages.getValue("a").attempts)
        assertEquals(1, last.failedItems)
        // A failed message is not retried forever.
        r.failMessageWith = null
        runSuspend { e.syncOnce() }
        assertEquals(0, r.messages.size)
    }

    @Test
    fun rejectedMessage_failsImmediately_andOthersStillSend() {
        val (l, r, e) = setup()
        l.messages["bad"] = msg("bad", 1)
        l.messages["good"] = msg("good", 2)
        // Reject only the first push.
        val rejecting = object : RemoteFamilyStore by r {
            override suspend fun pushMessage(message: ChatMessageEntity) {
                if (message.id == "bad") throw SyncException(SyncException.Code.REJECTED, "no")
                r.pushMessage(message)
            }
        }
        val report = runSuspend { SyncEngine(l, rejecting, "me").syncOnce() }
        assertEquals(SyncState.FAILED, l.messages.getValue("bad").syncState)
        assertEquals(SyncState.SENT, l.messages.getValue("good").syncState)
        assertEquals(1, report.failedItems)
    }

    @Test
    fun notMemberOnPush_reportsRemoval() {
        val (l, r, e) = setup()
        r.failMessageWith = SyncException(SyncException.Code.NOT_MEMBER, "denied")
        l.messages["a"] = msg("a", 1)
        assertTrue(runSuspend { e.syncOnce() }.removedFromGroup)
    }

    @Test
    fun removedMember_isDetectedAfterPull() {
        val (_, r, e) = setup()
        r.members = mutableSetOf("dad")
        assertTrue(runSuspend { e.syncOnce() }.removedFromGroup)
    }

    @Test
    fun deletedGroup_isDetected() {
        val (_, r, e) = setup()
        r.members = mutableSetOf()
        assertTrue(runSuspend { e.syncOnce() }.removedFromGroup)
    }

    @Test
    fun stillAMember_isNotReportedRemoved() {
        val (_, _, e) = setup()
        assertFalse(runSuspend { e.syncOnce() }.removedFromGroup)
    }

    // ---- request conflict handling ----

    @Test
    fun newerRemoteStatus_winsAndKeepsLocalItemLink() {
        val local = req("r1", RequestStatus.ADDED, updated = 100, state = SyncState.SENT).copy(addedItemId = "item-9")
        val remote = req("r1", RequestStatus.PURCHASED, updated = 200, state = SyncState.SENT)
        val merged = RequestMerge.resolve(local, remote)!!
        assertEquals(RequestStatus.PURCHASED, merged.status)
        assertEquals("item-9", merged.addedItemId)
    }

    @Test
    fun staleRemote_neverOverwritesNewerLocalData() {
        val local = req("r1", RequestStatus.ADDED, updated = 300, state = SyncState.PENDING)
        val remote = req("r1", RequestStatus.REQUESTED, updated = 100, state = SyncState.SENT)
        assertNull(RequestMerge.resolve(local, remote))
    }

    @Test
    fun sameTimestamp_higherStatusRankWins() {
        val local = req("r1", RequestStatus.REQUESTED, updated = 100, state = SyncState.SENT)
        val remote = req("r1", RequestStatus.ADDED, updated = 100, state = SyncState.SENT)
        assertEquals(RequestStatus.ADDED, RequestMerge.resolve(local, remote)!!.status)
        assertNull(RequestMerge.resolve(remote, local))
    }

    @Test
    fun unknownRequest_isInserted_asSent() {
        val merged = RequestMerge.resolve(null, req("new"))!!
        assertEquals(SyncState.SENT, merged.syncState)
    }

    @Test
    fun pendingLocalRequestChange_isPushed_andPullDoesNotRevertIt() {
        val (l, r, e) = setup()
        l.requests["r1"] = req("r1", RequestStatus.ADDED, updated = 500)
        runSuspend { e.syncOnce() }
        assertEquals(RequestStatus.ADDED, r.requests.getValue("r1").second.status)
        assertEquals(RequestStatus.ADDED, l.requests.getValue("r1").status)
        assertEquals(SyncState.SENT, l.requests.getValue("r1").syncState)
    }
}
