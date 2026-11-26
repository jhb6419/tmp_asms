package com.hongbong.smartcam.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hongbong.smartcam.edit.ColorAdjust
import com.hongbong.smartcam.edit.ColorParams

private enum class Param(val label: String) { BRIGHTNESS("밝기"), CONTRAST("대비"), SATURATION("채도"), WARMTH("색온도") }

private fun ColorParams.get(p: Param) = when (p) {
    Param.BRIGHTNESS -> brightness; Param.CONTRAST -> contrast
    Param.SATURATION -> saturation; Param.WARMTH -> warmth
}

private fun ColorParams.with(p: Param, v: Float) = when (p) {
    Param.BRIGHTNESS -> copy(brightness = v); Param.CONTRAST -> copy(contrast = v)
    Param.SATURATION -> copy(saturation = v); Param.WARMTH -> copy(warmth = v)
}

@Composable
fun EditScreen(vm: CamViewModel) {
    val context = LocalContext.current
    val preview = vm.preview ?: return
    var showOriginal by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(Param.BRIGHTNESS) }
    val imageBitmap = remember(preview) { preview.asImageBitmap() }
    val filter = remember(vm.params) { ColorFilter.colorMatrix(ColorMatrix(ColorAdjust.matrix(vm.params))) }

    BackHandler { vm.discard() }

    Column(
        Modifier
            .fillMaxSize()
            .background(Surface0)
            .statusBarsPadding()
    ) {
        // ───── 상단 바 ─────
        Row(
            Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { vm.discard() }) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, "다시 찍기", tint = Ink)
            }
            Text("사진 보정", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .padding(end = 8.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (vm.saving) Brush0 else BrandGradientH)
                    .clickable(enabled = !vm.saving) { vm.save(context) { vm.discard() } }
                    .padding(horizontal = 20.dp, vertical = 9.dp)
            ) {
                Text(if (vm.saving) "저장 중…" else "저장", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        }

        // ───── 사진 (가로 꽉 차게, 길게 누르면 원본) ─────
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
                },
            contentAlignment = Alignment.Center
        ) {
            Image(
                bitmap = imageBitmap,
                contentDescription = "촬영한 사진",
                contentScale = ContentScale.Fit,
                colorFilter = if (showOriginal) null else filter,
                modifier = Modifier.fillMaxSize()
            )
            Text(
                if (showOriginal) "원본" else "길게 눌러 원본 비교",
                color = Color.White, fontSize = 12.sp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0x80000000))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            )
            if (vm.colorAnalyzing) {
                Row(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(14.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xCC1F2033))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("AI가 어울리는 색감을 찾는 중…", color = Color.White, fontSize = 13.sp)
                }
            }
        }

        // ───── 보정 패널 ─────
        Column(
            Modifier
                .fillMaxWidth()
                .shadow(12.dp, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(Surface1)
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 14.dp)
        ) {
            // AI 추천 요약
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(34.dp).clip(CircleShape).background(BrandGradient),
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Outlined.AutoAwesome, null, tint = Color.White, modifier = Modifier.size(18.dp)) }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    val advice = vm.colorAdvice
                    Text(
                        when {
                            advice != null -> advice.style.ifBlank { "AI 추천 보정" }
                            vm.colorAnalyzing -> "분석 중…"
                            else -> "AI 색감 보정"
                        },
                        fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Ink
                    )
                    Text(
                        advice?.summary?.ifBlank { null } ?: "버튼을 누르면 AI가 이 사진에 맞는 보정값을 추천해요",
                        fontSize = 12.sp, color = InkSub, maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                OutlinedButton(
                    onClick = { vm.analyzeColor() },
                    enabled = !vm.colorAnalyzing,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.height(36.dp)
                ) {
                    Icon(Icons.Outlined.Refresh, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (vm.colorAdvice == null) "AI 보정" else "다시", fontSize = 13.sp)
                }
            }

            Spacer(Modifier.height(14.dp))

            // 항목 선택 탭
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Param.entries.forEach { p ->
                    val isSel = p == selected
                    val v = vm.params.get(p)
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .then(
                                if (isSel) Modifier.background(MaterialTheme.colorScheme.primaryContainer)
                                else Modifier.border(1.dp, Line, RoundedCornerShape(14.dp))
                            )
                            .clickable { selected = p }
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(p.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (isSel) BrandIndigo else Ink)
                        Text(fmt(v), fontSize = 11.sp, color = if (isSel) BrandIndigo else InkSub)
                    }
                }
            }

            // 선택 항목 슬라이더
            Slider(
                value = vm.params.get(selected),
                onValueChange = { vm.params = vm.params.with(selected, it) },
                valueRange = -1f..1f,
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(onClick = { vm.resetParams() }, label = { Text("보정 없음") })
                if (vm.colorAdvice != null) AssistChip(onClick = { vm.applyAiParams() }, label = { Text("AI 추천값") })
                AssistChip(
                    onClick = { vm.params = vm.params.with(selected, 0f) },
                    label = { Text("${selected.label} 초기화") }
                )
            }
        }
    }
}

private val Brush0 = androidx.compose.ui.graphics.SolidColor(Color(0xFFB4B4C4))

private fun fmt(v: Float): String {
    val n = (v * 100).toInt()
    return if (n > 0) "+$n" else "$n"
}
