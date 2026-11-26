package com.hongbong.smartcam.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hongbong.smartcam.R

/** 처음 실행 시 보여주는 소개 화면 */
@Composable
fun WelcomeScreen(onStart: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(36.dp))
        AppLogo(size = 112)
        Spacer(Modifier.height(20.dp))
        Text("SmartCam", fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
        Spacer(Modifier.height(6.dp))
        Text(
            "AI가 장면을 읽고\n가장 좋은 사진을 찍도록 도와드려요",
            fontSize = 16.sp, color = InkSub, textAlign = TextAlign.Center, lineHeight = 23.sp
        )
        Spacer(Modifier.height(32.dp))

        Feature(Icons.Outlined.AutoAwesome, "자동 촬영 세팅", "장면을 분석해 노출·화이트밸런스·플래시를 맞춰요")
        Feature(Icons.Outlined.CenterFocusStrong, "구도·포즈 가이드", "피사체를 어디에 두면 좋은지 화면에 보여줘요")
        Feature(Icons.Outlined.Palette, "AI 색감 보정", "찍은 사진에 어울리는 보정값을 추천해요")
        Feature(Icons.Outlined.CameraAlt, "진짜 카메라처럼", "줌 · 탭 초점 · 전면 카메라 · 타이머")

        Spacer(Modifier.weight(1f, fill = false))
        Spacer(Modifier.height(28.dp))
        GradientButton("시작하기", Modifier.fillMaxWidth(), onClick = onStart)
        Spacer(Modifier.height(10.dp))
        Text(
            "Google Gemini API 키가 필요해요 (무료 발급)",
            fontSize = 12.sp, color = InkSub
        )
    }
}

@Composable
fun AppLogo(size: Int) {
    Box(
        Modifier
            .size(size.dp)
            .clip(RoundedCornerShape((size * 0.27f).dp))
            .background(BrandGradient),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painterResource(R.drawable.ic_launcher_foreground),
            contentDescription = null,
            modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = 1.35f; scaleY = 1.35f }
        )
    }
}

@Composable
private fun Feature(icon: ImageVector, title: String, desc: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Surface1)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(42.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) { Icon(icon, null, tint = BrandIndigo, modifier = Modifier.size(22.dp)) }
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Ink)
            Text(desc, fontSize = 13.sp, color = InkSub)
        }
    }
}

/** 브랜드 그라데이션 버튼 */
@Composable
fun GradientButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, disabledContainerColor = Line),
        contentPadding = PaddingValues(),
        modifier = modifier.height(54.dp)
    ) {
        Box(
            Modifier.fillMaxSize().then(if (enabled) Modifier.background(BrandGradientH) else Modifier),
            contentAlignment = Alignment.Center
        ) {
            Text(text, color = if (enabled) Color.White else InkSub, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
    }
}

/** 카메라 권한이 없을 때 */
@Composable
fun PermissionScreen(onRequest: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(84.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Outlined.CameraAlt, null, tint = BrandIndigo, modifier = Modifier.size(40.dp)) }
        Spacer(Modifier.height(20.dp))
        Text("카메라 권한이 필요해요", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Ink)
        Spacer(Modifier.height(8.dp))
        Text(
            "사진을 찍고 AI가 장면을 분석하려면\n카메라 접근을 허용해주세요",
            color = InkSub, textAlign = TextAlign.Center, fontSize = 14.sp
        )
        Spacer(Modifier.height(28.dp))
        GradientButton("권한 허용", Modifier.fillMaxWidth(), onClick = onRequest)
    }
}
