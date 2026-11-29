package com.bondhunet.app.network

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Push-to-talk + 1-1 voice calling over a local TCP socket.
 * PCM 16-bit mono 16 kHz, streamed in small chunks while the PTT button is
 * held (or while a call is active). Works only with a real connected peer —
 * [isPeerConnected] must be true before [startTalking] does anything, and
 * the UI must show "no peer" otherwise. No fake audio, no simulated call.
 */
class PttVoice {

    enum class State { IDLE, LISTENING, TALKING, IN_CALL }

    private val _state = MutableStateFlow(State.IDLE)
    val state: StateFlow<State> = _state.asStateFlow()

    private var record: AudioRecord? = null
    private var track: AudioTrack? = null
    private var sendSocket: Socket? = null
    private var listenSocket: ServerSocket? = null
    private var talking = false
    private var inCall = false

    var isPeerConnected: Boolean = false

    /** Port used for the PTT/call audio stream. */
    fun startListening() {
        if (_state.value == State.LISTENING || _state.value == State.IN_CALL) return
        _state.value = State.LISTENING
        thread(name = "ptt-listen", isDaemon = true) {
            try {
                listenSocket = ServerSocket(AUDIO_PORT)
                while (_state.value == State.LISTENING || _state.value == State.IN_CALL) {
                    val socket = listenSocket?.accept() ?: break
                    thread(name = "ptt-playback", isDaemon = true) {
                        playIncoming(socket)
                    }
                }
            } catch (_: IOException) {
                // Socket closed on stop.
            }
        }
    }

    fun stopListening() {
        _state.value = State.IDLE
        runCatching { listenSocket?.close() }
        stopPlayback()
    }

    /** Hold-to-talk: streams mic audio to [peerHost] while held. */
    fun startTalking(peerHost: String) {
        if (!isPeerConnected) return
        if (talking) return
        talking = true
        _state.value = State.TALKING
        thread(name = "ptt-send", isDaemon = true) {
            try {
                val socket = Socket()
                socket.connect(InetSocketAddress(peerHost, AUDIO_PORT), 5000)
                sendSocket = socket
                val out = DataOutputStream(socket.getOutputStream())
                val bufferSize = AudioRecord.getMinBufferSize(
                    SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
                )
                val recorder = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSize
                )
                record = recorder
                recorder.startRecording()
                val buffer = ByteArray(bufferSize)
                while (talking && !socket.isClosed) {
                    val read = recorder.read(buffer, 0, buffer.size)
                    if (read > 0) {
                        out.writeInt(read)
                        out.write(buffer, 0, read)
                        out.flush()
                    }
                }
                recorder.stop()
                recorder.release()
                record = null
                socket.close()
            } catch (_: Exception) {
                // Peer dropped — talking stops, state returns to idle.
            } finally {
                talking = false
                if (_state.value == State.TALKING) _state.value = State.LISTENING
            }
        }
    }

    fun stopTalking() {
        talking = false
        runCatching { sendSocket?.close() }
        sendSocket = null
    }

    /** Full-duplex 1-1 call: mic streams out AND incoming audio plays. */
    fun startCall(peerHost: String) {
        if (!isPeerConnected) return
        inCall = true
        _state.value = State.IN_CALL
        startTalking(peerHost)
    }

    fun endCall() {
        inCall = false
        stopTalking()
        _state.value = State.LISTENING
    }

    private fun playIncoming(socket: Socket) {
        try {
            val input = DataInputStream(socket.getInputStream())
            val bufferSize = AudioTrack.getMinBufferSize(
                SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT
            )
            val player = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .build()
                )
                .setBufferSizeInBytes(bufferSize)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            track = player
            player.play()
            while (!socket.isClosed && (_state.value == State.LISTENING || _state.value == State.IN_CALL || _state.value == State.TALKING)) {
                val len = input.readInt()
                if (len <= 0 || len > 65536) break
                val buf = ByteArray(len)
                input.readFully(buf)
                player.write(buf, 0, len)
            }
            player.stop()
            player.release()
            track = null
            socket.close()
        } catch (_: Exception) {
            // Playback ended.
        }
    }

    private fun stopPlayback() {
        runCatching { track?.stop() }
        runCatching { track?.release() }
        track = null
    }

    fun release() {
        talking = false
        inCall = false
        runCatching { record?.release() }
        record = null
        stopPlayback()
        runCatching { sendSocket?.close() }
        runCatching { listenSocket?.close() }
        _state.value = State.IDLE
    }

    companion object {
        const val SAMPLE_RATE = 16000
        const val AUDIO_PORT = 47475
    }
}
