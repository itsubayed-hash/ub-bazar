package com.ub.bazar.data

import com.ub.bazar.domain.LocalFamilyStore

/** The sync engine's view of the local database. */
class RoomFamilyStore(private val dao: FamilyDao, private val settings: SettingsRepository) : LocalFamilyStore {
    override suspend fun pendingMessages() = dao.pendingMessages()
    override suspend fun pendingRequests() = dao.pendingRequests()
    override suspend fun setMessageSync(id: String, state: String, attempts: Int, error: String?) =
        dao.setMessageSync(id, state, attempts, error)
    override suspend fun setRequestSync(id: String, state: String, attempts: Int, error: String?) =
        dao.setRequestSync(id, state, attempts, error)
    override suspend fun insertMessagesIfAbsent(messages: List<ChatMessageEntity>): Int =
        dao.insertMessagesIgnore(messages.map { it.copy(syncState = SyncState.SENT, attempts = 0, lastError = null) }).count { it != -1L }
    override suspend fun getRequest(id: String) = dao.getRequest(id)
    override suspend fun saveRequest(request: ShoppingRequestEntity) = dao.upsertRequest(request)
    override suspend fun cursor(name: String) = settings.cursor(name)
    override suspend fun setCursor(name: String, value: Long) = settings.setCursor(name, value)
}
