package com.bondhunet.app.network

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Local Wi-Fi video calling. CameraX preview on the local screen + JPEG
 * frames streamed over a TCP socket to the connected peer (and vice versa).
 *
 * HONESTY RULE (from the spec): video calling is only real between two
 * physical phones on the same local Wi-Fi / hotspot. [isAvailable] is true
 * only when a peer is connected. When it is false, the UI shows
 * "unavailable — no peer" and no fake video is ever shown. Frames are
 * downscaled JPEGs (320px, quality 55) to fit local Wi-Fi Direct bandwidth.
 */
class VideoCall(private val context: Context) {

    enum class State { IDLE, PREVIEW_ONLY, IN_CALL }

    private val _state = MutableStateFlow(State.IDLE)
    val state: StateFlow<State> = _state.asStateFlow()

    private val _remoteFrame = MutableStateFlow<Bitmap?>(null)
    val remoteFrame: StateFlow<Bitmap?> = _remoteFrame.asStateFlow()

    private val _isAvailable = MutableStateFlow(false)
    val isAvailable: StateFlow<Boolean> = _isAvailable.asStateFlow()

    private var imageCapture: ImageCapture? = null
    private var cameraProvider: ProcessCameraProvider? = null
    private var frameThreadRunning = false
    private var receiveSocket: ServerSocket? = null
    private var sendSocket: Socket? = null

    fun setPeerConnected(connected: Boolean) {
        _isAvailable.value = connected
    }

    /** Bind CameraX preview to a PreviewView. Returns false if camera setup fails. */
    fun startPreview(owner: LifecycleOwner, previewView: PreviewView, onError: (String) -> Unit = {}) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            try {
                val provider = providerFuture.get()
                cameraProvider = provider
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                imageCapture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .build()
                provider.unbindAll()
                provider.bindToLifecycle(
                    owner, CameraSelector.DEFAULT_FRONT_CAMERA, preview, imageCapture
                )
                _state.value = State.PREVIEW_ONLY
            } catch (e: Exception) {
                onError(e.message ?: "Camera unavailable")
            }
        }, ContextCompat.getMainExecutor(context))
    }

    fun stopPreview() {
        frameThreadRunning = false
        runCatching { cameraProvider?.unbindAll() }
        runCatching { sendSocket?.close() }
        runCatching { receiveSocket?.close() }
        sendSocket = null
        receiveSocket = null
        if (_state.value == State.PREVIEW_ONLY) _state.value = State.IDLE
    }

    /** Start a real call with a connected peer. No-op when no peer is connected. */
    fun startCall(peerHost: String, onError: (String) -> Unit = {}) {
        if (!_isAvailable.value) {
            onError("No peer connected")
            return
        }
        _state.value = State.IN_CALL
        startReceiving()
        thread(name = "video-send", isDaemon = true) {
            try {
                val socket = Socket()
                socket.connect(InetSocketAddress(peerHost, VIDEO_PORT), 5000)
                sendSocket = socket
                val out = DataOutputStream(socket.getOutputStream())
                frameThreadRunning = true
                val capture = imageCapture
                while (frameThreadRunning && !socket.isClosed && capture != null) {
                    val bitmap = captureFrame(capture)
                    if (bitmap == null) {
                        Thread.sleep(200)
                        continue
                    }
                    val bytes = jpegBytes(bitmap, 320, 55)
                    bitmap.recycle()
                    if (bytes.size > MeshProtocol.MAX_FRAME_BYTES) continue
                    out.writeInt(bytes.size)
                    out.write(bytes)
                    out.flush()
                    Thread.sleep(120) // ~8 fps — honest local-network rate
                }
            } catch (_: Exception) {
                // Peer dropped.
            } finally {
                frameThreadRunning = false
            }
        }
    }

    fun endCall() {
        frameThreadRunning = false
        runCatching { sendSocket?.close() }
        runCatching { receiveSocket?.close() }
        sendSocket = null
        receiveSocket = null
        _state.value = State.PREVIEW_ONLY
    }

    private fun startReceiving() {
        thread(name = "video-receive", isDaemon = true) {
            try {
                receiveSocket = ServerSocket(VIDEO_PORT)
                while (_state.value == State.IN_CALL) {
                    val socket = receiveSocket?.accept() ?: break
                    thread(name = "video-decode", isDaemon = true) {
                        try {
                            val input = DataInputStream(socket.getInputStream())
                            while (_state.value == State.IN_CALL && !socket.isClosed) {
                                val len = input.readInt()
                                if (len <= 0 || len > MeshProtocol.MAX_FRAME_BYTES) break
                                val bytes = ByteArray(len)
                                input.readFully(bytes)
                                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                if (bmp != null) _remoteFrame.value = bmp
                            }
                        } catch (_: Exception) {
                        } finally {
                            runCatching { socket.close() }
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun captureFrame(capture: ImageCapture): Bitmap? {
        // CameraX ImageCapture is callback-based; for a steady frame stream we
        // take a photo into a temp file and decode it. A production build
        // would use ImageAnalysis for per-frame YUV instead.
        val file = java.io.File(context.cacheDir, "vc_frame.jpg")
        var result: Bitmap? = null
        val latch = java.util.concurrent.CountDownLatch(1)
        val output = ImageCapture.OutputFileOptions.Builder(file).build()
        capture.takePicture(
            output,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(out: ImageCapture.OutputFileResults) {
                    result = BitmapFactory.decodeFile(file.absolutePath)
                    latch.countDown()
                }
                override fun onError(exception: ImageCaptureException) {
                    latch.countDown()
                }
            }
        )
        latch.await(1500, java.util.concurrent.TimeUnit.MILLISECONDS)
        return result
    }

    private fun jpegBytes(bitmap: Bitmap, maxWidth: Int, quality: Int): ByteArray {
        val scaled = if (bitmap.width > maxWidth) {
            val h = (bitmap.height * maxWidth / bitmap.width)
            Bitmap.createScaledBitmap(bitmap, maxWidth, h, true)
        } else bitmap
        val stream = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, stream)
        if (scaled !== bitmap) scaled.recycle()
        return stream.toByteArray()
    }

    companion object {
        const val VIDEO_PORT = 47476

        fun bitmapToBase64(bitmap: Bitmap): String {
            val stream = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 70, stream)
            return Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
        }
    }
}
