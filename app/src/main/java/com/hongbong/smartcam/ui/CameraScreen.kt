package com.hongbong.smartcam.ui

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.OrientationEventListener
import android.view.Surface
import androidx.camera.core.*
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.hongbong.smartcam.camera.CameraSettings
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.abs

private val ZOOM_PRESETS = listOf(0.5f, 1f, 2f, 3f, 5f, 10f)
private val CamBg = Color(0xFF0E0E14)

@Composable
fun CameraScreen(vm: CamViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val captureExecutor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) { onDispose { captureExecutor.shutdown() } }

    // 일반 카메라 앱과 같은 4:3 (센서 전체 화각·최대 해상도)
    val ratio43 = remember {
        ResolutionSelector.Builder()
            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
            .build()
    }
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE // previewView.bitmap 안정성
        }
    }
    val imageCapture = remember {
        ImageCapture.Builder()
            .setResolutionSelector(ratio43)
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()
    }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var hasFlash by remember { mutableStateOf(false) }
    var capturing by remember { mutableStateOf(false) }
    var countdown by remember { mutableIntStateOf(0) }
    var showTips by remember { mutableStateOf(false) }
    var focusPoint by remember { mutableStateOf<Offset?>(null) }
    var focusTick by remember { mutableIntStateOf(0) }
    val shutterFlash = remember { Animatable(0f) }

    // 기기를 가로로 돌려 찍어도 사진 방향이 맞도록 (화면은 세로 고정)
    DisposableEffect(Unit) {
        val listener = object : OrientationEventListener(context) {
            override fun onOrientationChanged(o: Int) {
                if (o == ORIENTATION_UNKNOWN) return
                imageCapture.targetRotation = when (o) {
                    in 45..134 -> Surface.ROTATION_270
                    in 135..224 -> Surface.ROTATION_180
                    in 225..314 -> Surface.ROTATION_90
                    else -> Surface.ROTATION_0
                }
            }
        }
        listener.enable()
        onDispose { listener.disable() }
    }

    // 카메라 바인딩 (렌즈가 바뀌면 다시 바인딩)
    DisposableEffect(lifecycleOwner, vm.lensFacing) {
        var disposed = false
        var provider: ProcessCameraProvider? = null
        var bound: Camera? = null
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            val p = runCatching { future.get() }.getOrNull() ?: return@addListener
            provider = p
            // ViewPort 는 PreviewView 레이아웃 이후에 얻을 수 있다 → post
            previewView.post {
                if (disposed) return@post
                try {
                    val selector = CameraSelector.Builder().requireLensFacing(vm.lensFacing).build()
                    if (!p.hasCamera(selector)) {
                        vm.message = "이 기기에는 해당 카메라가 없어요"
                        return@post
                    }
                    val preview = Preview.Builder().setResolutionSelector(ratio43).build()
                        .also { it.setSurfaceProvider(previewView.surfaceProvider) }
                    // 화면에 보이는 영역과 똑같이 촬영되도록 ViewPort 공유
                    val group = UseCaseGroup.Builder().addUseCase(preview).addUseCase(imageCapture)
                    previewView.viewPort?.let { group.setViewPort(it) }
                    p.unbindAll()
                    val cam = p.bindToLifecycle(lifecycleOwner, selector, group.build())
                    bound = cam
                    camera = cam
                    hasFlash = cam.cameraInfo.hasFlashUnit()
                    cam.cameraInfo.zoomState.observe(lifecycleOwner) { z ->
                        if (z != null) {
                            vm.zoom = z.zoomRatio
                            vm.minZoom = z.minZoomRatio
                            vm.maxZoom = z.maxZoomRatio
                        }
                    }
                } catch (e: Exception) {
                    vm.message = "카메라를 열 수 없어요: ${e.message}"
                }
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            disposed = true
            bound?.cameraInfo?.zoomState?.removeObservers(lifecycleOwner)
            runCatching { provider?.unbindAll() }
            camera = null
        }
    }

    // 분석 결과 / 플래시 선택이 바뀌면 카메라에 적용
    LaunchedEffect(vm.sceneAdvice, camera, vm.flashChoice) {
        val cam = camera ?: return@LaunchedEffect
        val advice = vm.sceneAdvice
        if (advice != null) CameraSettings.apply(cam, imageCapture, advice) else CameraSettings.reset(cam, imageCapture)
        imageCapture.flashMode = CameraSettings.flashMode(vm.flashChoice, advice, hasFlash)
    }

    // 초점 표시는 1.2초 후 사라짐
    LaunchedEffect(focusTick) {
        if (focusPoint != null) { delay(1200); focusPoint = null }
    }

    fun takePhoto() {
        if (capturing) return
        capturing = true
        val mirror = vm.lensFacing == CameraSelector.LENS_FACING_FRONT
        scope.launch {
            shutterFlash.snapTo(0.85f)
            shutterFlash.animateTo(0f, tween(260))
        }
        imageCapture.takePicture(captureExecutor, object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                val bmp = runCatching { image.toUprightBitmap(mirror) }.getOrNull()
                image.close()
                mainHandler.post {
                    capturing = false
                    if (bmp != null) vm.setCaptured(bmp) else vm.message = "사진을 처리하지 못했어요"
                }
            }

            override fun onError(e: ImageCaptureException) {
                mainHandler.post {
                    capturing = false
                    vm.message = "촬영 실패: ${e.message}"
                }
            }
        })
    }

    fun onShutter() {
        if (capturing || countdown > 0) return
        if (vm.timerSec == 0) { takePhoto(); return }
        scope.launch {
            for (i in vm.timerSec downTo 1) { countdown = i; delay(1000) }
            countdown = 0
            takePhoto()
        }
    }

    fun openGallery() {
        val intent = vm.lastSavedUri?.let {
            Intent(Intent.ACTION_VIEW).setDataAndType(it, "image/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } ?: Intent(Intent.ACTION_VIEW, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
        runCatching { context.startActivity(intent) }.onFailure { vm.message = "갤러리 앱을 열 수 없어요" }
    }

    Column(
        Modifier.fillMaxSize().background(CamBg).statusBarsPadding().navigationBarsPadding(),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // ───── 상단 바 ─────
        Row(
            Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BarIcon(Icons.Outlined.Settings, "설정") { vm.openSettings() }
            Spacer(Modifier.weight(1f))
            if (hasFlash) {
                BarIcon(
                    when (vm.flashChoice) {
                        FlashChoice.AI, FlashChoice.AUTO -> Icons.Outlined.FlashAuto
                        FlashChoice.ON -> Icons.Outlined.FlashOn
                        FlashChoice.OFF -> Icons.Outlined.FlashOff
                    },
                    "플래시 ${vm.flashChoice.label}",
                    badge = if (vm.flashChoice == FlashChoice.AI) "AI" else null,
                    active = vm.flashChoice == FlashChoice.ON
                ) { vm.cycleFlash() }
            }
            BarIcon(
                when (vm.timerSec) { 3 -> Icons.Outlined.Timer3; 10 -> Icons.Outlined.Timer10; else -> Icons.Outlined.TimerOff },
                "타이머", active = vm.timerSec > 0
            ) { vm.cycleTimer() }
            BarIcon(if (vm.showGrid) Icons.Outlined.GridOn else Icons.Outlined.GridOff, "격자", active = vm.showGrid) {
                vm.toggleGrid()
            }
        }

        // ───── 4:3 프리뷰 ─────
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .aspectRatio(3f / 4f)
                .clip(RoundedCornerShape(4.dp))
        ) {
            AndroidView({ previewView }, Modifier.fillMaxSize())

            // 제스처 레이어: 핀치 줌 + 탭 초점
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(camera) {
                        detectTransformGestures { _, _, zoomChange, _ ->
                            val cam = camera ?: return@detectTransformGestures
                            if (zoomChange != 1f) {
                                val target = (vm.zoom * zoomChange).coerceIn(vm.minZoom, vm.maxZoom)
                                vm.zoom = target
                                cam.cameraControl.setZoomRatio(target)
                            }
                        }
                    }
                    .pointerInput(camera) {
                        detectTapGestures { offset ->
                            val cam = camera ?: return@detectTapGestures
                            runCatching {
                                val point = previewView.meteringPointFactory.createPoint(offset.x, offset.y)
                                cam.cameraControl.startFocusAndMetering(
                                    FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
                                        .setAutoCancelDuration(3, TimeUnit.SECONDS)
                                        .build()
                                )
                                focusPoint = offset
                                focusTick++
                            }
                        }
                    }
            ) {
                if (vm.showGrid) ThirdsGrid(Modifier.fillMaxSize())
                if (vm.guideValid) vm.sceneAdvice?.let { GuideOverlay(it, Modifier.fillMaxSize()) }
                focusPoint?.let { FocusRing(it) }
            }

            if (shutterFlash.value > 0f) {
                Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = shutterFlash.value)))
            }
            if (countdown > 0) {
                Text(
                    "$countdown", color = Color.White, fontSize = 110.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            vm.sceneAdvice?.let { a ->
                AdviceCard(vm, a, showTips, { showTips = !showTips }, onZoom = { camera?.cameraControl?.setZoomRatio(it) },
                    modifier = Modifier.align(Alignment.TopCenter).padding(10.dp).fillMaxWidth())
            }

            ZoomBar(
                vm.zoom, vm.minZoom, vm.maxZoom,
                Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp)
            ) { camera?.cameraControl?.setZoomRatio(it) }
        }

        // ───── 하단 컨트롤 ─────
        Column(
            Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AiButton(vm.sceneAnalyzing, onAnalyze = {
                previewView.bitmap?.let { vm.analyzeScene(it) } ?: run { vm.message = "프리뷰를 가져오지 못했어요" }
            }, onCancel = { vm.cancelScene() })
            Spacer(Modifier.height(14.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 28.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                GalleryThumb(vm.lastThumb) { openGallery() }
                ShutterButton(enabled = !capturing && countdown == 0) { onShutter() }
                RoundIcon(Icons.Outlined.Cameraswitch, "카메라 전환") { vm.toggleLens() }
            }
        }
    }
}

