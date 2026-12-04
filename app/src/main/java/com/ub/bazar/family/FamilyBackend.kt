package com.ub.bazar.family

import com.ub.bazar.domain.RemoteFamilyStore

data class RemoteGroup(
    val id: String,
    val name: String,
    val ownerUid: String,
    val inviteCode: String,
    val inviteExpiresAt: Long,
    val createdAt: Long
)

data class RemoteMember(val uid: String, val name: String, val role: String, val joinedAt: Long)

/**
 * Everything Family Connect needs from a cloud. The "family" build flavor implements it with Firebase;
 * the "local" flavor uses [UnavailableBackend] and the rest of the app works without any account.
 * All failures are reported as [com.ub.bazar.domain.SyncException].
 */
interface FamilyBackend {
    /** True only when this build contains a working cloud implementation AND the owner supplied its configuration. */
    val isConfigured: Boolean

    /** Why Family Connect is off, in plain words, shown on the Family tab. */
    val unavailableReason: UnavailableReason?

    suspend fun myUid(): String
    fun store(groupId: String, myUid: String): RemoteFamilyStore
    suspend fun createGroup(groupName: String, myName: String): RemoteGroup
    suspend fun joinGroup(code: String, myName: String): RemoteGroup
    suspend fun members(groupId: String): List<RemoteMember>
    suspend fun leaveGroup(groupId: String)
    suspend fun removeMember(groupId: String, uid: String)
    suspend fun newInvite(groupId: String): RemoteGroup
    /** Registers this phone for push notifications of the group. A no-op when pushes are not configured. */
    suspend fun registerPushToken(groupId: String, token: String)
    /** Asks the relay to notify the other members. Best effort; the app works without it. */
    suspend fun notifyOthers(groupId: String, kind: String, senderName: String)
    /** Deletes this account's server-side presence when the user deletes all data. Best effort. */
    suspend fun forgetMe()
}

enum class UnavailableReason {
    /** This is the "local" build, which has no cloud code at all. */
    LOCAL_BUILD,
    /** The "family" build was made without google-services.json. */
    NOT_CONFIGURED
}

object UnavailableBackend : FamilyBackend {
    override val isConfigured = false
    override val unavailableReason = UnavailableReason.LOCAL_BUILD

    private fun fail(): Nothing =
        throw com.ub.bazar.domain.SyncException(com.ub.bazar.domain.SyncException.Code.REJECTED, "Family Connect is not available in this build")

    override suspend fun myUid(): String = fail()
    override fun store(groupId: String, myUid: String): RemoteFamilyStore = fail()
    override suspend fun createGroup(groupName: String, myName: String): RemoteGroup = fail()
    override suspend fun joinGroup(code: String, myName: String): RemoteGroup = fail()
    override suspend fun members(groupId: String): List<RemoteMember> = fail()
    override suspend fun leaveGroup(groupId: String) = fail()
    override suspend fun removeMember(groupId: String, uid: String) = fail()
    override suspend fun newInvite(groupId: String): RemoteGroup = fail()
    override suspend fun registerPushToken(groupId: String, token: String) = Unit
    override suspend fun notifyOthers(groupId: String, kind: String, senderName: String) = Unit
    override suspend fun forgetMe() = Unit
}
