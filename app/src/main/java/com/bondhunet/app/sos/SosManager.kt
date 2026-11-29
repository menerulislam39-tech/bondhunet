package com.bondhunet.app.sos

import android.content.Context
import android.hardware.camera2.CameraManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.bondhunet.app.R
import com.bondhunet.app.data.AppPreferences
import com.bondhunet.app.data.BondhuRepository
import com.bondhunet.app.location.GpsFix
import kotlin.concurrent.thread
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * One-tap SOS: blinks the torch (CameraManager), sounds the alarm, vibrates
 * in the SOS pattern (···−−−···), broadcasts an SOS frame over the mesh
 * with the last known GPS location, and records the event in Room.
 * Cancel stops the torch/alarm/vibration and broadcasts a cancellation.
 * Sound/vibration follow the user's Settings toggles.
 */
class SosManager(
    private val context: Context,
    private val prefs: AppPreferences,
    private val repository: BondhuRepository,
    private val scope: CoroutineScope
) {
    private val _active = MutableStateFlow(false)
    val active: StateFlow<Boolean> = _active.asStateFlow()

    private var activeSosId: Long? = null
    private var blinkThreadRunning = false
    private var mediaPlayer: MediaPlayer? = null
    private var torchOn = false

    /** Callback the UI wires to the mesh layer to broadcast the SOS frame. */
    var onBroadcastSos: ((JSONObject) -> Unit)? = null

    fun triggerSos(senderId: String, senderName: String, fix: GpsFix?) {
        if (_active.value) return
        _active.value = true
        scope.launch(Dispatchers.IO) {
            activeSosId = repository.recordSos(
                senderId = senderId,
                senderName = senderName,
                lat = fix?.latitude,
                lon = fix?.longitude,
                message = context.getString(R.string.sos_sent)
            )
        }
        if (prefs.soundEnabled) startAlarm()
        if (prefs.vibrationEnabled) startSosVibration()
        startTorchBlink()
        val frame = JSONObject().apply {
            put("type", "SOS")
            put("senderId", senderId)
            put("senderName", senderName)
            put("lat", fix?.latitude)
            put("lon", fix?.longitude)
            put("message", context.getString(R.string.sos_sent))
            put("cancelled", false)
        }
        onBroadcastSos?.invoke(frame)
    }

    fun cancelSos(senderId: String, senderName: String) {
        if (!_active.value) return
        _active.value = false
        stopAlarm()
        stopVibration()
        stopTorchBlink()
        val id = activeSosId
        if (id != null) {
            scope.launch(Dispatchers.IO) { repository.cancelSos(id) }
            activeSosId = null
        }
        val frame = JSONObject().apply {
            put("type", "SOS")
            put("senderId", senderId)
            put("senderName", senderName)
            put("cancelled", true)
        }
        onBroadcastSos?.invoke(frame)
    }

    fun release() {
        stopAlarm()
        stopVibration()
        stopTorchBlink()
    }

    private fun startAlarm() {
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(context, uri)
                isLooping = true
                prepare()
                start()
            }
        } catch (_: Exception) {
            mediaPlayer = null
        }
    }

    private fun stopAlarm() {
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
    }

    private fun vibrator(): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)
                ?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    private fun startSosVibration() {
        val v = vibrator() ?: return
        // SOS pattern: ··· −−− ··· (short, short, short, long, long, long, short, short, short)
        val pattern = longArrayOf(0, 200, 150, 200, 150, 200, 150, 500, 150, 500, 150, 500, 150, 200, 150, 200, 150, 200, 1500)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            v.vibrate(VibrationEffect.createWaveform(pattern, 0))
        } else {
            @Suppress("DEPRECATION")
            v.vibrate(pattern, 0)
        }
    }

    private fun stopVibration() {
        runCatching { vibrator()?.cancel() }
    }

    private fun setTorch(on: Boolean) {
        try {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cm.cameraIdList.firstOrNull() ?: return
            cm.setTorchMode(cameraId, on)
            torchOn = on
        } catch (_: Exception) {
            // No flash on this device — SOS still works without it.
        }
    }

    private fun startTorchBlink() {
        if (blinkThreadRunning) return
        blinkThreadRunning = true
        thread(name = "sos-torch", isDaemon = true) {
            try {
                while (blinkThreadRunning && _active.value) {
                    setTorch(true)
                    Thread.sleep(400)
                    setTorch(false)
                    Thread.sleep(400)
                }
            } catch (_: InterruptedException) {
            } finally {
                setTorch(false)
            }
        }
    }

    private fun stopTorchBlink() {
        blinkThreadRunning = false
        setTorch(false)
    }
}
