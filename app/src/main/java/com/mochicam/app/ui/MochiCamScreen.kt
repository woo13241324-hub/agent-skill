package com.mochicam.app.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Typeface
import android.util.Log
import android.view.Surface
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceContour
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.mochicam.app.R
import com.mochicam.app.filters.FilterCategory
import com.mochicam.app.filters.FilterParams
import com.mochicam.app.filters.FilterPreset
import com.mochicam.app.filters.FilterShader
import com.mochicam.app.filters.Filters
import com.mochicam.app.filters.BeautyState
import com.mochicam.app.filters.FaceGeometry
import com.mochicam.app.util.PhotoSaver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs
import kotlin.math.roundToInt

private const val TAG = "MochiCam"

private fun findUltraWideBackId(context: Context): String? {
    return try {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as android.hardware.camera2.CameraManager
        val backIds = cm.cameraIdList.filter { id ->
            cm.getCameraCharacteristics(id)
                .get(android.hardware.camera2.CameraCharacteristics.LENS_FACING) ==
                android.hardware.camera2.CameraCharacteristics.LENS_FACING_BACK
        }
        val focalOf = backIds.associateWith { id ->
            cm.getCameraCharacteristics(id)
                .get(android.hardware.camera2.CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
                ?.minOrNull() ?: Float.MAX_VALUE
        }
        val mainFocal = focalOf.values.maxOrNull() ?: return null
        focalOf.entries
            .minByOrNull { it.value }
            ?.takeIf { it.value < mainFocal * 0.6f }
            ?.key
    } catch (t: Throwable) {
        Log.w(TAG, "ultra-wide detection failed", t)
        null
    }
}

private data class CropRemap(val ox: Float, val oy: Float, val sx: Float, val sy: Float)

private fun computeStreamRemap(streamAspect: Float?, targetRatio: Float?): CropRemap? {
    val sa = streamAspect ?: 0.75f
    val r = targetRatio ?: return null
    return if (sa > r) {
        CropRemap(ox = (1f - r / sa) / 2f, oy = 0f, sx = r / sa, sy = 1f)
    } else {
        CropRemap(ox = 0f, oy = (1f - sa / r) / 2f, sx = 1f, sy = sa / r)
    }
}

private data class CategoryTab(
    val label: String,
    val category: FilterCategory? = null,
    val hotOnly: Boolean = false,
)

private val CATEGORY_TABS = listOf(
    CategoryTab("전체"),
    CategoryTab("인기", hotOnly = true),
    CategoryTab("자연", category = FilterCategory.NATURAL),
    CategoryTab("필름", category = FilterCategory.FILM),
    CategoryTab("무드", category = FilterCategory.MOOD),
    CategoryTab("시네마", category = FilterCategory.CINEMA),
    CategoryTab("뷰티", category = FilterCategory.BEAUTY),
)

private fun presetsForTab(tabIndex: Int): List<FilterPreset> {
    val tab = CATEGORY_TABS.getOrElse(tabIndex) { CATEGORY_TABS[0] }
    return when {
        tab.hotOnly -> Filters.presets.filter { it.hot }
        tab.category != null -> Filters.presets.filter { it.category == tab.category }
        else -> Filters.presets
    }
}

enum class PhotoAspect(val label: String, val ratio: Float?) {
    ORIGINAL("원본", null),
    SQUARE("1:1", 1f),
    PORTRAIT("3:4", 3f / 4f),
    STORY("9:16", 9f / 16f);

    companion object {
        fun fromName(name: String): PhotoAspect =
            entries.firstOrNull { it.name == name } ?: ORIGINAL
    }
}

@Composable
fun MochiCamScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val prefs = remember { SettingsPrefs(context) }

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

    val mochiSample: ImageBitmap = ImageBitmap.imageResource(R.drawable.filter_sample)

    // ML Kit face detection for 얼굴조절/메이크업
    val faceDetector = remember {
        FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setContourMode(FaceDetectorOptions.CONTOUR_MODE_ALL)
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .build()
        )
    }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    var faceGeometry by remember { mutableStateOf<FaceGeometry?>(null) }
    var streamAspect by remember { mutableStateOf<Float?>(null) }
    val ultraWideId = remember { findUltraWideBackId(context) }
    val hasUltraWide = ultraWideId != null
    var wideLens by rememberSaveable { mutableStateOf(false) }
    var highQuality by rememberSaveable { mutableStateOf(prefs.highQuality) }

    var selectedIndex by rememberSaveable { mutableIntStateOf(Filters.presets.indexOfFirst { it.id == "pure" }.coerceAtLeast(0)) }
    var selectedCategory by rememberSaveable { mutableIntStateOf(1) } // 인기 탭
    var intensity by rememberSaveable { mutableFloatStateOf(1f) }
    var previewSize by remember { mutableStateOf(IntSize.Zero) }
    val selectedPreset = Filters.presets[selectedIndex]

    // 뷰티 (SODA 스타일: 피부 · 얼굴 · 메이크업)
    var beauty by remember { mutableStateOf(prefs.loadBeauty()) }
    var beautyTab by rememberSaveable { mutableIntStateOf(0) }
    val updateBeauty: ((BeautyState) -> BeautyState) -> Unit = { transform ->
        val next = transform(beauty)
        beauty = next
        prefs.saveBeauty(next)
    }

    var gridOn by rememberSaveable { mutableStateOf(prefs.grid) }
    var mirrorSelfie by rememberSaveable { mutableStateOf(prefs.mirrorSelfie) }
    var watermarkOn by rememberSaveable { mutableStateOf(prefs.watermark) }
    var aspectName by rememberSaveable { mutableStateOf(prefs.aspect) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showFilters by rememberSaveable { mutableStateOf(true) }
    var beautyOpen by rememberSaveable { mutableStateOf(false) }

    val adjustedParams = remember(selectedPreset, beauty) {
        adjustParams(selectedPreset.params, beauty)
    }
    val visiblePresets = remember(selectedCategory) { presetsForTab(selectedCategory) }

    val targetAspect = PhotoAspect.fromName(aspectName).ratio
    val previewRemap = remember(streamAspect, aspectName) { computeStreamRemap(streamAspect, targetAspect) }
    val previewGeometry = remember(faceGeometry, previewRemap) {
        val g = faceGeometry ?: return@remember null
        val r = previewRemap ?: return@remember g
        g.remap(r.ox, r.oy, r.sx, r.sy)
    }

    LaunchedEffect(adjustedParams, intensity, previewSize, beauty, previewGeometry) {
        if (previewSize.width > 0 && previewSize.height > 0) {
            previewController.applyToPreview(
                adjustedParams,
                intensity,
                previewSize.width,
                previewSize.height,
                beauty,
                previewGeometry,
            )
        }
    }

    var lensFacing by rememberSaveable { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var capturing by remember { mutableStateOf(false) }
    var torchOn by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var zoomLevel by remember { mutableFloatStateOf(1f) }

    LaunchedEffect(hasPermission, lensFacing, lifecycleOwner, highQuality, wideLens) {
        if (!hasPermission) return@LaunchedEffect
        try {
            cameraError = null
            faceGeometry = null
            zoomLevel = 1f
            val provider = awaitCameraProvider(context)
            provider.unbindAll()
            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }
            val capture = ImageCapture.Builder()
                .setCaptureMode(
                    if (highQuality) ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
                    else ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
                )
                .build()
            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .also {
                    it.setAnalyzer(analysisExecutor) { image ->
                        analyzeFace(
                            image = image,
                            detector = faceDetector,
                            onResult = { faceGeometry = it },
                            onStreamAspect = { streamAspect = it },
                        )
                    }
                }
            val selector = if (wideLens && lensFacing == CameraSelector.LENS_FACING_BACK && ultraWideId != null) {
                CameraSelector.Builder().addCameraFilter { infos ->
                    infos.filter { info ->
                        androidx.camera.camera2.interop.Camera2CameraInfo.from(info).cameraId == ultraWideId
                    }
                }.build()
            } else {
                CameraSelector.Builder().requireLensFacing(lensFacing).build()
            }
            analysis.targetRotation = previewView.display?.rotation ?: Surface.ROTATION_0
            val bound = provider.bindToLifecycle(lifecycleOwner, selector, preview, capture, analysis)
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

    val takePhoto: () -> Unit = {
        val capture = imageCapture
        if (capture != null && !capturing) {
            capturing = true
            try {
                capture.targetRotation = previewView.display?.rotation ?: Surface.ROTATION_0
                val paramsForShot = adjustedParams
                val beautyForShot = beauty
                val geometryForShot = faceGeometry
                val strength = intensity
                val front = lensFacing == CameraSelector.LENS_FACING_FRONT
                val mirror = mirrorSelfie
                val mark = watermarkOn
                val aspect = PhotoAspect.fromName(aspectName)
                val hq = highQuality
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
                                        processAndSave(
                                            context = context,
                                            jpegBytes = bytes,
                                            rotationDegrees = rotation,
                                            params = paramsForShot,
                                            intensity = strength,
                                            beauty = beautyForShot,
                                            geometry = geometryForShot,
                                            frontCamera = front,
                                            mirrorSelfie = mirror,
                                            watermark = mark,
                                            aspect = aspect,
                                            highQuality = hq,
                                        )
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

    val selectCategory: (Int) -> Unit = { tabIndex ->
        selectedCategory = tabIndex
        val list = presetsForTab(tabIndex)
        val current = Filters.presets[selectedIndex]
        if (list.none { it.id == current.id }) {
            selectedIndex = Filters.presets.indexOf(list.first())
            intensity = 1f
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        if (hasPermission) {
            val previewModifier = if (targetAspect != null) {
                Modifier.align(Alignment.Center).aspectRatio(targetAspect)
            } else {
                Modifier.fillMaxSize()
            }
            AndroidView(
                factory = { previewView },
                modifier = previewModifier
                    .onSizeChanged { previewSize = it }
                    .pointerInput(Unit) {
                        detectTransformGestures { _, _, zoom, _ ->
                            val cam = camera
                            if (cam != null && zoom > 0.01f) {
                                val state = cam.cameraInfo.zoomState.value
                                val maxZoom = state?.maxZoomRatio ?: 1f
                                val current = state?.zoomRatio ?: zoomLevel
                                val target = (current * zoom).coerceIn(1f, maxZoom)
                                if (target != current) {
                                    cam.cameraControl.setZoomRatio(target)
                                    zoomLevel = target
                                }
                            }
                        }
                    },
            )
            if (gridOn) {
                Canvas(
                    modifier = if (targetAspect != null) {
                        Modifier.align(Alignment.Center).aspectRatio(targetAspect)
                    } else {
                        Modifier.fillMaxSize()
                    },
                ) {
                    val lineColor = Color.White.copy(alpha = 0.32f)
                    val stroke = 1.dp.toPx()
                    for (i in 1..2) {
                        val x = size.width * i / 3f
                        val y = size.height * i / 3f
                        drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = stroke)
                        drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = stroke)
                    }
                }
            }
            if (hasUltraWide && lensFacing == CameraSelector.LENS_FACING_BACK) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 66.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ZoomChip(label = "0.5x", active = wideLens) { wideLens = true }
                    ZoomChip(label = "1x", active = !wideLens) { wideLens = false }
                    if (zoomLevel > 1.02f) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Color.Black.copy(alpha = 0.45f))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = "x" + "%.1f".format(zoomLevel * (if (wideLens) 0.5f else 1f)),
                                color = Color.White,
                                fontSize = 11.sp,
                            )
                        }
                    }
                }
            } else if (zoomLevel > 1.02f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 66.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.45f))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = "x" + "%.1f".format(zoomLevel),
                        color = Color.White,
                        fontSize = 11.sp,
                    )
                }
            }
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
                        .padding(horizontal = 14.dp, vertical = 8.dp),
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
                    Spacer(modifier = Modifier.width(6.dp))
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
                    Spacer(modifier = Modifier.width(6.dp))
                    PillButton(text = "설정", onClick = { showSettings = true })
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
                        .padding(top = 22.dp, bottom = 12.dp),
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

                    if (showFilters && selectedIndex != 0) {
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
                    } else if (showFilters) {
                        Text(
                            text = "필터를 골라 나만의 무드를 입혀보세요",
                            color = Color.White.copy(alpha = 0.55f),
                            fontSize = 12.sp,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }

                    if (showFilters) {
                        Spacer(modifier = Modifier.height(2.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            CATEGORY_TABS.forEachIndexed { index, tab ->
                                val selected = index == selectedCategory
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(
                                            if (selected) MochiPink.copy(alpha = 0.22f)
                                            else Color.Transparent
                                        )
                                        .clickable { selectCategory(index) }
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                ) {
                                    Text(
                                        text = tab.label,
                                        color = if (selected) MochiPink else Color.White.copy(alpha = 0.7f),
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        LazyRow(
                            state = rememberLazyListState(),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(visiblePresets, key = { it.id }) { preset ->
                                val globalIndex = Filters.presets.indexOf(preset)
                                FilterChip(
                                    preset = preset,
                                    sample = mochiSample,
                                    selected = globalIndex == selectedIndex,
                                    onClick = {
                                        selectedIndex = globalIndex
                                        intensity = 1f
                                    },
                                )
                            }
                        }
                    }

                    if (beautyOpen) {
                        Spacer(modifier = Modifier.height(8.dp))
                        BeautyPanel(
                            beauty = beauty,
                            hasFace = faceGeometry != null,
                            update = updateBeauty,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ToggleCircle(
                            label = "필터",
                            active = showFilters,
                            onClick = { showFilters = !showFilters },
                        )
                        Spacer(modifier = Modifier.width(24.dp))
                        ShutterButton(
                            capturing = capturing,
                            enabled = imageCapture != null,
                            onClick = takePhoto,
                        )
                        Spacer(modifier = Modifier.width(24.dp))
                        ToggleCircle(
                            label = "뷰티",
                            active = beautyOpen,
                            onClick = { beautyOpen = !beautyOpen },
                        )
                    }

                    Spacer(modifier = Modifier.height(7.dp))

                    Text(
                        text = when {
                            capturing -> "필터 입히는 중..."
                            beautyOpen -> "뷰티 보정 중"
                            !showFilters -> "필터 버튼을 눌러 필터를 골라보세요"
                            else -> "사진은 Pictures/MochiCam에 저장돼요"
                        },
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

        if (showSettings) {
            SettingsSheet(
                gridOn = gridOn,
                mirrorSelfie = mirrorSelfie,
                watermarkOn = watermarkOn,
                highQuality = highQuality,
                aspect = PhotoAspect.fromName(aspectName),
                onGrid = { gridOn = it; prefs.grid = it },
                onMirror = { mirrorSelfie = it; prefs.mirrorSelfie = it },
                onWatermark = { watermarkOn = it; prefs.watermark = it },
                onHighQuality = { highQuality = it; prefs.highQuality = it },
                onAspect = { aspectName = it.name; prefs.aspect = it.name },
                onClose = { showSettings = false },
            )
        }
    }
}

private fun analyzeFace(
    image: ImageProxy,
    detector: com.google.mlkit.vision.face.FaceDetector,
    onResult: (FaceGeometry?) -> Unit,
    onStreamAspect: (Float) -> Unit,
) {
    val mediaImage = image.image
    val swap = image.imageInfo.rotationDegrees == 90 || image.imageInfo.rotationDegrees == 270
    val uprightW = if (swap) image.height else image.width
    val uprightH = if (swap) image.width else image.height
    if (uprightW > 0 && uprightH > 0) {
        onStreamAspect(uprightW.toFloat() / uprightH.toFloat())
    }
    if (mediaImage == null) {
        image.close()
        return
    }
    try {
        val input = InputImage.fromMediaImage(mediaImage, image.imageInfo.rotationDegrees)
        detector.process(input)
            .addOnSuccessListener { faces ->
                val face = faces.firstOrNull()
                onResult(
                    if (face != null) {
                        buildFaceGeometry(face, image.width, image.height, image.imageInfo.rotationDegrees)
                    } else null
                )
            }
            .addOnFailureListener { Log.w(TAG, "face detect failed", it) }
            .addOnCompleteListener { image.close() }
    } catch (t: Throwable) {
        Log.w(TAG, "analyzer error", t)
        image.close()
    }
}

private fun buildFaceGeometry(face: Face, imgW: Int, imgH: Int, rotation: Int): FaceGeometry? {
    val swap = rotation == 90 || rotation == 270
    val uprightW = if (swap) imgH else imgW
    val uprightH = if (swap) imgW else imgH
    if (uprightW <= 0 || uprightH <= 0) return null

    fun nx(x: Float) = (x / uprightW.toFloat()).coerceIn(0f, 1f)
    fun ny(y: Float) = (y / uprightH.toFloat()).coerceIn(0f, 1f)

    val box = face.boundingBox
    val faceCx = nx((box.left + box.right) / 2f)
    val faceCy = ny((box.top + box.bottom) / 2f)
    val faceRx = (nx(box.width().toFloat()) * 0.5f).coerceAtLeast(0.05f)
    val faceRy = (ny(box.height().toFloat()) * 0.55f).coerceAtLeast(0.05f)

    fun contourPoints(type: Int): List<Pair<Float, Float>>? {
        val contour = face.getContour(type) ?: return null
        return contour.points.map { nx(it.x) to ny(it.y) }
    }

    val lipPts = listOfNotNull(
        contourPoints(FaceContour.UPPER_LIP_TOP),
        contourPoints(FaceContour.UPPER_LIP_BOTTOM),
        contourPoints(FaceContour.LOWER_LIP_TOP),
        contourPoints(FaceContour.LOWER_LIP_BOTTOM),
    ).flatten()
    val lipCenter: Pair<Float, Float>
    val lipRadii: Pair<Float, Float>
    if (lipPts.isNotEmpty()) {
        val xs = lipPts.map { it.first }
        val ys = lipPts.map { it.second }
        lipCenter = ((xs.min() + xs.max()) / 2f) to ((ys.min() + ys.max()) / 2f)
        lipRadii = (((xs.max() - xs.min()) * 0.62f) + 0.004f) to
            (((ys.max() - ys.min()) * 0.9f) + 0.006f)
    } else {
        lipCenter = faceCx to (faceCy + faceRy * 0.45f)
        lipRadii = (faceRx * 0.45f) to (faceRy * 0.16f)
    }

    fun eyeCenter(type: Int): Pair<Float, Float>? {
        val pts = contourPoints(type) ?: return null
        val xs = pts.map { it.first }
        val ys = pts.map { it.second }
        return ((xs.min() + xs.max()) / 2f) to ((ys.min() + ys.max()) / 2f)
    }

    val eyeL = eyeCenter(FaceContour.LEFT_EYE)
        ?: ((faceCx - faceRx * 0.35f) to (faceCy - faceRy * 0.15f))
    val eyeR = eyeCenter(FaceContour.RIGHT_EYE)
        ?: ((faceCx + faceRx * 0.35f) to (faceCy - faceRy * 0.15f))
    val eyeRadius = (faceRx * 0.16f).coerceAtLeast(0.02f)
    val cheekL = (faceCx - faceRx * 0.55f) to (faceCy + faceRy * 0.12f)
    val cheekR = (faceCx + faceRx * 0.55f) to (faceCy + faceRy * 0.12f)

    return FaceGeometry(
        faceCenter = faceCx to faceCy,
        faceRadii = faceRx to faceRy,
        lipCenter = lipCenter,
        lipRadii = lipRadii,
        eyeL = eyeL,
        eyeR = eyeR,
        eyeRadius = eyeRadius,
        cheekL = cheekL,
        cheekR = cheekR,
    )
}

@Composable
private fun SettingsSheet(
    gridOn: Boolean,
    mirrorSelfie: Boolean,
    watermarkOn: Boolean,
    highQuality: Boolean,
    aspect: PhotoAspect,
    onGrid: (Boolean) -> Unit,
    onMirror: (Boolean) -> Unit,
    onWatermark: (Boolean) -> Unit,
    onHighQuality: (Boolean) -> Unit,
    onAspect: (PhotoAspect) -> Unit,
    onClose: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f))
                .clickable(onClick = onClose)
        )
        val panelInteraction = remember { MutableInteractionSource() }
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(Color(0xFF1B1216))
                .clickable(interactionSource = panelInteraction, indication = null) {}
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "설정",
                    color = Color.White,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                PillButton(text = "닫기", onClick = onClose)
            }

            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "촬영 · 저장",
                color = MochiPink,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "사진 비율",
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 12.sp,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PhotoAspect.entries.forEach { item ->
                    val selected = item == aspect
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (selected) MochiPink else Color.White.copy(alpha = 0.10f))
                            .clickable { onAspect(item) }
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                    ) {
                        Text(
                            text = item.label,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            ToggleRow("고화질 저장 (최대 4K)", highQuality, onHighQuality)
            ToggleRow("격자 (3×3)", gridOn, onGrid)
            ToggleRow("셀피 좌우 반전 저장", mirrorSelfie, onMirror)
            ToggleRow("워터마크 (MochiCam)", watermarkOn, onWatermark)

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "설정은 앱을 다시 열어도 유지돼요.",
                color = Color.White.copy(alpha = 0.4f),
                fontSize = 11.sp,
            )
        }
    }
}

