package dev.subpulse.app.ui.components

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.Image
import android.media.ImageReader
import android.net.Uri
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.Size
import android.view.Surface
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

/**
 * Camera2 + ZXing scanner in the Activity window. Permission requests are owned by
 * the Activity; camera resources exist only while this screen is resumed.
 */
@Composable
fun QrScannerOverlay(
    hasCameraPermission: Boolean,
    onRequestCameraPermission: () -> Unit,
    onPickFromGallery: () -> Unit,
    onResult: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var resumed by remember { mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var retryTick by remember { mutableIntStateOf(0) }
    var torchOn by remember { mutableStateOf(false) }
    var controller by remember { mutableStateOf<Camera2QrController?>(null) }

    BackHandler(onBack = onDismiss)

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumed = true
            if (event == Lifecycle.Event.ON_PAUSE) resumed = false
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        if (hasCameraPermission && cameraError == null) {
            if (resumed) {
                key(retryTick) {
                    CameraPreview(
                        onResult = onResult,
                        onError = { cameraError = it },
                        onControllerChanged = {
                            controller = it
                            torchOn = false
                        },
                    )
                }
            }

            // Viewfinder Overlay
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(248.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .border(2.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(24.dp)),
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.Black.copy(alpha = 0.58f),
                    ) {
                        Text(
                            text = "对准 Web 端「设置 → 设备连接」二维码",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        )
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = cameraError ?: "需要相机权限以扫描配对二维码",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!hasCameraPermission) {
                        Button(
                            onClick = onRequestCameraPermission,
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                        ) {
                            Text("授予相机权限")
                        }
                    } else {
                        Button(
                            onClick = {
                                runCatching { controller?.release() }
                                controller = null
                                cameraError = null
                                retryTick++
                            },
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                        ) {
                            Text("重试相机")
                        }
                    }
                    Button(
                        onClick = onPickFromGallery,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2A2A28), contentColor = Color.White),
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("相册扫码")
                    }
                }
            }
        }

        // Top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f)),
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "关闭", tint = Color.White)
            }
            Text(
                text = "扫码配对",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
            Spacer(Modifier.size(42.dp))
        }

        // Bottom controls
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 34.dp),
            horizontalArrangement = Arrangement.spacedBy(28.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                IconButton(
                    onClick = {
                        val next = !torchOn
                        if (controller?.setTorch(next) == true) {
                            torchOn = next
                        }
                    },
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(if (torchOn) Color.White else Color.White.copy(alpha = 0.18f)),
                ) {
                    Icon(
                        if (torchOn) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                        contentDescription = "手电筒",
                        tint = if (torchOn) Color.Black else Color.White,
                    )
                }
                Text("手电筒", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.85f))
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                IconButton(
                    onClick = onPickFromGallery,
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.18f)),
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = "相册", tint = Color.White)
                }
                Text("相册扫码", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.85f))
            }
        }
    }
}

@Composable
private fun CameraPreview(
    onResult: (String) -> Unit,
    onError: (String) -> Unit,
    onControllerChanged: (Camera2QrController?) -> Unit,
) {
    val currentResult by rememberUpdatedState(onResult)
    val currentError by rememberUpdatedState(onError)
    var controller by remember { mutableStateOf<Camera2QrController?>(null) }
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context ->
            TextureView(context).also { view ->
                controller = Camera2QrController(
                    context.applicationContext,
                    view,
                    onQrDecoded = { currentResult(it) },
                    onError = { currentError(it) },
                ).also {
                    onControllerChanged(it)
                    it.attach()
                }
            }
        },
        onRelease = {
            controller?.release()
            controller = null
            onControllerChanged(null)
        },
    )
}

