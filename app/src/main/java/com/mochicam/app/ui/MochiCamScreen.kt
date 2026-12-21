package com.mochicam.app.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.util.Log
import android.view.Surface
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.mochicam.app.filters.FilterPreset
import com.mochicam.app.filters.FilterShader
import com.mochicam.app.filters.Filters
import com.mochicam.app.util.PhotoSaver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val TAG = "MochiCam"

@Composable
fun MochiCamScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasPermission = granted }

    LaunchedEffect(Unit) {
        if (!hasPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    var filterError by remember { mutableStateOf<String?>(null) }
    val previewController = remember {
        PreviewFilterController(previewView) { message -> filterError = message }
    }

    var selectedIndex by rememberSaveable { mutableIntStateOf(0) }
    var intensity by rememberSaveable { mutableFloatStateOf(1f) }
    var previewSize by remember { mutableStateOf(IntSize.Zero) }
    val selectedPreset = Filters.presets[selectedIndex]

    LaunchedEffect(selectedIndex, intensity, previewSize) {
        if (previewSize.width > 0 && previewSize.height > 0) {
            previewController.applyToPreview(
                selectedPreset,
                intensity,
                previewSize.width,
                previewSize.height,
            )
        }
    }

    var lensFacing by rememberSaveable { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var capturing by remember { mutableStateOf(false) }
    var torchOn by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(hasPermission, lensFacing, lifecycleOwner) {
        if (!hasPermission) return@LaunchedEffect
        try {
            cameraError = null
            val provider = awaitCameraProvider(context)
            provider.unbindAll()
            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }
            val capture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .build()
            val selector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
            val bound = provider.bindToLifecycle(lifecycleOwner, selector, preview, capture)
            imageCapture = capture
            camera = bound
            torchOn = false
        } catch (t: Throwable) {
            Log.e(TAG, "Camera bind failed", t)
            cameraError = "카메라를 열 수 없어요: ${t.message ?: t.javaClass.simpleName}"
            imageCapture = null
            camera = null
        }
    }

    // Small raw frame used to show a live thumbnail for every filter chip.
    var sampleBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(imageCapture, lensFacing) {
        if (imageCapture == null) return@LaunchedEffect
        sampleBitmap = null
        while (isActive) {
            delay(if (sampleBitmap == null) 700 else 15000)
            val raw = try {
                previewView.bitmap
            } catch (t: Throwable) {
                Log.w(TAG, "Preview bitmap snapshot failed", t)
                null
            }
            if (raw != null) {
                val thumb = withContext(Dispatchers.Default) { centerSquareThumb(raw, 192) }
                if (thumb != null) sampleBitmap = thumb.asImageBitmap()
            }
        }
    }

    val takePhoto: () -> Unit = {
        val capture = imageCapture
        if (capture != null && !capturing) {
            capturing = true
            try {
                capture.targetRotation = previewView.display?.rotation ?: Surface.ROTATION_0
                val preset = selectedPreset
                val strength = intensity
                capture.takePicture(
                    ContextCompat.getMainExecutor(context),
                    object : ImageCapture.OnImageCapturedCallback() {
                        override fun onCaptureSuccess(image: ImageProxy) {
                            val bytes: ByteArray
                            val rotation: Int
                            try {
                                val buffer = image.planes[0].buffer
                                bytes = ByteArray(buffer.remaining()).also { buffer.get(it) }
                                rotation = image.imageInfo.rotationDegrees
                            } catch (t: Throwable) {
                                Log.e(TAG, "JPEG read failed", t)
                                image.close()
                                capturing = false
                                Toast.makeText(context, "사진을 읽지 못했어요", Toast.LENGTH_SHORT).show()
                                return
                            }
                            image.close()

                            scope.launch {
                                try {
                                    withContext(Dispatchers.Default) {
                                        processAndSave(context, bytes, rotation, preset, strength)
                                    }
                                    Toast.makeText(context, "모찌캠에 저장했어요", Toast.LENGTH_SHORT).show()
                                } catch (t: Throwable) {
                                    Log.e(TAG, "Capture processing failed", t)
                                    val reason = (t.message ?: "알 수 없는 오류")
                                        .replace('\n', ' ')
                                        .take(170)
                                    Toast.makeText(
                                        context,
                                        "사진 처리 실패: $reason",
                                        Toast.LENGTH_LONG,
                                    ).show()
                                } finally {
                                    capturing = false
                                }
                            }
                        }

                        override fun onError(exception: ImageCaptureException) {
                            Log.e(TAG, "ImageCapture error", exception)
                            capturing = false
                            Toast.makeText(
                                context,
                                "촬영 실패: ${exception.message ?: "오류"}",
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                )
            } catch (t: Throwable) {
                Log.e(TAG, "takePicture failed", t)
                capturing = false
                Toast.makeText(context, "촬영을 시작하지 못했어요", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val toggleTorch: () -> Unit = {
        val cam = camera
        if (cam != null) {
            val next = !torchOn
            try {
                cam.cameraControl.enableTorch(next)
                torchOn = next
            } catch (t: Throwable) {
                Log.e(TAG, "Torch failed", t)
                Toast.makeText(context, "라이트를 켤 수 없어요", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        if (hasPermission) {
            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize().onSizeChanged { previewSize = it },
            )
        } else {
            PermissionScreen(onRequest = {
                permissionLauncher.launch(Manifest.permission.CAMERA)
            })
        }

        if (hasPermission) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "모찌캠",
                            color = Color.White,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "MOCHICAM",
                            color = Color.White.copy(alpha = 0.6f),
                            fontSize = 10.sp,
                            letterSpacing = 2.sp,
                        )
                    }
                    PillButton(
                        text = if (torchOn) "라이트 ON" else "라이트",
                        active = torchOn,
                        onClick = toggleTorch,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    PillButton(
                        text = "전환",
                        onClick = {
                            lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                                CameraSelector.LENS_FACING_FRONT
                            } else {
                                CameraSelector.LENS_FACING_BACK
                            }
                            torchOn = false
                        },
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.72f),
                                    Color.Black.copy(alpha = 0.92f),
                                )
                            )
                        )
                        .padding(top = 24.dp, bottom = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    filterError?.let { message ->
                        Text(
                            text = "필터 오류: $message",
                            color = Color(0xFFFFB4B4),
                            fontSize = 10.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                        )
                    }

                    if (selectedIndex != 0) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 22.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = selectedPreset.name,
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.width(86.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Slider(
                                value = intensity,
                                onValueChange = { intensity = it.coerceIn(0f, 1f) },
                                valueRange = 0f..1f,
                                modifier = Modifier.weight(1f),
                                colors = SliderDefaults.colors(
                                    thumbColor = MochiPink,
                                    activeTrackColor = MochiPink,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.3f),
                                ),
                            )
                            Text(
                                text = "${(intensity * 100).toInt()}%",
                                color = Color.White.copy(alpha = 0.85f),
                                fontSize = 12.sp,
                                textAlign = TextAlign.End,
                                modifier = Modifier.width(42.dp),
                            )
                        }
                    } else {
                        Text(
                            text = "필터를 골라 나만의 무드를 입혀보세요",
                            color = Color.White.copy(alpha = 0.55f),
                            fontSize = 12.sp,
                            modifier = Modifier.padding(bottom = 6.dp),
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    LazyRow(
                        state = rememberLazyListState(),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        itemsIndexed(Filters.presets) { index, preset ->
                            FilterChip(
                                preset = preset,
                                sample = sampleBitmap,
                                selected = index == selectedIndex,
                                onClick = {
                                    selectedIndex = index
                                    intensity = 1f
                                },
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    ShutterButton(
                        capturing = capturing,
                        enabled = imageCapture != null,
                        onClick = takePhoto,
                    )

                    Spacer(modifier = Modifier.height(7.dp))

                    Text(
                        text = if (capturing) "필터 입히는 중..." else "사진은 Pictures/MochiCam에 저장돼요",
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 11.sp,
                    )
                }
            }

            cameraError?.let { message ->
                Box(
                    modifier = Modifier.fillMaxSize().padding(28.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = message,
                        color = Color.White,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.Black.copy(alpha = 0.7f))
                            .padding(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionScreen(onRequest: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("모찌캠", color = MochiPink, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            "사진을 찍으려면 카메라 권한이 필요해요.",
            color = Color.White.copy(alpha = 0.8f),
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(20.dp))
        PillButton(text = "카메라 권한 허용", active = true, onClick = onRequest)
    }
}

@Composable
private fun PillButton(
    text: String,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    val bg = if (active) MochiPink else Color.Black.copy(alpha = 0.45f)
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = text, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun FilterChip(
    preset: FilterPreset,
    sample: ImageBitmap?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val borderColor = if (selected) MochiPink else Color.White.copy(alpha = 0.18f)
    Column(
        modifier = Modifier
            .width(72.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(58.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MochiInk)
                .border(if (selected) 2.dp else 1.dp, borderColor, RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (sample != null) {
                val shader = remember(preset.id) { RuntimeShader(FilterShader.AGSL) }
                Image(
                    bitmap = sample,
                    contentDescription = preset.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val w = size.width.coerceAtLeast(1f)
                            val h = size.height.coerceAtLeast(1f)
                            FilterShader.bind(shader, preset.params, 1f, w, h)
                            renderEffect = RenderEffect
                                .createRuntimeShaderEffect(shader, FilterShader.SOURCE_UNIFORM)
                                .asComposeRenderEffect()
                        },
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    MochiPink.copy(alpha = 0.85f),
                                    Color(0xFF9C6BFF),
                                )
                            )
                        )
                )
            }
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = preset.name,
            color = if (selected) Color.White else Color.White.copy(alpha = 0.78f),
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ShutterButton(
    capturing: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(80.dp)
            .clip(CircleShape)
            .border(4.dp, Color.White.copy(alpha = if (enabled) 0.95f else 0.4f), CircleShape)
            .padding(7.dp)
            .clip(CircleShape)
            .background(if (enabled) Color.White else Color.White.copy(alpha = 0.45f))
            .clickable(enabled = enabled && !capturing, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (capturing) {
            CircularProgressIndicator(
                modifier = Modifier.size(30.dp),
                color = MochiPink,
                strokeWidth = 3.dp,
            )
        }
    }
}

private class PreviewFilterController(
    private val view: PreviewView,
    private val onError: (String?) -> Unit,
) {
    private var shader: RuntimeShader? = null
    private var presetId: String? = null

    fun applyToPreview(preset: FilterPreset, intensity: Float, width: Int, height: Int) {
        try {
            val current = if (shader == null || presetId != preset.id) {
                RuntimeShader(FilterShader.AGSL).also {
                    shader = it
                    presetId = preset.id
                }
            } else {
                shader!!
            }
            FilterShader.bind(current, preset.params, intensity, width.toFloat(), height.toFloat())
            view.setRenderEffect(
                RenderEffect.createRuntimeShaderEffect(current, FilterShader.SOURCE_UNIFORM)
            )
            onError(null)
        } catch (t: Throwable) {
            Log.e(TAG, "Preview filter failed", t)
            onError(t.message?.replace('\n', ' ')?.take(180) ?: t.javaClass.simpleName)
        }
    }
}

private suspend fun awaitCameraProvider(context: Context): ProcessCameraProvider =
    suspendCancellableCoroutine { cont ->
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener(
            {
                try {
                    cont.resume(future.get())
                } catch (t: Throwable) {
                    cont.resumeWithException(t)
                }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

private fun centerSquareThumb(source: Bitmap, target: Int): Bitmap? {
    return try {
        var current = source
        val side = minOf(current.width, current.height)
        if (current.width != side || current.height != side) {
            val cropped = Bitmap.createBitmap(
                current,
                (current.width - side) / 2,
                (current.height - side) / 2,
                side,
                side,
            )
            if (cropped !== current) {
                current.recycle()
                current = cropped
            }
        }
        val scaled = Bitmap.createScaledBitmap(current, target, target, true)
        if (scaled !== current) current.recycle()
        scaled
    } catch (t: Throwable) {
        Log.w(TAG, "Thumbnail crop failed", t)
        runCatching { source.recycle() }
        null
    }
}

private fun processAndSave(
    context: Context,
    jpegBytes: ByteArray,
    rotationDegrees: Int,
    preset: FilterPreset,
    intensity: Float,
): Boolean {
    var bitmap = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size)
        ?: throw IllegalStateException("사진을 디코딩하지 못했어요")

    if (rotationDegrees != 0) {
        val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) bitmap.recycle()
        bitmap = rotated
    }

    val maxDim = 2560
    val longest = maxOf(bitmap.width, bitmap.height)
    if (longest > maxDim) {
        val scale = maxDim.toFloat() / longest
        val scaled = Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * scale).toInt().coerceAtLeast(1),
            (bitmap.height * scale).toInt().coerceAtLeast(1),
            true,
        )
        if (scaled !== bitmap) bitmap.recycle()
        bitmap = scaled
    }

    val filtered = FilterShader.renderFilteredBitmap(bitmap, preset, intensity)
    val saved = PhotoSaver.saveToGallery(context, filtered)
    if (filtered !== bitmap) filtered.recycle()
    bitmap.recycle()
    return saved
}
