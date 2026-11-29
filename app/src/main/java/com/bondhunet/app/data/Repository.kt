package com.bondhunet.app.data

import java.util.UUID
import kotlinx.coroutines.flow.Flow

/**
 * Business logic over Room. Message text is encrypted before it is stored
 * and decrypted only when read back for the UI.
 */
class BondhuRepository(
    private val db: AppDatabase,
    private val crypto: CryptoManager
) {
    val chats: Flow<List<Chat>> = db.chatDao().observeChats()
    val groups: Flow<List<Group>> = db.groupDao().observeGroups()
    val alerts: Flow<List<AlertHistory>> = db.alertDao().observeAlerts()
    val sosEvents: Flow<List<SosEvent>> = db.sosDao().observeSosEvents()
    val allMembers: Flow<List<Member>> = db.memberDao().observeAllMembers()

    fun messages(chatId: String): Flow<List<Message>> = db.messageDao().observeMessages(chatId)
    fun members(groupId: String): Flow<List<Member>> = db.memberDao().observeMembers(groupId)

    fun decrypt(message: Message): String = crypto.decrypt(message.bodyCipher)

    suspend fun sendMessage(
        chatId: String,
        senderId: String,
        senderName: String,
        plainBody: String,
        type: MessageType = MessageType.TEXT,
        replyToId: String? = null,
        attachmentPath: String? = null,
        attachmentName: String? = null,
        attachmentSize: Long = 0L,
        /**
         * What is actually stored (encrypted) in the body. When set, the
         * chat-list preview still uses [plainBody], while the stored body
         * holds structured JSON — the file manifest for media messages, or
         * the coordinates for LOCATION messages (see MessagePayloads).
         */
        storedBody: String? = null
    ): Message {
        val msg = Message(
            id = UUID.randomUUID().toString(),
            chatId = chatId,
            senderId = senderId,
            senderName = senderName,
            bodyCipher = crypto.encrypt(storedBody ?: plainBody),
            type = type.name,
            status = MessageStatus.QUEUED.name,
            replyToId = replyToId,
            attachmentPath = attachmentPath,
            attachmentName = attachmentName,
            attachmentSize = attachmentSize,
            isOutgoing = true
        )
        db.messageDao().insert(msg)
        db.chatDao().getChat(chatId)?.let { chat ->
            db.chatDao().upsert(chat.copy(lastMessagePreview = plainBody.take(80), lastMessageAt = msg.createdAt))
        }
        return msg
    }

    suspend fun receiveMessage(
        chatId: String,
        chatName: String,
        senderId: String,
        senderName: String,
        plainBody: String,
        type: MessageType = MessageType.TEXT,
        isGroup: Boolean = false,
        /** Preview shown in the chat list (defaults to the body itself). */
        previewText: String? = null,
        attachmentPath: String? = null,
        attachmentName: String? = null,
        attachmentSize: Long = 0L
    ): Message {
        if (db.chatDao().getChat(chatId) == null) {
            db.chatDao().upsert(Chat(id = chatId, name = chatName, isGroup = isGroup))
        }
        val msg = Message(
            id = UUID.randomUUID().toString(),
            chatId = chatId,
            senderId = senderId,
            senderName = senderName,
            bodyCipher = crypto.encrypt(plainBody),
            type = type.name,
            status = MessageStatus.DELIVERED.name,
            attachmentPath = attachmentPath,
            attachmentName = attachmentName,
            attachmentSize = attachmentSize,
            isOutgoing = false
        )
        db.messageDao().insert(msg)
        db.chatDao().getChat(chatId)?.let { chat ->
            db.chatDao().upsert(
                chat.copy(
                    lastMessagePreview = (previewText ?: plainBody).take(80),
                    lastMessageAt = msg.createdAt,
                    unreadCount = chat.unreadCount + 1
                )
            )
        }
        return msg
    }

    /** Point a received media message at its downloaded local file. */
    suspend fun setMessageAttachment(id: String, path: String) {
        db.messageDao().getMessage(id)?.let {
            db.messageDao().update(it.copy(attachmentPath = path))
        }
    }

    suspend fun outgoingMediaMessages(): List<Message> =
        db.messageDao().outgoingMediaMessages()

    suspend fun markMessageStatus(id: String, status: MessageStatus) {
        db.messageDao().getMessage(id)?.let {
            db.messageDao().update(it.copy(status = status.name))
        }
    }

    suspend fun editMessage(id: String, newPlainBody: String) {
        db.messageDao().editBody(id, crypto.encrypt(newPlainBody))
    }

    suspend fun deleteMessage(id: String) = db.messageDao().delete(id)

    suspend fun markChatRead(chatId: String) = db.chatDao().markRead(chatId)

    suspend fun queuedMessages(): List<Message> = db.messageDao().queuedMessages()

    suspend fun createChat(peerId: String, peerName: String): Chat {
        val existing = db.chatDao().getChat(peerId)
        if (existing != null) return existing
        val chat = Chat(id = peerId, name = peerName, isGroup = false)
        db.chatDao().upsert(chat)
        return chat
    }

    suspend fun createGroup(name: String, createdBy: String): Group {
        val group = Group(
            id = UUID.randomUUID().toString(),
            name = name,
            createdBy = createdBy,
            inviteCode = UUID.randomUUID().toString().take(8).uppercase()
        )
        db.groupDao().upsert(group)
        db.chatDao().upsert(Chat(id = group.id, name = name, isGroup = true, groupId = group.id))
        return group
    }

    suspend fun deleteGroup(groupId: String) {
        db.groupDao().delete(groupId)
        db.chatDao().delete(groupId)
    }

    suspend fun setGroupAnnouncement(groupId: String, text: String) =
        db.groupDao().setAnnouncement(groupId, text)

    suspend fun setGroupThreshold(groupId: String, meters: Int) =
        db.groupDao().setThreshold(groupId, meters)

    suspend fun upsertMember(member: Member) = db.memberDao().upsert(member)
    suspend fun setMemberBlocked(memberId: String, blocked: Boolean) =
        db.memberDao().setBlocked(memberId, blocked)
    suspend fun setMemberAdmin(memberId: String, admin: Boolean) =
        db.memberDao().setAdmin(memberId, admin)
    suspend fun removeMember(memberId: String) = db.memberDao().delete(memberId)
    suspend fun updateMemberPresence(memberId: String, online: Boolean, battery: Int) =
        db.memberDao().updatePresence(memberId, online, System.currentTimeMillis(), battery)

    suspend fun logAlert(type: String, memberId: String = "", memberName: String = "", detail: String = "") {
        db.alertDao().insert(AlertHistory(type = type, memberId = memberId, memberName = memberName, detail = detail))
    }

    suspend fun recordSos(senderId: String, senderName: String, lat: Double?, lon: Double?, message: String): Long {
        return db.sosDao().insert(
            SosEvent(senderId = senderId, senderName = senderName, latitude = lat, longitude = lon, message = message)
        )
    }

    suspend fun cancelSos(id: Long) = db.sosDao().cancel(id, System.currentTimeMillis())

    suspend fun activeSos(): SosEvent? = db.sosDao().activeSos()

    suspend fun saveLocation(memberId: String, lat: Double, lon: Double, accuracy: Float, bearing: Float, speed: Float) {
        db.locationDao().insert(
            LocationPoint(memberId = memberId, latitude = lat, longitude = lon, accuracyMeters = accuracy, bearingDegrees = bearing, speedMps = speed)
        )
        // Keep only the last 24h of points.
        db.locationDao().pruneOlderThan(System.currentTimeMillis() - 24L * 60 * 60 * 1000)
    }

    suspend fun lastLocation(memberId: String): LocationPoint? = db.locationDao().lastPoint(memberId)

    suspend fun clearAllLocalData() {
        // Best-effort wipe: messages + chats + groups + members + alerts + sos + locations.
        // (Room has no single "clear all tables" call on the DAOs, so we delete the db file
        // from the UI layer after calling this; see PrivacyScreen.)
        db.alertDao().clearAll()
    }
}