@Composable
private fun BeautySliderRow(
    label: String,
    value: Float,
    onChange: (Float) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 13.sp,
            modifier = Modifier.width(92.dp),
        )
        Slider(
            value = value,
            onValueChange = { onChange(it.coerceIn(0f, 1f)) },
            valueRange = 0f..1f,
            modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(
                thumbColor = MochiPink,
                activeTrackColor = MochiPink,
                inactiveTrackColor = Color.White.copy(alpha = 0.25f),
            ),
        )
        Text(
            text = "${(value * 100).toInt()}",
            color = Color.White.copy(alpha = 0.8f),
            fontSize = 12.sp,
            textAlign = TextAlign.End,
            modifier = Modifier.width(36.dp),
        )
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 13.sp,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = MochiPink,
                uncheckedThumbColor = Color.White.copy(alpha = 0.7f),
                uncheckedTrackColor = Color.White.copy(alpha = 0.18f),
            ),
        )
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
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = text, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun FilterChip(
    preset: FilterPreset,
    sample: ImageBitmap,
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
private fun ZoomChip(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (active) MochiPink else Color.Black.copy(alpha = 0.45f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 5.dp),
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

@Composable
private fun BeautyPanel(
    beauty: BeautyState,
    hasFace: Boolean,
    update: ((BeautyState) -> BeautyState) -> Unit,
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color.Black.copy(alpha = 0.55f))
            .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(18.dp))
            .padding(horizontal = 14.dp, vertical = 6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf("피부", "얼굴", "메이크업").forEachIndexed { index, label ->
                val selected = tab == index
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (selected) MochiPink.copy(alpha = 0.25f) else Color.Transparent)
                        .clickable { tab = index }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = label,
                        color = if (selected) MochiPink else Color.White.copy(alpha = 0.75f),
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = "초기화",
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 11.sp,
                modifier = Modifier
                    .clickable { update { BeautyState() } }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            )
        }

        if (!hasFace && tab != 0) {
            Text(
                text = "얼굴을 화면에 잡아주면 적용돼요",
                color = Color(0xFFFFD3DE),
                fontSize = 10.sp,
                modifier = Modifier.padding(vertical = 2.dp),
            )
        }

        when (tab) {
            0 -> {
                BeautySliderRow("매끈하게", beauty.soft) { v -> update { it.copy(soft = v) } }
                BeautySliderRow("광채", beauty.glow) { v -> update { it.copy(glow = v) } }
                BeautySliderRow("생기 (웜톤)", beauty.warm) { v -> update { it.copy(warm = v) } }
            }
            1 -> {
                BeautySliderRow("얼굴 축소", beauty.faceShrink) { v -> update { it.copy(faceShrink = v) } }
                BeautySliderRow("눈 크기", beauty.eyeBig) { v -> update { it.copy(eyeBig = v) } }
            }
            else -> {
                BeautySliderRow("립 틴트", beauty.lipStrength) { v -> update { it.copy(lipStrength = v) } }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "색",
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 12.sp,
                        modifier = Modifier.width(92.dp),
                    )
                    listOf(
                        0xFFE86A92.toInt(), // 로즈
                        0xFFFF8A70.toInt(), // 코랄
                        0xFFD94F5C.toInt(), // 레드
                        0xFFC98B79.toInt(), // 누드
                    ).forEach { colorValue ->
                        val selected = beauty.lipColor == colorValue
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(Color(colorValue))
                                .border(
                                    2.dp,
                                    if (selected) Color.White else Color.Transparent,
                                    CircleShape,
                                )
                                .clickable { update { it.copy(lipColor = colorValue) } },
                        )
                    }
                }
                BeautySliderRow("블러셔", beauty.blush) { v -> update { it.copy(blush = v) } }
                BeautySliderRow("아이섀도", beauty.eyeMakeup) { v -> update { it.copy(eyeMakeup = v) } }
            }
        }
    }
}

