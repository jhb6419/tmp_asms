package com.hongbong.smartcam.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hongbong.smartcam.settings.AppSettings

@Composable
fun SettingsScreen(vm: CamViewModel) {
    var key by remember { mutableStateOf(AppSettings.apiKey) }
    var model by remember { mutableStateOf(AppSettings.model) }
    var style by remember { mutableStateOf(AppSettings.stylePreference) }
    var showKey by remember { mutableStateOf(false) }

    val canClose = AppSettings.hasApiKey
    BackHandler(enabled = canClose) { vm.showSettings = false }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("설정", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)

        OutlinedTextField(
            value = key,
            onValueChange = { key = it },
            label = { Text("Gemini API 키 (필수)") },
            singleLine = true,
            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                TextButton(onClick = { showKey = !showKey }) { Text(if (showKey) "숨김" else "보기") }
            },
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            "aistudio.google.com/apikey 에서 무료로 발급받을 수 있어요. 키는 이 휴대폰에만 저장됩니다.",
            color = Color(0xAAFFFFFF), fontSize = 12.sp
        )

        OutlinedTextField(
            value = model,
            onValueChange = { model = it },
            label = { Text("모델 이름") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("gemini-2.5-flash", "gemini-2.5-pro").forEach { m ->
                FilterChip(selected = model == m, onClick = { model = m }, label = { Text(m, fontSize = 12.sp) })
            }
        }

        OutlinedTextField(
            value = style,
            onValueChange = { style = it },
            label = { Text("내 사진 취향 (선택)") },
            placeholder = { Text("예: 따뜻한 필름 톤 좋아함, 과한 보정은 싫음") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth()
        )
        Text("적어두면 장면 분석과 색감 보정에 반영돼요.", color = Color(0xAAFFFFFF), fontSize = 12.sp)

        Spacer(Modifier.height(8.dp))
        Button(
            onClick = {
                AppSettings.apiKey = key
                AppSettings.model = model.ifBlank { "gemini-2.5-flash" }
                AppSettings.stylePreference = style
                vm.message = "설정을 저장했어요"
                vm.showSettings = false
            },
            enabled = key.isNotBlank(),
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) { Text("저장") }

        if (canClose) {
            OutlinedButton(onClick = { vm.showSettings = false }, modifier = Modifier.fillMaxWidth()) {
                Text("취소")
            }
        }
    }
}
