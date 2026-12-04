package com.ub.bazar.domain

import com.ub.bazar.data.ChatMessageEntity
import com.ub.bazar.data.ShoppingRequestEntity
import com.ub.bazar.data.SyncState

/** Why a cloud call failed. The engine decides what to do from [code], never from the message text. */
class SyncException(val code: Code, message: String) : Exception(message) {
    enum class Code {
        /** No internet or the server could not be reached. Never counts as a failed attempt. */
        NETWORK,
        /** This account is no longer a member of the group (removed, or the group was deleted). */
        NOT_MEMBER,
        /** The server refused the data. Retrying will not help. */
        REJECTED,
        /** Anything else; retried a limited number of times. */
        OTHER
    }
}

data class Fetched<T>(val items: List<T>, val cursor: Long)

/** What the engine needs from the local database. Implemented over Room on the phone and in memory in tests. */
interface LocalFamilyStore {
    suspend fun pendingMessages(): List<ChatMessageEntity>
    suspend fun pendingRequests(): List<ShoppingRequestEntity>
    suspend fun setMessageSync(id: String, state: String, attempts: Int, error: String?)
    suspend fun setRequestSync(id: String, state: String, attempts: Int, error: String?)
    /** Inserts only messages whose id is not stored yet. Returns how many were new. */
    suspend fun insertMessagesIfAbsent(messages: List<ChatMessageEntity>): Int
    suspend fun getRequest(id: String): ShoppingRequestEntity?
    suspend fun saveRequest(request: ShoppingRequestEntity)
    suspend fun cursor(name: String): Long
    suspend fun setCursor(name: String, value: Long)
}

/** What the engine needs from the cloud. Writes must be idempotent: the same id written twice is one document. */
interface RemoteFamilyStore {
    suspend fun pushMessage(message: ChatMessageEntity)
    suspend fun pushRequest(request: ShoppingRequestEntity)
    suspend fun fetchMessages(afterCursor: Long): Fetched<ChatMessageEntity>
    suspend fun fetchRequests(afterCursor: Long): Fetched<ShoppingRequestEntity>
    suspend fun memberUids(): Set<String>
}

data class SyncReport(
    val pushedMessages: Int = 0,
    val pushedRequests: Int = 0,
    val failedItems: Int = 0,
    val newMessages: Int = 0,
    val changedRequests: Int = 0,
    val offline: Boolean = false,
    val removedFromGroup: Boolean = false
)

object RequestMerge {
    /** The request to store after receiving [remote], or null to keep [local] unchanged. */
    fun resolve(local: ShoppingRequestEntity?, remote: ShoppingRequestEntity): ShoppingRequestEntity? {
        if (local == null) return remote.copy(syncState = SyncState.SENT, attempts = 0, lastError = null)
        val remoteIsNewer = when {
            remote.updatedAt > local.updatedAt -> true
            remote.updatedAt < local.updatedAt -> false
            else -> RequestRules.rank(remote.status) > RequestRules.rank(local.status)
        }
        if (!remoteIsNewer) return null
        // The remote copy wins, but the link to the local shopping item is local-only knowledge.
        return remote.copy(
            syncState = SyncState.SENT,
            attempts = 0,
            lastError = null,
            addedItemId = local.addedItemId
        )
    }
}

class SyncEngine(
    private val local: LocalFamilyStore,
    private val remote: RemoteFamilyStore,
    private val myUid: String,
    private val maxAttempts: Int = 8
) {
    companion object {
        const val MESSAGES_CURSOR = "messages"
        const val REQUESTS_CURSOR = "requests"
    }

    suspend fun syncOnce(): SyncReport {
        var report = SyncReport()
        var offline = false

        // 1. Push local changes oldest first. Offline never burns retry attempts.
        for (m in local.pendingMessages().sortedBy { it.createdAt }) {
            try {
                remote.pushMessage(m)
                local.setMessageSync(m.id, SyncState.SENT, m.attempts, null)
                report = report.copy(pushedMessages = report.pushedMessages + 1)
            } catch (e: SyncException) {
                when (e.code) {
                    SyncException.Code.NETWORK -> { offline = true; break }
                    SyncException.Code.NOT_MEMBER -> return report.copy(removedFromGroup = true)
                    SyncException.Code.REJECTED -> {
                        local.setMessageSync(m.id, SyncState.FAILED, m.attempts + 1, e.message)
                        report = report.copy(failedItems = report.failedItems + 1)
                    }
                    SyncException.Code.OTHER -> {
                        val attempts = m.attempts + 1
                        val state = if (attempts >= maxAttempts) SyncState.FAILED else SyncState.PENDING
                        local.setMessageSync(m.id, state, attempts, e.message)
                        if (state == SyncState.FAILED) report = report.copy(failedItems = report.failedItems + 1)
                    }
                }
            }
        }

        if (!offline) {
            for (r in local.pendingRequests().sortedBy { it.updatedAt }) {
                try {
                    remote.pushRequest(r)
                    local.setRequestSync(r.id, SyncState.SENT, r.attempts, null)
                    report = report.copy(pushedRequests = report.pushedRequests + 1)
                } catch (e: SyncException) {
                    when (e.code) {
                        SyncException.Code.NETWORK -> { offline = true; break }
                        SyncException.Code.NOT_MEMBER -> return report.copy(removedFromGroup = true)
                        SyncException.Code.REJECTED -> {
                            local.setRequestSync(r.id, SyncState.FAILED, r.attempts + 1, e.message)
                            report = report.copy(failedItems = report.failedItems + 1)
                        }
                        SyncException.Code.OTHER -> {
                            val attempts = r.attempts + 1
                            val state = if (attempts >= maxAttempts) SyncState.FAILED else SyncState.PENDING
                            local.setRequestSync(r.id, state, attempts, e.message)
                            if (state == SyncState.FAILED) report = report.copy(failedItems = report.failedItems + 1)
                        }
                    }
                }
            }
        }
        if (offline) return report.copy(offline = true)

        // 2. Pull what others sent. Duplicates are ignored by id, so overlapping pulls are harmless.
        try {
            val msgs = remote.fetchMessages(local.cursor(MESSAGES_CURSOR))
            val added = local.insertMessagesIfAbsent(msgs.items)
            local.setCursor(MESSAGES_CURSOR, maxOf(msgs.cursor, local.cursor(MESSAGES_CURSOR)))

            val reqs = remote.fetchRequests(local.cursor(REQUESTS_CURSOR))
            var changed = 0
            for (incoming in reqs.items) {
                val merged = RequestMerge.resolve(local.getRequest(incoming.id), incoming)
                if (merged != null) {
                    local.saveRequest(merged)
                    changed++
                }
            }
            local.setCursor(REQUESTS_CURSOR, maxOf(reqs.cursor, local.cursor(REQUESTS_CURSOR)))
            report = report.copy(newMessages = added, changedRequests = changed)

            // 3. Membership: if this account is gone from the group, the caller must wipe local family data.
            if (myUid !in remote.memberUids()) return report.copy(removedFromGroup = true)
        } catch (e: SyncException) {
            return when (e.code) {
                SyncException.Code.NETWORK -> report.copy(offline = true)
                SyncException.Code.NOT_MEMBER -> report.copy(removedFromGroup = true)
                else -> report
            }
        }
        return report
    }
}
