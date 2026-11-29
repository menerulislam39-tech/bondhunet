package com.bondhunet.app.network

import org.json.JSONObject

/**
 * Wire format for the local mesh. Frames are length-prefixed JSON:
 * [4-byte big-endian length][UTF-8 JSON]. No internet is involved.
 *
 * Types:
 * - HELLO: peer announcement {deviceId, displayName, battery}
 * - TEXT: chat message {chatId, senderId, senderName, body, type, msgId}
 * - LOCATION: {memberId, name, lat, lon, accuracy, bearing, battery}
 * - SOS: {senderId, senderName, lat, lon, message, sosId, cancelled}
 * - PTT_START / PTT_END: push-to-talk signalling {senderId}
 * - CALL_REQUEST / CALL_ACCEPT / CALL_END: voice/video call signalling
 * - RELAY: wrapper {ttl, seenId, payload} for multi-hop forwarding.
 */
object MeshProtocol {
    const val PORT = 47474
    const val MAX_FRAME_BYTES = 25 * 1024 * 1024 // 25 MB cap for file transfers
    const val DEFAULT_TTL = 4

    fun encode(type: String, fields: Map<String, Any?>): ByteArray {
        val json = JSONObject()
        json.put("type", type)
        for ((k, v) in fields) {
            when (v) {
                null -> json.put(k, JSONObject.NULL)
                is String -> json.put(k, v)
                is Int -> json.put(k, v)
                is Long -> json.put(k, v)
                is Double -> json.put(k, v)
                is Float -> json.put(k, v.toDouble())
                is Boolean -> json.put(k, v)
                is JSONObject -> json.put(k, v)
                else -> json.put(k, v.toString())
            }
        }
        return json.toString().toByteArray(Charsets.UTF_8)
    }

    fun decode(bytes: ByteArray): JSONObject = JSONObject(String(bytes, Charsets.UTF_8))

    fun wrapRelay(payload: JSONObject, seenId: String, ttl: Int = DEFAULT_TTL): JSONObject {
        val out = JSONObject()
        out.put("type", "RELAY")
        out.put("seenId", seenId)
        out.put("ttl", ttl)
        out.put("payload", payload)
        return out
    }

    fun newSeenId(): String = java.util.UUID.randomUUID().toString()
}
