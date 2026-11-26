package com.hongbong.smartcam.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hongbong.smartcam.settings.AppSettings

private const val AI_STUDIO_URL = "https://aistudio.google.com/apikey"
private val Sub = Color(0xAAFFFFFF)
private val ErrorRed = Color(0xFFFF6B6B)

@Composable
fun SettingsScreen(vm: CamViewModel) {
    val uri = LocalUriHandler.current
    // 입력 중인 키는 rememberSaveable 로 저장하지 않는다 (프로세스 복원 시 평문 저장 방지)
    var keyInput by remember { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }
    var manualModel by remember { mutableStateOf("") }
    var style by remember { mutableStateOf(AppSettings.stylePreference) }
    var autoColor by remember { mutableStateOf(AppSettings.autoColor) }
    val hasKey = vm.keyHint.isNotBlank()

    BackHandler(enabled = hasKey) { vm.closeSettings() }

    // 키가 있는데 목록이 비어 있으면 자동으로 한 번 불러온다
    LaunchedEffect(Unit) { if (hasKey && vm.models.isEmpty()) vm.refreshModels() }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("설정", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            if (hasKey) TextButton(onClick = { vm.closeSettings() }) { Text("닫기", color = Accent) }
        }

        // ───── API 키 ─────
        Section("Gemini API 키")
        Text(
            if (hasKey) "저장된 키: ${vm.keyHint}" else "저장된 키가 없어요 (필수)",
            color = if (hasKey) Color.White else ErrorRed, fontSize = 14.sp
        )
        OutlinedTextField(
            value = keyInput,
            onValueChange = { keyInput = it },
            label = { Text(if (hasKey) "새 키로 교체" else "API 키 입력") },
            singleLine = true,
            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            trailingIcon = { TextButton(onClick = { showKey = !showKey }) { Text(if (showKey) "숨김" else "보기") } },
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { vm.saveKey(keyInput); keyInput = ""; showKey = false },
                enabled = keyInput.isNotBlank() && !vm.settingsBusy,
                modifier = Modifier.weight(1f).height(48.dp)
            ) { Text("저장 + 확인") }
            OutlinedButton(
                onClick = { vm.deleteKey() },
                enabled = hasKey && !vm.settingsBusy,
                modifier = Modifier.weight(1f).height(48.dp)
            ) { Text("키 삭제") }
        }
        TextButton(onClick = { runCatching { uri.openUri(AI_STUDIO_URL) } }) {
            Text("Google AI Studio에서 무료 키 발급 →", color = Accent, fontSize = 13.sp)
        }
        Text("키는 휴대폰 보안 저장소(Android Keystore)로 암호화돼 이 기기에만 저장돼요.", color = Sub, fontSize = 12.sp)

        // ───── 상태 메시지 ─────
        if (vm.settingsBusy || vm.settingsStatus.isNotBlank()) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0x22FFFFFF)).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (vm.settingsBusy) {
                    CircularProgressIndicator(color = Accent, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                }
                Text(
                    vm.settingsStatus.ifBlank { "처리 중…" },
                    color = if (vm.settingsError) ErrorRed else Color.White, fontSize = 13.sp
                )
            }
        }

        // ───── 모델 ─────
        Section("Gemini 모델")
        Text("현재 모델: ${vm.modelId}", color = Color.White, fontSize = 14.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { vm.refreshModels() },
                enabled = hasKey && !vm.settingsBusy,
                modifier = Modifier.weight(1f).height(48.dp)
            ) { Text("목록 새로고침") }
            Button(
                onClick = { vm.testConnection() },
                enabled = hasKey && !vm.settingsBusy,
                modifier = Modifier.weight(1f).height(48.dp)
            ) { Text("연결 테스트") }
        }
        if (vm.models.isNotEmpty()) {
            Text("이 키로 쓸 수 있는 모델 (위쪽이 추천, 빠른 flash 계열 우선)", color = Sub, fontSize = 12.sp)
            vm.models.forEach { m ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { vm.selectModel(m.id) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = m.id == vm.modelId, onClick = { vm.selectModel(m.id) })
                    Column {
                        Text(m.id, color = Color.White, fontSize = 14.sp)
                        if (m.displayName != m.id) Text(m.displayName, color = Sub, fontSize = 11.sp)
                    }
                }
            }
        }
        OutlinedTextField(
            value = manualModel,
            onValueChange = { manualModel = it },
            label = { Text("모델 ID 직접 입력 (선택)") },
            placeholder = { Text(AppSettings.DEFAULT_MODEL) },
            singleLine = true,
            trailingIcon = {
                TextButton(onClick = { vm.selectModel(manualModel); manualModel = "" }, enabled = manualModel.isNotBlank()) {
                    Text("적용")
                }
            },
            modifier = Modifier.fillMaxWidth()
        )

        // ───── 사진 취향 ─────
        Section("AI 보정")
        OutlinedTextField(
            value = style,
            onValueChange = { style = it.take(500) },
            label = { Text("내 사진 취향 (선택)") },
            placeholder = { Text("예: 따뜻한 필름 톤 좋아함, 과한 보정은 싫음") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth()
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("촬영 직후 자동 색감 보정", color = Color.White, fontSize = 14.sp)
                Text("끄면 보정 화면에서 'AI 보정' 버튼을 눌러야 실행돼요 (API 사용량 절약)", color = Sub, fontSize = 12.sp)
            }
            Switch(checked = autoColor, onCheckedChange = { autoColor = it })
        }
        Button(
            onClick = {
                AppSettings.stylePreference = style
                AppSettings.autoColor = autoColor
                vm.message = "설정을 저장했어요"
                vm.closeSettings()
            },
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) { Text(if (hasKey) "저장하고 닫기" else "저장") }
    }
}

@Composable
private fun Section(title: String) {
    Spacer(Modifier.height(4.dp))
    Text(title, color = Accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
}