private class Camera2QrController(
    private val context: Context,
    private val textureView: TextureView,
    private val onQrDecoded: (String) -> Unit,
    private val onError: (String) -> Unit,
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val closed = AtomicBoolean(false)
    private val decoded = AtomicBoolean(false)
    private val started = AtomicBoolean(false)
    private val reader = createQrReader()

    private var bgThread: HandlerThread? = null
    private var bgHandler: Handler? = null
    private var cameraDevice: CameraDevice? = null
    private var cameraOpening = false
    private var captureSession: CameraCaptureSession? = null
    private var previewBuilder: CaptureRequest.Builder? = null
    private var previewSurface: Surface? = null
    @Volatile private var torchAvailable = false
    @Volatile private var previewReady = false
    private var imageReader: ImageReader? = null
    private var previewSize: Size = Size(1280, 720)
    private var sensorOrientation: Int = 90
    private var lastAnalyzeMs: Long = 0L

    fun attach() {
        textureView.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                startCamera(surface, width, height)
            }

            override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
                configureTransform(width, height)
            }

            override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                release()
                return true
            }

            override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
        }
        if (textureView.isAvailable && textureView.surfaceTexture != null) {
            startCamera(textureView.surfaceTexture!!, textureView.width, textureView.height)
        }
    }

    @SuppressLint("MissingPermission")
    private fun startCamera(surfaceTexture: SurfaceTexture, viewWidth: Int, viewHeight: Int) {
        if (closed.get() || !started.compareAndSet(false, true)) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            reportError("未获得相机权限")
            return
        }
        try {
            val thread = HandlerThread("subpulse-cam2").apply { start() }
            bgThread = thread
            val handler = Handler(thread.looper)
            bgHandler = handler
            handler.post { openCamera(surfaceTexture, viewWidth, viewHeight, handler) }
        } catch (error: RuntimeException) {
            reportError("相机初始化失败：${error.localizedMessage ?: "未知错误"}")
        }
    }

    @SuppressLint("MissingPermission")
    private fun openCamera(surfaceTexture: SurfaceTexture, viewWidth: Int, viewHeight: Int, handler: Handler) {
        if (closed.get()) return
        try {
            val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = pickCameraId(manager) ?: run {
                reportError("未检测到可用摄像头")
                return
            }

            val chars = manager.getCameraCharacteristics(cameraId)
            torchAvailable = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            sensorOrientation = chars.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
            val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            val previewChoices = map?.getOutputSizes(SurfaceTexture::class.java)?.toList().orEmpty()
            val yuvChoices = map?.getOutputSizes(ImageFormat.YUV_420_888)?.toList().orEmpty()
            previewSize = chooseBestSize(previewChoices, 1280, 720)
            val analysisSize = chooseBestSize(yuvChoices, 960, 720)

            surfaceTexture.setDefaultBufferSize(previewSize.width, previewSize.height)
            mainHandler.post { if (!closed.get()) configureTransform(viewWidth, viewHeight) }

            val ir = ImageReader.newInstance(analysisSize.width, analysisSize.height, ImageFormat.YUV_420_888, 2)
            imageReader = ir
            ir.setOnImageAvailableListener({ r ->
                var image: Image? = null
                try {
                    if (closed.get()) return@setOnImageAvailableListener
                    image = r.acquireLatestImage() ?: return@setOnImageAvailableListener
                    if (decoded.get() || closed.get()) return@setOnImageAvailableListener
                    val now = System.currentTimeMillis()
                    if (now - lastAnalyzeMs < 140L) return@setOnImageAvailableListener
                    lastAnalyzeMs = now
                    val text = decodeQrFromImage(reader, image)
                    if (text != null && decoded.compareAndSet(false, true)) {
                        mainHandler.post { if (!closed.get()) onQrDecoded(text) }
                    }
                } catch (_: Throwable) {
                    // Never crash background thread on exotic frame format
                } finally {
                    runCatching { image?.close() }
                }
            }, handler)

            cameraOpening = true
            manager.openCamera(
                cameraId,
                object : CameraDevice.StateCallback() {
                    override fun onOpened(camera: CameraDevice) {
                        cameraOpening = false
                        if (closed.get()) {
                            runCatching { camera.close() }
                            bgThread?.quitSafely()
                            return
                        }
                        cameraDevice = camera
                        createSession(camera, surfaceTexture, ir)
                    }

                    override fun onDisconnected(camera: CameraDevice) {
                        cameraOpening = false
                        runCatching { camera.close() }
                        cameraDevice = null
                        reportError("相机已断开，请重试")
                        if (closed.get()) bgThread?.quitSafely()
                    }

                    override fun onError(camera: CameraDevice, error: Int) {
                        cameraOpening = false
                        runCatching { camera.close() }
                        cameraDevice = null
                        reportError("相机打开失败 (错误码 $error)")
                        if (closed.get()) bgThread?.quitSafely()
                    }
                },
                handler,
            )
        } catch (t: Throwable) {
            cameraOpening = false
            reportError("相机初始化失败：${t.localizedMessage ?: "未知错误"}")
        }
    }

    @Suppress("DEPRECATION")
    private fun createSession(camera: CameraDevice, surfaceTexture: SurfaceTexture, ir: ImageReader) {
        try {
            val previewSurface = Surface(surfaceTexture).also { this.previewSurface = it }
            val analysisSurface = ir.surface
            val builder = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                addTarget(previewSurface)
                addTarget(analysisSurface)
                set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
            }
            previewBuilder = builder

            camera.createCaptureSession(
                listOf(previewSurface, analysisSurface),
                object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(session: CameraCaptureSession) {
                        if (closed.get()) {
                            runCatching { session.close() }
                            return
                        }
                        captureSession = session
                        runCatching {
                            session.setRepeatingRequest(builder.build(), null, bgHandler)
                            previewReady = true
                        }.onFailure { err ->
                            reportError("相机预览启动失败：${err.localizedMessage ?: ""}")
                        }
                    }

                    override fun onConfigureFailed(session: CameraCaptureSession) {
                        reportError("相机预览配置失败")
                    }
                },
                bgHandler,
            )
        } catch (t: Throwable) {
            reportError("相机会话创建失败：${t.localizedMessage ?: ""}")
        }
    }

    fun setTorch(enabled: Boolean): Boolean {
        if (closed.get() || !previewReady || !torchAvailable) return false
        return bgHandler?.post {
            if (!closed.get()) {
                runCatching {
                    val session = captureSession ?: return@post
                    val builder = previewBuilder ?: return@post
                    builder.set(CaptureRequest.FLASH_MODE, if (enabled) CaptureRequest.FLASH_MODE_TORCH else CaptureRequest.FLASH_MODE_OFF)
                    session.setRepeatingRequest(builder.build(), null, bgHandler)
                }.onFailure { reportError("无法切换手电筒，请重试") }
            }
        } == true
    }

    private fun configureTransform(viewWidth: Int, viewHeight: Int) {
        if (viewWidth <= 0 || viewHeight <= 0) return
        val swapped = sensorOrientation == 90 || sensorOrientation == 270
        val bufW = if (swapped) previewSize.height.toFloat() else previewSize.width.toFloat()
        val bufH = if (swapped) previewSize.width.toFloat() else previewSize.height.toFloat()
        if (bufW <= 0f || bufH <= 0f) return

        val viewRatio = viewWidth.toFloat() / viewHeight.toFloat()
        val bufRatio = bufW / bufH
        val scaleX: Float
        val scaleY: Float
        if (bufRatio > viewRatio) {
            scaleX = bufRatio / viewRatio
            scaleY = 1f
        } else {
            scaleX = 1f
            scaleY = viewRatio / bufRatio
        }
        val matrix = Matrix().apply {
            setScale(scaleX, scaleY, viewWidth / 2f, viewHeight / 2f)
        }
        textureView.setTransform(matrix)
    }

    fun release() {
        if (!closed.compareAndSet(false, true)) return
        previewReady = false
        textureView.surfaceTextureListener = null
        // Serialize cleanup with camera callbacks and frame analysis; never close an
        // ImageReader on the UI thread while its background callback is reading it.
        val cleanup = Runnable {
            runCatching { captureSession?.close() }
            captureSession = null
            runCatching { cameraDevice?.close() }
            cameraDevice = null
            runCatching { imageReader?.setOnImageAvailableListener(null, null) }
            runCatching { imageReader?.close() }
            imageReader = null
            runCatching { previewSurface?.release() }
            previewSurface = null
            previewBuilder = null
            if (!cameraOpening) bgThread?.quitSafely()
        }
        if (bgHandler?.post(cleanup) != true) cleanup.run()
    }

    private fun reportError(msg: String) {
        mainHandler.post { if (!closed.get()) onError(msg) }
    }

    private fun pickCameraId(manager: CameraManager): String? {
        val ids = manager.cameraIdList
        if (ids.isEmpty()) return null
        return ids.firstOrNull { id ->
            runCatching {
                manager.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            }.getOrDefault(false)
        } ?: ids.first()
    }

    private fun chooseBestSize(choices: List<Size>, targetW: Int, targetH: Int): Size {
        if (choices.isEmpty()) return Size(targetW, targetH)
        return choices
            .filter { it.width in 480..1920 && it.height in 360..1440 }
            .minByOrNull { abs(it.width - targetW) + abs(it.height - targetH) }
            ?: choices.minByOrNull { abs(it.width - targetW) + abs(it.height - targetH) }
            ?: Size(targetW, targetH)
    }
}

