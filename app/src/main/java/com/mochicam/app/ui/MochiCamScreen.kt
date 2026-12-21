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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import com.mochicam.app.R
import com.mochicam.app.filters.FilterCategory
import com.mochicam.app.filters.FilterParams
import com.mochicam.app.filters.FilterPreset
import com.mochicam.app.filters.FilterShader
import com.mochicam.app.filters.Filters
import com.mochicam.app.util.PhotoSaver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val TAG = "MochiCam"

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

    val defaultHot = Filters.presets.indexOfFirst { it.id == "pure" }.coerceAtLeast(0)
    var selectedIndex by rememberSaveable { mutableIntStateOf(defaultHot) }
    var selectedCategory by rememberSaveable { mutableIntStateOf(1) } // 인기 탭
    var intensity by rememberSaveable { mutableFloatStateOf(1f) }
    var previewSize by remember { mutableStateOf(IntSize.Zero) }
    val selectedPreset = Filters.presets[selectedIndex]

    // Ulike / SODA style beauty adjustments (persisted in SharedPreferences).
    var beautySoft by rememberSaveable { mutableFloatStateOf(prefs.beautySoft) }
    var beautyGlow by rememberSaveable { mutableFloatStateOf(prefs.beautyGlow) }
    var beautyWarm by rememberSaveable { mutableFloatStateOf(prefs.beautyWarm) }
    var gridOn by rememberSaveable { mutableStateOf(prefs.grid) }
    var mirrorSelfie by rememberSaveable { mutableStateOf(prefs.mirrorSelfie) }
    var watermarkOn by rememberSaveable { mutableStateOf(prefs.watermark) }
    var aspectName by rememberSaveable { mutableStateOf(prefs.aspect) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showFilters by rememberSaveable { mutableStateOf(true) }
    var beautyOpen by rememberSaveable { mutableStateOf(false) }

    val adjustedParams = remember(selectedPreset, beautySoft, beautyGlow, beautyWarm) {
        adjustParams(selectedPreset.params, beautySoft, beautyGlow, beautyWarm)
    }
    val visiblePresets = remember(selectedCategory) { presetsForTab(selectedCategory) }

    LaunchedEffect(adjustedParams, intensity, previewSize) {
        if (previewSize.width > 0 && previewSize.height > 0) {
            previewController.applyToPreview(
                adjustedParams,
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

    val takePhoto: () -> Unit = {
        val capture = imageCapture
        if (capture != null && !capturing) {
            capturing = true
            try {
                capture.targetRotation = previewView.display?.rotation ?: Surface.ROTATION_0
                val paramsForShot = adjustedParams
                val strength = intensity
                val front = lensFacing == CameraSelector.LENS_FACING_FRONT
                val mirror = mirrorSelfie
                val mark = watermarkOn
                val aspect = PhotoAspect.fromName(aspectName)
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
                                            frontCamera = front,
                                            mirrorSelfie = mirror,
                                            watermark = mark,
                                            aspect = aspect,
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
            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize().onSizeChanged { previewSize = it },
            )
            if (gridOn) {
                Canvas(modifier = Modifier.fillMaxSize()) {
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
                            soft = beautySoft,
                            glow = beautyGlow,
                            warm = beautyWarm,
                            onSoft = { beautySoft = it; prefs.beautySoft = it },
                            onGlow = { beautyGlow = it; prefs.beautyGlow = it },
                            onWarm = { beautyWarm = it; prefs.beautyWarm = it },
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
                aspect = PhotoAspect.fromName(aspectName),
                onGrid = { gridOn = it; prefs.grid = it },
                onMirror = { mirrorSelfie = it; prefs.mirrorSelfie = it },
                onWatermark = { watermarkOn = it; prefs.watermark = it },
                onAspect = { aspectName = it.name; prefs.aspect = it.name },
                onClose = { showSettings = false },
            )
        }
    }
}

@Composable
private fun SettingsSheet(
    gridOn: Boolean,
    mirrorSelfie: Boolean,
    watermarkOn: Boolean,
    aspect: PhotoAspect,
    onGrid: (Boolean) -> Unit,
    onMirror: (Boolean) -> Unit,
    onWatermark: (Boolean) -> Unit,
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
private fun BeautyPanel(
    soft: Float,
    glow: Float,
    warm: Float,
    onSoft: (Float) -> Unit,
    onGlow: (Float) -> Unit,
    onWarm: (Float) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color.Black.copy(alpha = 0.55f))
            .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(18.dp))
            .padding(horizontal = 14.dp, vertical = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "뷰티 보정",
                color = MochiPink,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "초기화",
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 11.sp,
                modifier = Modifier
                    .clickable {
                        onSoft(0f)
                        onGlow(0f)
                        onWarm(0f)
                    }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            )
        }
        BeautySliderRow("피부 보정", soft, onSoft)
        BeautySliderRow("피부 광채", glow, onGlow)
        BeautySliderRow("생기 (웜톤)", warm, onWarm)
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
    fun applyToPreview(params: FilterParams, intensity: Float, width: Int, height: Int) {
        try {
            // Fresh shader per update so new uniforms (slider strength, beauty settings)
            // are always picked up by the RenderEffect.
            val current = RuntimeShader(FilterShader.AGSL)
            FilterShader.bind(current, params, intensity, width.toFloat(), height.toFloat())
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

    var beautySoft: Float
        get() = p.getFloat("beauty_soft", 0f)
        set(value) = p.edit().putFloat("beauty_soft", value).apply()
    var beautyGlow: Float
        get() = p.getFloat("beauty_glow", 0f)
        set(value) = p.edit().putFloat("beauty_glow", value).apply()
    var beautyWarm: Float
        get() = p.getFloat("beauty_warm", 0f)
        set(value) = p.edit().putFloat("beauty_warm", value).apply()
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
}

private fun adjustParams(
    base: FilterParams,
    soft: Float,
    glow: Float,
    warm: Float,
): FilterParams = base.copy(
    soft = (base.soft + soft).coerceIn(0f, 1f),
    glow = (base.glow + glow).coerceIn(0f, 1f),
    temperature = (base.temperature + warm * 0.25f).coerceIn(-1f, 1f),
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
    frontCamera: Boolean,
    mirrorSelfie: Boolean,
    watermark: Boolean,
    aspect: PhotoAspect,
): Boolean {
    var bitmap = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size)
        ?: throw IllegalStateException("사진을 디코딩하지 못했어요")

    if (rotationDegrees != 0) {
        val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) bitmap.recycle()
        bitmap = rotated
    }

    if (frontCamera && mirrorSelfie) {
        val matrix = Matrix().apply {
            postScale(-1f, 1f, bitmap.width / 2f, bitmap.height / 2f)
        }
        val mirrored = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (mirrored !== bitmap) bitmap.recycle()
        bitmap = mirrored
    }

    val ratio = aspect.ratio
    if (ratio != null) {
        val cropped = cropToAspect(bitmap, ratio)
        if (cropped !== bitmap) {
            bitmap.recycle()
            bitmap = cropped
        }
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

    val filtered = FilterShader.renderFilteredBitmap(bitmap, params, intensity)
    var output = filtered
    if (watermark) {
        val marked = addWatermark(filtered)
        if (marked !== filtered) {
            filtered.recycle()
            output = marked
        }
    }
    val saved = PhotoSaver.saveToGallery(context, output)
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
