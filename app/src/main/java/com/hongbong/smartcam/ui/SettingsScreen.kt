package com.hongbong.smartcam.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hongbong.smartcam.BuildConfig
import com.hongbong.smartcam.settings.AppSettings

private const val AI_STUDIO_URL = "https://aistudio.google.com/apikey"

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
            .background(Surface0)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // ───── 상단 바 ─────
        Row(
            Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (hasKey) {
                IconButton(onClick = { vm.closeSettings() }) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, "닫기", tint = Ink)
                }
            } else Spacer(Modifier.width(14.dp))
            Text("설정", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Ink)
        }

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // ───── API 키 ─────
            WhiteCard(Modifier.fillMaxWidth()) {
                SectionHeader(Icons.Outlined.Key, "Gemini API 키")
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (hasKey) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline, null,
                        tint = if (hasKey) SuccessGreen else ErrorRed, modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (hasKey) "저장된 키  ${vm.keyHint}" else "키를 입력해야 AI 기능을 쓸 수 있어요",
                        color = if (hasKey) Ink else ErrorRed, fontSize = 14.sp
                    )
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = keyInput,
                    onValueChange = { keyInput = it },
                    label = { Text(if (hasKey) "새 키로 교체" else "API 키 붙여넣기") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = { TextButton(onClick = { showKey = !showKey }) { Text(if (showKey) "숨김" else "보기") } },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GradientButton(
                        "저장하고 확인",
                        Modifier.weight(1f),
                        enabled = keyInput.isNotBlank() && !vm.settingsBusy
                    ) { vm.saveKey(keyInput); keyInput = ""; showKey = false }
                    if (hasKey) {
                        OutlinedButton(
                            onClick = { vm.deleteKey() },
                            enabled = !vm.settingsBusy,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.height(54.dp)
                        ) { Text("삭제", color = ErrorRed) }
                    }
                }
                TextButton(onClick = { runCatching { uri.openUri(AI_STUDIO_URL) } }) {
                    Text("Google AI Studio에서 무료 키 발급받기 →", color = BrandIndigo, fontSize = 13.sp)
                }
                Text(
                    "키는 휴대폰 보안 저장소(Android Keystore)로 암호화돼 이 기기에만 저장돼요.",
                    color = InkSub, fontSize = 12.sp
                )
            }

            StatusBox(vm)

            // ───── 모델 ─────
            WhiteCard(Modifier.fillMaxWidth()) {
                SectionHeader(Icons.Outlined.Memory, "AI 모델")
                Spacer(Modifier.height(6.dp))
                Text("현재: ${vm.modelId}", color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { vm.findWorkingModel() },
                    enabled = hasKey && !vm.settingsBusy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) { Text("작동하는 모델 자동으로 찾기") }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { vm.testConnection() },
                        enabled = hasKey && !vm.settingsBusy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).height(44.dp)
                    ) { Text("연결 테스트") }
                    OutlinedButton(
                        onClick = { vm.refreshModels() },
                        enabled = hasKey && !vm.settingsBusy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).height(44.dp)
                    ) { Text("목록 새로고침") }
                }
                if (vm.models.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text("이 키로 쓸 수 있는 모델 · 위쪽이 추천 (빠른 flash 우선)", color = InkSub, fontSize = 12.sp)
                    Spacer(Modifier.height(4.dp))
                    vm.models.forEach { m ->
                        val sel = m.id == vm.modelId
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (sel) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                                .clickable { vm.selectModel(m.id) }
                                .padding(end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = sel, onClick = { vm.selectModel(m.id) })
                            Column {
                                Text(m.id, color = Ink, fontSize = 14.sp)
                                if (m.displayName != m.id) Text(m.displayName, color = InkSub, fontSize = 11.sp)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = manualModel,
                    onValueChange = { manualModel = it },
                    label = { Text("모델 ID 직접 입력 (선택)") },
                    placeholder = { Text(AppSettings.DEFAULT_MODEL) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    trailingIcon = {
                        TextButton(onClick = { vm.selectModel(manualModel); manualModel = "" }, enabled = manualModel.isNotBlank()) {
                            Text("적용")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "선택한 모델이 혼잡하면(서버 오류) 자동으로 다른 flash 모델로 다시 시도해요.",
                    color = InkSub, fontSize = 12.sp
                )
            }

            // ───── 취향 ─────
            WhiteCard(Modifier.fillMaxWidth()) {
                SectionHeader(Icons.Outlined.Palette, "AI 보정 취향")
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = style,
                    onValueChange = { style = it.take(500) },
                    label = { Text("내 사진 취향 (선택)") },
                    placeholder = { Text("예: 따뜻한 필름 톤 좋아함, 과한 보정은 싫음") },
                    minLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("촬영 직후 자동 색감 보정", color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text("끄면 보정 화면에서 버튼을 눌러야 실행돼요 (API 사용량 절약)", color = InkSub, fontSize = 12.sp)
                    }
                    Switch(checked = autoColor, onCheckedChange = { autoColor = it })
                }
            }

            Text(
                "SmartCam v${BuildConfig.VERSION_NAME} · 사진은 분석을 위해 Google Gemini로 전송돼요",
                color = InkSub, fontSize = 11.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 4.dp)
            )
        }

        // ───── 하단 고정 버튼 ─────
        Box(Modifier.fillMaxWidth().background(Surface0).padding(16.dp)) {
            GradientButton(if (hasKey) "저장하고 카메라로" else "키를 먼저 저장해주세요", Modifier.fillMaxWidth(), enabled = hasKey) {
                AppSettings.stylePreference = style
                AppSettings.autoColor = autoColor
                vm.closeSettings()
            }
        }
    }
}

@Composable
private fun SectionHeader(icon: ImageVector, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = BrandIndigo, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(title, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun StatusBox(vm: CamViewModel) {
    if (!vm.settingsBusy && vm.settingsStatus.isBlank()) return
    val err = vm.settingsError && !vm.settingsBusy
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (err) Color(0xFFFDECEC) else Color(0xFFEEF0FF))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (vm.settingsBusy) {
            CircularProgressIndicator(color = BrandIndigo, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(
            vm.settingsStatus.ifBlank { "처리 중…" },
            color = if (err) ErrorRed else Ink, fontSize = 13.sp, lineHeight = 18.sp
        )
    }
}
