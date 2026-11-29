package com.bondhunet.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatDao {
    @Query("SELECT * FROM chats ORDER BY lastMessageAt DESC")
    fun observeChats(): Flow<List<Chat>>

    @Query("SELECT * FROM chats WHERE id = :id")
    suspend fun getChat(id: String): Chat?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(chat: Chat)

    @Query("UPDATE chats SET unreadCount = 0 WHERE id = :id")
    suspend fun markRead(id: String)

    @Query("DELETE FROM chats WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages WHERE chatId = :chatId ORDER BY createdAt ASC")
    fun observeMessages(chatId: String): Flow<List<Message>>

    @Query("SELECT * FROM messages WHERE chatId = :chatId AND bodyCipher LIKE '%' ORDER BY createdAt DESC LIMIT 1")
    suspend fun lastMessage(chatId: String): Message?

    @Query("SELECT * FROM messages WHERE id = :id")
    suspend fun getMessage(id: String): Message?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(message: Message)

    @Update
    suspend fun update(message: Message)

    @Query("UPDATE messages SET bodyCipher = :cipher, edited = 1 WHERE id = :id")
    suspend fun editBody(id: String, cipher: String)

    @Query("DELETE FROM messages WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT * FROM messages WHERE status = 'QUEUED' ORDER BY createdAt ASC")
    suspend fun queuedMessages(): List<Message>

    /**
     * Outgoing media messages whose local file still exists: re-registered
     * with the transfer service on app start / peer connect, so a photo
     * sent earlier stays fetchable after a restart.
     */
    @Query(
        "SELECT * FROM messages WHERE isOutgoing = 1 " +
            "AND type IN ('IMAGE', 'VIDEO', 'FILE') " +
            "AND attachmentPath IS NOT NULL ORDER BY createdAt ASC"
    )
    suspend fun outgoingMediaMessages(): List<Message>

    @Query("SELECT * FROM messages WHERE chatId = :chatId ORDER BY createdAt DESC LIMIT :limit")
    suspend fun recentMessages(chatId: String, limit: Int): List<Message>
}

@Dao
interface GroupDao {
    @Query("SELECT * FROM groups ORDER BY createdAt DESC")
    fun observeGroups(): Flow<List<Group>>

    @Query("SELECT * FROM groups WHERE id = :id")
    suspend fun getGroup(id: String): Group?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(group: Group)

    @Query("UPDATE groups SET announcement = :text WHERE id = :id")
    suspend fun setAnnouncement(id: String, text: String)

    @Query("UPDATE groups SET distanceThresholdMeters = :meters WHERE id = :id")
    suspend fun setThreshold(id: String, meters: Int)

    @Query("DELETE FROM groups WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface MemberDao {
    @Query("SELECT * FROM members WHERE groupId = :groupId ORDER BY displayName ASC")
    fun observeMembers(groupId: String): Flow<List<Member>>

    @Query("SELECT * FROM members ORDER BY displayName ASC")
    fun observeAllMembers(): Flow<List<Member>>

    @Query("SELECT * FROM members WHERE id = :id")
    suspend fun getMember(id: String): Member?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(member: Member)

    @Query("UPDATE members SET isBlocked = :blocked WHERE id = :id")
    suspend fun setBlocked(id: String, blocked: Boolean)

    @Query("UPDATE members SET isAdmin = :admin WHERE id = :id")
    suspend fun setAdmin(id: String, admin: Boolean)

    @Query("UPDATE members SET isOnline = :online, lastSeenAt = :seenAt, batteryLevel = :battery WHERE id = :id")
    suspend fun updatePresence(id: String, online: Boolean, seenAt: Long, battery: Int)

    @Query("DELETE FROM members WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface AlertDao {
    @Query("SELECT * FROM alert_history ORDER BY createdAt DESC LIMIT 200")
    fun observeAlerts(): Flow<List<AlertHistory>>

    @Insert
    suspend fun insert(alert: AlertHistory)

    @Query("DELETE FROM alert_history")
    suspend fun clearAll()
}

@Dao
interface SosDao {
    @Query("SELECT * FROM sos_events ORDER BY createdAt DESC LIMIT 100")
    fun observeSosEvents(): Flow<List<SosEvent>>

    @Insert
    suspend fun insert(event: SosEvent): Long

    @Query("UPDATE sos_events SET isActive = 0, cancelledAt = :at WHERE id = :id")
    suspend fun cancel(id: Long, at: Long)

    @Query("SELECT * FROM sos_events WHERE isActive = 1 ORDER BY createdAt DESC LIMIT 1")
    suspend fun activeSos(): SosEvent?
}

@Dao
interface LocationDao {
    @Query("SELECT * FROM location_points WHERE memberId = :memberId ORDER BY recordedAt DESC LIMIT 1")
    suspend fun lastPoint(memberId: String): LocationPoint?

    @Query("SELECT * FROM location_points WHERE memberId = :memberId ORDER BY recordedAt DESC LIMIT :limit")
    suspend fun recentPoints(memberId: String, limit: Int): List<LocationPoint>

    @Insert
    suspend fun insert(point: LocationPoint)

    @Query("DELETE FROM location_points WHERE recordedAt < :before")
    suspend fun pruneOlderThan(before: Long)
}
