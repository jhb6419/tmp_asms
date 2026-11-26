package com.hongbong.smartcam.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ───── 브랜드 컬러 (앱 아이콘과 동일한 인디고 → 바이올렛 → 핑크) ─────
val BrandIndigo = Color(0xFF6366F1)
val BrandViolet = Color(0xFF8B5CF6)
val BrandPink = Color(0xFFEC4899)
val BrandGradient = Brush.linearGradient(listOf(BrandIndigo, BrandViolet, BrandPink))
val BrandGradientH = Brush.horizontalGradient(listOf(BrandIndigo, BrandViolet, BrandPink))

val Surface0 = Color(0xFFF7F7FB)     // 화면 배경
val Surface1 = Color.White           // 카드
val Ink = Color(0xFF1F2033)          // 본문
val InkSub = Color(0xFF6B6F85)       // 보조 텍스트
val Line = Color(0xFFE6E6EF)
val ErrorRed = Color(0xFFE5484D)
val SuccessGreen = Color(0xFF16A34A)

/** 카메라 위에 그리는 가이드용 (사진 위에서 잘 보이는 노랑) */
val Accent = Color(0xFFFFD43B)
/** 카메라 화면 위 반투명 패널 */
val GlassBg = Color(0x99141420)

private val LightScheme = lightColorScheme(
    primary = BrandIndigo,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0E7FF),
    onPrimaryContainer = Color(0xFF1E1B4B),
    secondary = BrandPink,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFCE7F3),
    background = Surface0,
    onBackground = Ink,
    surface = Surface1,
    onSurface = Ink,
    surfaceVariant = Color(0xFFF0F0F6),
    onSurfaceVariant = InkSub,
    outline = Color(0xFFCFCFDC),
    outlineVariant = Line,
    error = ErrorRed,
)

@Composable
fun SmartCamTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = LightScheme, content = content)
}

/** 카메라 화면 위 반투명 카드 */
@Composable
fun GlassCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(GlassBg)
            .padding(14.dp),
        content = content
    )
}

/** 밝은 화면용 흰 카드 */
@Composable
fun WhiteCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Surface1)
            .padding(18.dp),
        content = content
    )
}

@Composable
fun Chip(label: String, value: String) {
    Column(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0x26FFFFFF))
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(label, color = Color(0xB3FFFFFF), fontSize = 10.sp)
        Text(value, color = Color.White, fontSize = 13.sp)
    }
}
