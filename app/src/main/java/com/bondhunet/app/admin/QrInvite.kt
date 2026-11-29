package com.bondhunet.app.admin

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

/**
 * QR invite codes for groups. The payload is a plain text join code:
 * "bondhunet://join?group=<groupId>&code=<inviteCode>".
 * The QR is rendered locally with ZXing — no server, no internet.
 */
object QrInvite {
    fun joinPayload(groupId: String, inviteCode: String): String =
        "bondhunet://join?group=$groupId&code=$inviteCode"

    fun parseJoinPayload(payload: String): Pair<String, String>? {
        if (!payload.startsWith("bondhunet://join?")) return null
        val query = payload.substringAfter("?", "")
        val params = query.split("&").mapNotNull {
            val parts = it.split("=", limit = 2)
            if (parts.size == 2) parts[0] to parts[1] else null
        }.toMap()
        val group = params["group"] ?: return null
        val code = params["code"] ?: return null
        return group to code
    }

    fun encodeToBitmap(payload: String, sizePx: Int = 512): Bitmap? {
        return try {
            val hints = mapOf(EncodeHintType.MARGIN to 1)
            val matrix = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            for (x in 0 until sizePx) {
                for (y in 0 until sizePx) {
                    bitmap.setPixel(x, y, if (matrix[x, y]) Color.BLACK else Color.WHITE)
                }
            }
            bitmap
        } catch (_: Exception) {
            null
        }
    }
}