private fun createQrReader(): MultiFormatReader = MultiFormatReader().apply {
    setHints(
        mapOf(
            DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
            DecodeHintType.TRY_HARDER to true,
        ),
    )
}

private fun decodeQrFromImage(reader: MultiFormatReader, image: Image): String? {
    val plane = image.planes.firstOrNull() ?: return null
    val width = image.width
    val height = image.height
    if (width <= 0 || height <= 0) return null

    val rowStride = plane.rowStride
    val pixelStride = plane.pixelStride
    val buffer = plane.buffer
    val yBytes = ByteArray(width * height)

    if (pixelStride == 1 && rowStride == width) {
        val len = minOf(buffer.remaining(), yBytes.size)
        buffer.get(yBytes, 0, len)
    } else {
        val rowBuffer = ByteArray(rowStride)
        for (row in 0 until height) {
            val remaining = buffer.remaining()
            if (remaining <= 0) break
            val toRead = minOf(rowStride, remaining)
            buffer.get(rowBuffer, 0, toRead)
            val dstOffset = row * width
            if (pixelStride == 1) {
                System.arraycopy(rowBuffer, 0, yBytes, dstOffset, minOf(width, toRead))
            } else {
                for (col in 0 until width) {
                    val srcIdx = col * pixelStride
                    if (srcIdx < toRead) yBytes[dstOffset + col] = rowBuffer[srcIdx]
                }
            }
        }
    }

    val source = PlanarYUVLuminanceSource(yBytes, width, height, 0, 0, width, height, false)
    val direct = runCatching {
        reader.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text
    }.getOrNull().also { reader.reset() }
    if (direct != null) return direct

    return runCatching {
        reader.decodeWithState(BinaryBitmap(HybridBinarizer(source.invert()))).text
    }.getOrNull().also { reader.reset() }
}

fun decodeQrFromUri(context: Context, uri: Uri): String? = runCatching {
    val opts = BitmapFactory.Options().apply { inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888 }
    val raw = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        ?: return null
    val maxDim = 1400
    val bmp = if (raw.width > maxDim || raw.height > maxDim) {
        val scale = maxDim.toFloat() / maxOf(raw.width, raw.height)
        android.graphics.Bitmap.createScaledBitmap(
            raw,
            (raw.width * scale).toInt().coerceAtLeast(1),
            (raw.height * scale).toInt().coerceAtLeast(1),
            true,
        )
    } else raw

    val pixels = IntArray(bmp.width * bmp.height)
    bmp.getPixels(pixels, 0, bmp.width, 0, 0, bmp.width, bmp.height)
    val source = RGBLuminanceSource(bmp.width, bmp.height, pixels)
    val reader = createQrReader()
    val res = runCatching {
        reader.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text
    }.getOrNull() ?: runCatching {
        reader.decodeWithState(BinaryBitmap(HybridBinarizer(source.invert()))).text
    }.getOrNull()
    if (bmp !== raw) bmp.recycle()
    raw.recycle()
    res
}.getOrNull()
