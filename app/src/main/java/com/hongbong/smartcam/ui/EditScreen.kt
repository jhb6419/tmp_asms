package com.hongbong.smartcam.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hongbong.smartcam.edit.ColorAdjust

@Composable
fun EditScreen(vm: CamViewModel) {
    val context = LocalContext.current
    val preview = vm.preview ?: return
    var showOriginal by remember { mutableStateOf(false) }
    val imageBitmap = remember(preview) { preview.asImageBitmap() }
    val filter = remember(vm.params) { ColorFilter.colorMatrix(ColorMatrix(ColorAdjust.matrix(vm.params))) }

    BackHandler { vm.discard() }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // 사진 (길게 누르면 원본 비교)
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(Unit) {
                    detectTapGestures(onPress = {
                        showOriginal = true
                        tryAwaitRelease()
                        showOriginal = false
                    })
                }
        ) {
            Image(
                bitmap = imageBitmap,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                colorFilter = if (showOriginal) null else filter,
                modifier = Modifier.fillMaxSize()
            )
            Text(
                if (showOriginal) "원본" else "길게 눌러 원본 비교",
                color = Color.White, fontSize = 12.sp,
                modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)
            )
            if (vm.colorAnalyzing) {
                CircularProgressIndicator(color = Accent, modifier = Modifier.align(Alignment.Center))
            }
        }

        GlassCard(Modifier.fillMaxWidth().padding(10.dp)) {
            vm.colorAdvice?.let {
                Text("AI 추천: ${it.style}", color = Accent, fontWeight = FontWeight.Bold)
                if (it.summary.isNotBlank()) Text(it.summary, color = Color(0xCCFFFFFF), fontSize = 12.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { vm.resetParams() }) { Text("보정 없음", fontSize = 12.sp) }
                if (vm.colorAdvice != null) TextButton(onClick = { vm.applyAiParams() }) { Text("AI 추천값", fontSize = 12.sp) }
            }
            val p = vm.params
            AdjustSlider("밝기", p.brightness) { vm.params = p.copy(brightness = it) }
            AdjustSlider("대비", p.contrast) { vm.params = p.copy(contrast = it) }
            AdjustSlider("채도", p.saturation) { vm.params = p.copy(saturation = it) }
            AdjustSlider("색온도", p.warmth) { vm.params = p.copy(warmth = it) }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { vm.discard() }, modifier = Modifier.weight(1f)) { Text("다시 찍기") }
                OutlinedButton(
                    onClick = { vm.analyzeColor() },
                    enabled = !vm.colorAnalyzing,
                    modifier = Modifier.weight(1f)
                ) { Text(if (vm.colorAdvice == null) "AI 보정" else "AI 다시 보정") }
                Button(
                    onClick = { vm.save(context) { vm.discard() } },
                    enabled = !vm.saving,
                    modifier = Modifier.weight(1f)
                ) { Text(if (vm.saving) "저장 중" else "저장") }
            }
        }
    }
}

@Composable
private fun AdjustSlider(label: String, value: Float, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color.White, fontSize = 13.sp, modifier = Modifier.width(48.dp))
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = -1f..1f,
            modifier = Modifier.weight(1f).height(32.dp)
        )
        Text("%+.2f".format(value), color = Color(0xAAFFFFFF), fontSize = 11.sp, modifier = Modifier.width(44.dp))
    }
}
