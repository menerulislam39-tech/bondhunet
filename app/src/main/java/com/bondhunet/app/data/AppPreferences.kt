package com.bondhunet.app.data

import android.content.Context
import androidx.core.content.edit

/**
 * App settings persisted in plain SharedPreferences (no secrets here).
 * Language: "bn" or "en". Theme: "system" | "dark" | "light".
 * The Sound/Vibration rule lives in [setSoundEnabled]/[setVibrationEnabled]:
 * at least one of the two must stay ON.
 */
class AppPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("bondhunet_settings", Context.MODE_PRIVATE)

    var language: String
        get() = prefs.getString(KEY_LANGUAGE, "bn") ?: "bn"
        set(value) = prefs.edit { putString(KEY_LANGUAGE, value) }

    var themeMode: String
        get() = prefs.getString(KEY_THEME, "system") ?: "system"
        set(value) = prefs.edit { putString(KEY_THEME, value) }

    var soundEnabled: Boolean
        get() = prefs.getBoolean(KEY_SOUND, true)
        private set(value) = prefs.edit { putBoolean(KEY_SOUND, value) }

    var vibrationEnabled: Boolean
        get() = prefs.getBoolean(KEY_VIBRATION, true)
        private set(value) = prefs.edit { putBoolean(KEY_VIBRATION, value) }

    var banglaVoiceEnabled: Boolean
        get() = prefs.getBoolean(KEY_VOICE_BN, true)
        set(value) = prefs.edit { putBoolean(KEY_VOICE_BN, value) }

    var englishVoiceEnabled: Boolean
        get() = prefs.getBoolean(KEY_VOICE_EN, true)
        set(value) = prefs.edit { putBoolean(KEY_VOICE_EN, value) }

    var locationSharingEnabled: Boolean
        get() = prefs.getBoolean(KEY_LOCATION_SHARE, false)
        set(value) = prefs.edit { putBoolean(KEY_LOCATION_SHARE, value) }

    var distanceThresholdMeters: Int
        get() = prefs.getInt(KEY_DISTANCE_THRESHOLD, 500)
        set(value) = prefs.edit { putInt(KEY_DISTANCE_THRESHOLD, value) }

    var autoReconnectEnabled: Boolean
        get() = prefs.getBoolean(KEY_AUTO_RECONNECT, true)
        set(value) = prefs.edit { putBoolean(KEY_AUTO_RECONNECT, value) }

    var displayName: String
        get() = prefs.getString(KEY_DISPLAY_NAME, "") ?: ""
        set(value) = prefs.edit { putString(KEY_DISPLAY_NAME, value) }

    var notificationsEnabled: Boolean
        get() = prefs.getBoolean(KEY_NOTIFICATIONS, true)
        set(value) = prefs.edit { putBoolean(KEY_NOTIFICATIONS, value) }

    /** True once the first-launch runtime permission request has been shown. */
    var permissionsAsked: Boolean
        get() = prefs.getBoolean(KEY_PERMISSIONS_ASKED, false)
        set(value) = prefs.edit { putBoolean(KEY_PERMISSIONS_ASKED, value) }

    /**
     * Mesh map-sharing master switch (v1.2). Default ON but silent:
     * announce / fetch / serve of map packs over the Wi-Fi mesh only.
     * One tap here stops ALL mesh map traffic — nothing big ever moves
     * without this being on.
     */
    var meshMapSharingEnabled: Boolean
        get() = prefs.getBoolean(KEY_MESH_MAP_SHARING, true)
        set(value) = prefs.edit { putBoolean(KEY_MESH_MAP_SHARING, value) }

    /** Enforces: at least one of Sound / Vibration stays ON. Returns false if refused. */
    fun setSoundEnabled(enabled: Boolean): Boolean {
        if (!enabled && !vibrationEnabled) return false
        soundEnabled = enabled
        return true
    }

    fun setVibrationEnabled(enabled: Boolean): Boolean {
        if (!enabled && !soundEnabled) return false
        vibrationEnabled = enabled
        return true
    }

    companion object {
        private const val KEY_LANGUAGE = "language"
        private const val KEY_THEME = "theme"
        private const val KEY_SOUND = "sound"
        private const val KEY_VIBRATION = "vibration"
        private const val KEY_VOICE_BN = "voice_bn"
        private const val KEY_VOICE_EN = "voice_en"
        private const val KEY_LOCATION_SHARE = "location_share"
        private const val KEY_DISTANCE_THRESHOLD = "distance_threshold"
        private const val KEY_AUTO_RECONNECT = "auto_reconnect"
        private const val KEY_DISPLAY_NAME = "display_name"
        private const val KEY_NOTIFICATIONS = "notifications"
        private const val KEY_PERMISSIONS_ASKED = "permissions_asked"
        private const val KEY_MESH_MAP_SHARING = "mesh_map_sharing"
    }
}
