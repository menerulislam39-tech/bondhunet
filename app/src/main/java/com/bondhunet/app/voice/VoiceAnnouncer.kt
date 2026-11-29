package com.bondhunet.app.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import com.bondhunet.app.R
import com.bondhunet.app.data.AppPreferences
import com.bondhunet.app.location.GeoMath
import java.util.Locale

/**
 * Bengali + English voice announcements via Android TextToSpeech.
 * All 8 direction/status phrases from the spec exist as string resources
 * (values/strings.xml + values-bn/strings.xml) and are spoken here.
 * Bangla uses Locale("bn") with a graceful fallback to the device default
 * when the TTS engine has no Bangla voice installed.
 */
class VoiceAnnouncer(
    private val context: Context,
    private val prefs: AppPreferences
) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var ready = false

    fun init() {
        tts = TextToSpeech(context, this)
    }

    override fun onInit(status: Int) {
        ready = status == TextToSpeech.SUCCESS
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        ready = false
    }

    private fun speakBangla(resId: Int) {
        if (!prefs.banglaVoiceEnabled || !ready) return
        speak(context.getString(resId), Locale("bn"))
    }

    private fun speakEnglish(resId: Int) {
        if (!prefs.englishVoiceEnabled || !ready) return
        speak(context.getString(resId), Locale.ENGLISH)
    }

    private fun speak(text: String, locale: Locale) {
        val engine = tts ?: return
        val result = engine.setLanguage(locale)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            // Fall back to the device default voice instead of staying silent.
            engine.setLanguage(Locale.getDefault())
        }
        engine.speak(text, TextToSpeech.QUEUE_ADD, null, "bondhunet-${System.currentTimeMillis()}")
    }

    /**
     * Announce a friend's relative direction. The phrase is spoken in the
     * user's selected language (the string resource follows the locale).
     * The [direction] comes from GPS bearing + compass — never guessed.
     */
    fun announceDirection(direction: GeoMath.RelativeDirection) {
        val resId = when (direction) {
            GeoMath.RelativeDirection.RIGHT -> R.string.voice_friend_right
            GeoMath.RelativeDirection.LEFT -> R.string.voice_friend_left
            GeoMath.RelativeDirection.AHEAD -> R.string.voice_friend_ahead
            GeoMath.RelativeDirection.BEHIND -> R.string.voice_friend_behind
        }
        if (prefs.language == "bn") speakBangla(resId) else speakEnglish(resId)
    }

    fun announceFriendTooFar() {
        val resId = R.string.voice_friend_far
        if (prefs.language == "bn") speakBangla(resId) else speakEnglish(resId)
    }

    fun announceWifiDisconnected() {
        val resId = R.string.voice_wifi_disconnected
        if (prefs.language == "bn") speakBangla(resId) else speakEnglish(resId)
    }

    fun announceFriendReconnected() {
        val resId = R.string.voice_friend_reconnected
        if (prefs.language == "bn") speakBangla(resId) else speakEnglish(resId)
    }

    fun announceSosSent() {
        val resId = R.string.voice_sos_sent
        if (prefs.language == "bn") speakBangla(resId) else speakEnglish(resId)
    }
}