@Composable
private fun ToggleCircle(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(56.dp)
            .clip(CircleShape)
            .background(if (active) MochiPink else Color.Black.copy(alpha = 0.45f))
            .border(
                1.dp,
                Color.White.copy(alpha = if (active) 0.9f else 0.25f),
                CircleShape,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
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
    fun applyToPreview(
        params: FilterParams,
        intensity: Float,
        width: Int,
        height: Int,
        beauty: BeautyState,
        geometry: FaceGeometry?,
    ) {
        try {
            // Fresh shader per update so new uniforms (slider strength, beauty settings,
            // face geometry) are always picked up by the RenderEffect.
            val current = RuntimeShader(FilterShader.AGSL)
            FilterShader.bind(current, params, intensity, width.toFloat(), height.toFloat(), beauty, geometry)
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

private class SettingsPrefs(context: Context) {
    private val p = context.applicationContext
        .getSharedPreferences("mochicam_settings", Context.MODE_PRIVATE)

    var grid: Boolean
        get() = p.getBoolean("grid", false)
        set(value) = p.edit().putBoolean("grid", value).apply()
    var mirrorSelfie: Boolean
        get() = p.getBoolean("mirror_selfie", true)
        set(value) = p.edit().putBoolean("mirror_selfie", value).apply()
    var watermark: Boolean
        get() = p.getBoolean("watermark", false)
        set(value) = p.edit().putBoolean("watermark", value).apply()
    var aspect: String
        get() = p.getString("aspect", PhotoAspect.ORIGINAL.name) ?: PhotoAspect.ORIGINAL.name
        set(value) = p.edit().putString("aspect", value).apply()
    var highQuality: Boolean
        get() = p.getBoolean("high_quality", true)
        set(value) = p.edit().putBoolean("high_quality", value).apply()

    fun loadBeauty(): BeautyState = BeautyState(
        soft = p.getFloat("b_soft", 0f),
        glow = p.getFloat("b_glow", 0f),
        warm = p.getFloat("b_warm", 0f),
        faceShrink = p.getFloat("b_face_shrink", 0f),
        eyeBig = p.getFloat("b_eye_big", 0f),
        lipStrength = p.getFloat("b_lip_strength", 0f),
        lipColor = p.getInt("b_lip_color", 0xFFE86A92.toInt()),
        blush = p.getFloat("b_blush", 0f),
        eyeMakeup = p.getFloat("b_eye_makeup", 0f),
    )

    fun saveBeauty(b: BeautyState) {
        p.edit()
            .putFloat("b_soft", b.soft)
            .putFloat("b_glow", b.glow)
            .putFloat("b_warm", b.warm)
            .putFloat("b_face_shrink", b.faceShrink)
            .putFloat("b_eye_big", b.eyeBig)
            .putFloat("b_lip_strength", b.lipStrength)
            .putInt("b_lip_color", b.lipColor)
            .putFloat("b_blush", b.blush)
            .putFloat("b_eye_makeup", b.eyeMakeup)
            .apply()
    }
}

private fun adjustParams(
    base: FilterParams,
    beauty: BeautyState,
): FilterParams = base.copy(
    soft = (base.soft + beauty.soft).coerceIn(0f, 1f),
    glow = (base.glow + beauty.glow).coerceIn(0f, 1f),
    temperature = (base.temperature + beauty.warm * 0.25f).coerceIn(-1f, 1f),
)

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

private fun processAndSave(
    context: Context,
    jpegBytes: ByteArray,
    rotationDegrees: Int,
    params: FilterParams,
    intensity: Float,
    beauty: BeautyState,
    geometry: FaceGeometry?,
    frontCamera: Boolean,
    mirrorSelfie: Boolean,
    watermark: Boolean,
    aspect: PhotoAspect,
    highQuality: Boolean,
): Boolean {
    var bitmap = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size)
        ?: throw IllegalStateException("사진을 디코딩하지 못했어요")

    if (rotationDegrees != 0) {
        val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) bitmap.recycle()
        bitmap = rotated
    }

    var geometryNow = geometry
    if (frontCamera && mirrorSelfie) {
        val matrix = Matrix().apply {
            postScale(-1f, 1f, bitmap.width / 2f, bitmap.height / 2f)
        }
        val mirrored = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (mirrored !== bitmap) bitmap.recycle()
        bitmap = mirrored
        geometryNow = geometryNow?.mirrored()
    }

    val ratio = aspect.ratio
    if (ratio != null) {
        val w0 = bitmap.width
        val h0 = bitmap.height
        val cropped = cropToAspect(bitmap, ratio)
        if (cropped !== bitmap) {
            geometryNow = geometryNow?.remap(
                ox = (w0 - cropped.width) / 2f / w0,
                oy = (h0 - cropped.height) / 2f / h0,
                sx = cropped.width.toFloat() / w0,
                sy = cropped.height.toFloat() / h0,
            )
            bitmap.recycle()
            bitmap = cropped
        }
    }

    val maxDim = if (highQuality) 4096 else 2560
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

    val filtered = FilterShader.renderFilteredBitmap(bitmap, params, intensity, beauty, geometryNow)
    var output = filtered
    if (watermark) {
        val marked = addWatermark(filtered)
        if (marked !== filtered) {
            filtered.recycle()
            output = marked
        }
    }
    val saved = PhotoSaver.saveToGallery(context, output, if (highQuality) 96 else 92)
    if (output !== bitmap) output.recycle()
    bitmap.recycle()
    return saved
}

private fun cropToAspect(source: Bitmap, ratio: Float): Bitmap {
    val w = source.width
    val h = source.height
    val current = w.toFloat() / h.toFloat()
    if (abs(current - ratio) < 0.01f) return source
    return if (current > ratio) {
        val newW = (h * ratio).roundToInt().coerceIn(1, w)
        Bitmap.createBitmap(source, (w - newW) / 2, 0, newW, h)
    } else {
        val newH = (w / ratio).roundToInt().coerceIn(1, h)
        Bitmap.createBitmap(source, 0, (h - newH) / 2, w, newH)
    }
}

private fun addWatermark(source: Bitmap): Bitmap {
    val mutable = source.copy(Bitmap.Config.ARGB_8888, true) ?: return source
    val canvas = android.graphics.Canvas(mutable)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        alpha = 205
        textSize = maxOf(mutable.width, mutable.height) * 0.032f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        setShadowLayer(textSize * 0.12f, 0f, 0f, android.graphics.Color.BLACK)
    }
    val text = "MochiCam"
    val x = mutable.width - paint.measureText(text) - mutable.width * 0.04f
    val y = mutable.height - mutable.height * 0.04f
    canvas.drawText(text, x, y, paint)
    return mutable
}