// ───────────────────────── 구성 요소 ─────────────────────────

@Composable
private fun AdviceCard(
    vm: CamViewModel,
    a: com.hongbong.smartcam.ai.SceneAdvice,
    showTips: Boolean,
    toggleTips: () -> Unit,
    onZoom: (Float) -> Unit,
    modifier: Modifier
) {
    GlassCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.clip(RoundedCornerShape(8.dp)).background(BrandGradientH).padding(horizontal = 8.dp, vertical = 3.dp)
            ) { Text("AI", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            Spacer(Modifier.width(8.dp))
            Text("${a.sceneLabel} 모드", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Spacer(Modifier.weight(1f))
            Icon(
                Icons.Outlined.Close, "초기화", tint = Color(0xCCFFFFFF),
                modifier = Modifier.size(28.dp).clip(CircleShape).clickable { vm.clearScene() }.padding(4.dp)
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip("노출", "%+.1f EV".format(a.exposureEv))
            Chip("화이트밸런스", CameraSettings.wbLabel(a.whiteBalance))
            Chip("플래시", if (vm.flashChoice == FlashChoice.AI) CameraSettings.flashLabel(a.flash) else vm.flashChoice.label)
        }
        val zs = a.zoomSuggestion
        if (zs > 0f && abs(zs - vm.zoom) > 0.15f && zs in (vm.minZoom - 0.01f)..(vm.maxZoom + 0.01f)) {
            Spacer(Modifier.height(8.dp))
            Text(
                "추천 줌 ${fmtZoom(zs)} 적용하기",
                color = Color.Black, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Accent)
                    .clickable { onZoom(zs) }.padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
        if (!vm.guideValid) {
            Spacer(Modifier.height(6.dp))
            Text("줌/카메라가 바뀌어 가이드를 숨겼어요. 다시 분석해주세요.", color = Color(0xCCFFFFFF), fontSize = 12.sp)
        } else if (a.poseTip.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text("포즈: ${a.poseTip}", color = Color.White, fontSize = 13.sp)
        }
        if (a.tips.isNotEmpty() || a.reason.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                if (showTips) "팁 접기 ▲" else "촬영 팁 보기 ▼",
                color = Accent, fontSize = 12.sp,
                modifier = Modifier.clickable(onClick = toggleTips).padding(vertical = 4.dp)
            )
            if (showTips) {
                a.tips.forEach { Text("• $it", color = Color.White, fontSize = 13.sp) }
                if (a.reason.isNotBlank()) Text(a.reason, color = Color(0xCCFFFFFF), fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun AiButton(analyzing: Boolean, onAnalyze: () -> Unit, onCancel: () -> Unit) {
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (analyzing) Brush.horizontalGradient(listOf(Color(0xFF3A3A4A), Color(0xFF3A3A4A))) else BrandGradientH)
            .clickable { if (analyzing) onCancel() else onAnalyze() }
            .padding(horizontal = 22.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (analyzing) {
            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Text("AI가 장면 분석 중… (탭하여 취소)", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        } else {
            Icon(Icons.Outlined.AutoAwesome, null, tint = Color.White, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("AI 장면 분석", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ShutterButton(enabled: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.9f else 1f, label = "shutter")
    Box(
        Modifier
            .size(80.dp)
            .scale(scale)
            .clip(CircleShape)
            .border(4.dp, Color.White, CircleShape)
            .padding(7.dp)
            .clip(CircleShape)
            .background(if (enabled) Color.White else Color(0xFF8A8A96))
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick)
    )
}

@Composable
private fun GalleryThumb(thumb: Bitmap?, onClick: () -> Unit) {
    Box(
        Modifier
            .size(52.dp)
            .clip(RoundedCornerShape(14.dp))
            .border(2.dp, Color(0x66FFFFFF), RoundedCornerShape(14.dp))
            .background(Color(0xFF22222E))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (thumb != null) {
            val img = remember(thumb) { thumb.asImageBitmap() }
            Image(img, "최근 사진", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(Icons.Outlined.PhotoLibrary, "갤러리", tint = Color(0xCCFFFFFF), modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
private fun RoundIcon(icon: ImageVector, desc: String, onClick: () -> Unit) {
    Box(
        Modifier.size(52.dp).clip(CircleShape).background(Color(0xFF26262F)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, desc, tint = Color.White, modifier = Modifier.size(26.dp)) }
}

@Composable
private fun BarIcon(icon: ImageVector, desc: String, badge: String? = null, active: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.size(46.dp).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, desc, tint = if (active) Accent else Color.White, modifier = Modifier.size(24.dp))
        if (badge != null) {
            Text(
                badge, color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 4.dp, bottom = 6.dp)
                    .clip(RoundedCornerShape(4.dp)).background(BrandViolet).padding(horizontal = 3.dp)
            )
        }
    }
}

/** 0.5× 1× 2× … 프리셋. 기기가 지원하는 범위 안의 값만 표시 */
@Composable
private fun ZoomBar(zoom: Float, min: Float, max: Float, modifier: Modifier, onZoom: (Float) -> Unit) {
    val presets = ZOOM_PRESETS.filter { it >= min - 0.01f && it <= max + 0.01f }
    if (presets.size <= 1 && max - min < 0.1f) return
    val active = presets.minByOrNull { abs(it - zoom) }
    Row(
        modifier.clip(RoundedCornerShape(24.dp)).background(Color(0x80000000)).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        presets.forEach { p ->
            val isActive = p == active
            Box(
                Modifier
                    .size(if (isActive) 42.dp else 34.dp)
                    .clip(CircleShape)
                    .background(if (isActive) Color(0x40FFFFFF) else Color.Transparent)
                    .clickable { onZoom(p) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (isActive) fmtZoom(zoom) else fmtZoom(p),
                    color = if (isActive) Accent else Color.White,
                    fontSize = if (isActive) 13.sp else 11.sp, fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

private fun fmtZoom(z: Float): String =
    if (abs(z - z.toInt()) < 0.05f) "${z.toInt()}×" else String.format(Locale.US, "%.1f×", z)

@Composable
private fun FocusRing(at: Offset) {
    Canvas(Modifier.fillMaxSize()) {
        drawCircle(Accent, radius = 70f, center = at, style = Stroke(4f))
        drawCircle(Color.White.copy(alpha = 0.6f), radius = 8f, center = at)
    }
}

@Composable
private fun ThirdsGrid(modifier: Modifier) {
    Canvas(modifier) {
        val c = Color(0x55FFFFFF)
        val w = size.width; val h = size.height
        for (i in 1..2) {
            drawLine(c, Offset(w * i / 3, 0f), Offset(w * i / 3, h), 1.5f)
            drawLine(c, Offset(0f, h * i / 3), Offset(w, h * i / 3), 1.5f)
        }
    }
}

/** 회전 보정 + (ViewPort) 화면에 보이던 영역만 잘라내기 + 전면 카메라 좌우 반전 */
private fun ImageProxy.toUprightBitmap(mirror: Boolean): Bitmap {
    var bmp = toBitmap()
    val crop = cropRect
    // toBitmap() 이 이미 잘라준 경우(크기 일치)는 건너뛴다
    if (bmp.width == width && bmp.height == height &&
        (crop.width() != width || crop.height() != height) &&
        crop.left >= 0 && crop.top >= 0 && crop.right <= bmp.width && crop.bottom <= bmp.height
    ) {
        val cut = Bitmap.createBitmap(bmp, crop.left, crop.top, crop.width(), crop.height())
        if (cut !== bmp) bmp.recycle()
        bmp = cut
    }
    val deg = imageInfo.rotationDegrees
    if (deg == 0 && !mirror) return bmp
    val m = Matrix().apply {
        postRotate(deg.toFloat())
        if (mirror) postScale(-1f, 1f)
    }
    val out = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
    if (out !== bmp) bmp.recycle()
    return out
}
