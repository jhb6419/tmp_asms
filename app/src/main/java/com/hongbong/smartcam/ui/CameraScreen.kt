package com.hongbong.smartcam.ui

import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.Handler
import android.os.Looper
import android.view.OrientationEventListener
import android.view.Surface
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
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

@Composable
fun CameraScreen(vm: CamViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val captureExecutor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) { onDispose { captureExecutor.shutdown() } }

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE // previewView.bitmap 안정성
        }
    }
    val imageCapture = remember {
        ImageCapture.Builder()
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
                    val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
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
            shutterFlash.snapTo(0.8f)
            shutterFlash.animateTo(0f, tween(250))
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

    Box(Modifier.fillMaxSize()) {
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

        // 촬영 순간 화면 깜빡임
        if (shutterFlash.value > 0f) {
            Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = shutterFlash.value)))
        }

        // 타이머 카운트다운
        if (countdown > 0) {
            Text(
                "$countdown", color = Color.White, fontSize = 96.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // ───── 상단 바: 설정 / 플래시 / 타이머 / 격자 ─────
        Row(
            Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TopPill("설정") { vm.openSettings() }
            Spacer(Modifier.weight(1f))
            if (hasFlash) TopPill("플래시 ${vm.flashChoice.label}", highlight = vm.flashChoice != FlashChoice.AI) { vm.cycleFlash() }
            TopPill(if (vm.timerSec == 0) "타이머 끔" else "타이머 ${vm.timerSec}s", highlight = vm.timerSec > 0) { vm.cycleTimer() }
            TopPill("격자", highlight = vm.showGrid) { vm.toggleGrid() }
        }

        // ───── AI 분석 결과 카드 ─────
        vm.sceneAdvice?.let { a ->
            GlassCard(
                Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(start = 12.dp, end = 12.dp, top = 56.dp)
                    .fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${a.sceneLabel} 모드", color = Accent, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Spacer(Modifier.weight(1f))
                    Text(
                        "초기화", color = Color(0xCCFFFFFF), fontSize = 13.sp,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { vm.clearScene() }.padding(6.dp)
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("노출", "%+.1f EV".format(a.exposureEv))
                    Chip("화이트밸런스", CameraSettings.wbLabel(a.whiteBalance))
                    Chip("플래시", if (vm.flashChoice == FlashChoice.AI) CameraSettings.flashLabel(a.flash) else vm.flashChoice.label)
                }
                // AI 추천 줌
                val zs = a.zoomSuggestion
                if (zs > 0f && abs(zs - vm.zoom) > 0.15f && zs in (vm.minZoom - 0.01f)..(vm.maxZoom + 0.01f)) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "AI 추천 줌 ${fmtZoom(zs)} 적용하기 →",
                        color = Color.Black, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Accent)
                            .clickable { camera?.cameraControl?.setZoomRatio(zs) }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
                if (!vm.guideValid) {
                    Spacer(Modifier.height(6.dp))
                    Text("줌/카메라가 바뀌어 화면 가이드를 숨겼어요. 다시 분석해주세요.", color = Color(0xCCFFFFFF), fontSize = 12.sp)
                } else if (a.poseTip.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text("포즈: ${a.poseTip}", color = Color.White, fontSize = 13.sp)
                }
                if (a.tips.isNotEmpty() || a.reason.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (showTips) "팁 접기 ▲" else "팁 더보기 ▼",
                        color = Color(0xAAFFFFFF), fontSize = 12.sp,
                        modifier = Modifier.clickable { showTips = !showTips }
                    )
                    if (showTips) {
                        a.tips.forEach { Text("• $it", color = Color.White, fontSize = 13.sp) }
                        if (a.reason.isNotBlank()) Text(a.reason, color = Color(0xCCFFFFFF), fontSize = 12.sp)
                    }
                }
            }
        }

        // ───── 하단: 줌 바 + 컨트롤 ─────
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 24.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ZoomBar(vm.zoom, vm.minZoom, vm.maxZoom) { camera?.cameraControl?.setZoomRatio(it) }
            Spacer(Modifier.height(18.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 전/후면 전환
                SideButton("전환") {
                    vm.toggleLens()
                }

                // 셔터
                Box(
                    Modifier
                        .size(78.dp)
                        .clip(CircleShape)
                        .border(4.dp, Color.White, CircleShape)
                        .padding(8.dp)
                        .clip(CircleShape)
                        .background(if (capturing || countdown > 0) Color.Gray else Color.White)
                        .clickable(enabled = !capturing && countdown == 0) { onShutter() }
                )

                // AI 분석 (분석 중 누르면 취소)
                Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                    if (vm.sceneAnalyzing) {
                        CircularProgressIndicator(color = Accent, modifier = Modifier.size(40.dp))
                        Text(
                            "취소", color = Color.White, fontSize = 11.sp,
                            modifier = Modifier.clip(CircleShape).clickable { vm.cancelScene() }.padding(8.dp)
                        )
                    } else {
                        SideButton("AI\n분석") {
                            previewView.bitmap?.let { vm.analyzeScene(it) }
                                ?: run { vm.message = "프리뷰를 가져오지 못했어요" }
                        }
                    }
                }
            }
        }
    }
}

/** 0.5× 1× 2× … 프리셋. 기기가 지원하는 범위 안의 값만 표시 */
@Composable
private fun ZoomBar(zoom: Float, min: Float, max: Float, onZoom: (Float) -> Unit) {
    val presets = ZOOM_PRESETS.filter { it >= min - 0.01f && it <= max + 0.01f }
    if (presets.size <= 1 && max - min < 0.1f) return
    val active = presets.minByOrNull { abs(it - zoom) }
    Row(
        Modifier.clip(RoundedCornerShape(24.dp)).background(GlassBg).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        presets.forEach { p ->
            val isActive = p == active
            // 선택된 프리셋에는 실제 줌 값을 표시 (예: 1.4×)
            val label = if (isActive) fmtZoom(zoom) else fmtZoom(p)
            Box(
                Modifier
                    .size(if (isActive) 44.dp else 36.dp)
                    .clip(CircleShape)
                    .background(if (isActive) Color(0x55FFFFFF) else Color.Transparent)
                    .clickable { onZoom(p) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label, color = if (isActive) Accent else Color.White,
                    fontSize = if (isActive) 13.sp else 12.sp, fontWeight = FontWeight.Bold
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
private fun TopPill(text: String, highlight: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(CircleShape)
            .background(GlassBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) { Text(text, color = if (highlight) Accent else Color.White, fontSize = 12.sp) }
}

@Composable
private fun SideButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier
            .size(64.dp)
            .clip(CircleShape)
            .background(if (enabled && text.isNotEmpty()) GlassBg else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, lineHeight = 15.sp)
    }
}

@Composable
private fun ThirdsGrid(modifier: Modifier) {
    Canvas(modifier) {
        val c = Color(0x66FFFFFF)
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
