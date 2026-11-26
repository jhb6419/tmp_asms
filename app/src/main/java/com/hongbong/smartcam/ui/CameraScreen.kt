package com.hongbong.smartcam.ui

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.hongbong.smartcam.camera.CameraSettings

@Composable
fun CameraScreen(vm: CamViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
    }
    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .build()
    }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var capturing by remember { mutableStateOf(false) }
    var showTips by remember { mutableStateOf(false) }

    // 카메라 바인딩
    DisposableEffect(lifecycleOwner) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            val provider = future.get()
            val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
            provider.unbindAll()
            camera = provider.bindToLifecycle(
                lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture
            )
            // 이전에 분석한 세팅이 있으면 다시 적용
            vm.sceneAdvice?.let { a -> camera?.let { CameraSettings.apply(it, imageCapture, a) } }
        }, ContextCompat.getMainExecutor(context))
        onDispose { runCatching { future.get().unbindAll() } }
    }

    // 분석 결과가 오면 자동으로 카메라에 적용
    LaunchedEffect(vm.sceneAdvice, camera) {
        val cam = camera ?: return@LaunchedEffect
        val advice = vm.sceneAdvice
        if (advice != null) CameraSettings.apply(cam, imageCapture, advice)
        else CameraSettings.reset(cam, imageCapture)
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView({ previewView }, Modifier.fillMaxSize())
        ThirdsGrid(Modifier.fillMaxSize())
        vm.sceneAdvice?.let { GuideOverlay(it, Modifier.fillMaxSize()) }

        // 좌측 상단: 설정 버튼
        Box(
            Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(start = 12.dp, top = if (vm.sceneAdvice != null) 0.dp else 12.dp)
                .clip(CircleShape)
                .background(GlassBg)
                .clickable { vm.showSettings = true }
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) { Text("설정", color = Color.White, fontSize = 13.sp) }

        // 상단: AI 분석 결과 카드
        vm.sceneAdvice?.let { a ->
            GlassCard(
                Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(start = 12.dp, end = 12.dp, top = 52.dp)
                    .fillMaxWidth()
            ) {
                Text("${a.sceneLabel} 모드", color = Accent, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("노출", "%+.1f EV".format(a.exposureEv))
                    Chip("화이트밸런스", CameraSettings.wbLabel(a.whiteBalance))
                    Chip("플래시", CameraSettings.flashLabel(a.flash))
                }
                if (a.poseTip.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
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

        // 하단 컨트롤
        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 28.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 초기화
            SideButton(if (vm.sceneAdvice != null) "초기화" else "", enabled = vm.sceneAdvice != null) {
                vm.clearScene()
            }

            // 셔터
            Box(
                Modifier
                    .size(78.dp)
                    .clip(CircleShape)
                    .border(4.dp, Color.White, CircleShape)
                    .padding(8.dp)
                    .clip(CircleShape)
                    .background(if (capturing) Color.Gray else Color.White)
                    .clickable(enabled = !capturing) {
                        capturing = true
                        imageCapture.takePicture(
                            ContextCompat.getMainExecutor(context),
                            object : ImageCapture.OnImageCapturedCallback() {
                                override fun onCaptureSuccess(image: ImageProxy) {
                                    val bmp = image.toUprightBitmap()
                                    image.close()
                                    capturing = false
                                    vm.setCaptured(bmp)
                                }
                                override fun onError(e: ImageCaptureException) {
                                    capturing = false
                                    vm.message = "촬영 실패: ${e.message}"
                                }
                            }
                        )
                    }
            )

            // AI 분석
            Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                if (vm.analyzing) {
                    CircularProgressIndicator(color = Accent, modifier = Modifier.size(36.dp))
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

private fun ImageProxy.toUprightBitmap(): Bitmap {
    val bmp = toBitmap()
    val deg = imageInfo.rotationDegrees
    if (deg == 0) return bmp
    val m = Matrix().apply { postRotate(deg.toFloat()) }
    return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
}
