package com.bondhunet.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/** A chat (private 1-1 or group). */
@Entity(tableName = "chats")
data class Chat(
    @PrimaryKey val id: String,
    val name: String,
    val isGroup: Boolean,
    val groupId: String? = null,
    val lastMessagePreview: String = "",
    val lastMessageAt: Long = 0L,
    val unreadCount: Int = 0,
    val isMuted: Boolean = false
)

enum class MessageType {
    TEXT, IMAGE, VIDEO, FILE, VOICE, SYSTEM, LOCATION;

    companion object {
        /** Unknown or missing type names fall back to TEXT, never crash. */
        fun fromName(name: String): MessageType =
            try {
                valueOf(name)
            } catch (_: Exception) {
                TEXT
            }
    }
}
enum class MessageStatus { QUEUED, SENT, DELIVERED, READ }

/**
 * Message body is stored ENCRYPTED (see CryptoManager) — [bodyCipher] holds
 * Base64(IV || ciphertext). [replyToId] enables reply, [edited] tracks edits.
 */
@Entity(tableName = "messages")
data class Message(
    @PrimaryKey val id: String,
    val chatId: String,
    val senderId: String,
    val senderName: String,
    val bodyCipher: String,
    val type: String = "TEXT",
    val status: String = "QUEUED",
    val createdAt: Long = System.currentTimeMillis(),
    val replyToId: String? = null,
    val edited: Boolean = false,
    val attachmentPath: String? = null,
    val attachmentName: String? = null,
    val attachmentSize: Long = 0L,
    val isOutgoing: Boolean = true
)

@Entity(tableName = "groups")
data class Group(
    @PrimaryKey val id: String,
    val name: String,
    val createdBy: String,
    val createdAt: Long = System.currentTimeMillis(),
    val distanceThresholdMeters: Int = 500,
    val inviteCode: String,
    val announcement: String = "",
    val isAdmin: Boolean = true
)

@Entity(tableName = "members")
data class Member(
    @PrimaryKey val id: String,
    val groupId: String,
    val displayName: String,
    val deviceAddress: String = "",
    val isAdmin: Boolean = false,
    val isBlocked: Boolean = false,
    val lastSeenAt: Long = 0L,
    val batteryLevel: Int = -1,
    val isOnline: Boolean = false
)

@Entity(tableName = "alert_history")
data class AlertHistory(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String, // DISTANCE, GEOFENCE_ENTER, GEOFENCE_EXIT, RETURN, BATTERY_LOW, OFFLINE, WIFI_LOST, SOS
    val memberId: String = "",
    val memberName: String = "",
    val detail: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "sos_events")
data class SosEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val senderId: String,
    val senderName: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val message: String = "",
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val cancelledAt: Long? = null
)

@Entity(tableName = "location_points")
data class LocationPoint(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val memberId: String, // "self" for this device
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float = 0f,
    val bearingDegrees: Float = 0f,
    val speedMps: Float = 0f,
    val recordedAt: Long = System.currentTimeMillis()
)
