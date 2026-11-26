package com.hongbong.smartcam.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.camera.core.CameraSelector
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hongbong.smartcam.ai.ColorAdvice
import com.hongbong.smartcam.ai.GeminiClient
import com.hongbong.smartcam.ai.ModelInfo
import com.hongbong.smartcam.ai.SceneAdvice
import com.hongbong.smartcam.ai.toUserMessage
import com.hongbong.smartcam.edit.ColorAdjust
import com.hongbong.smartcam.edit.ColorParams
import com.hongbong.smartcam.settings.AppSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 플래시: AI = 분석 결과를 따름, 나머지는 사용자가 직접 고정 */
enum class FlashChoice(val label: String) { AI("AI"), AUTO("자동"), ON("켬"), OFF("끔") }

class CamViewModel : ViewModel() {
    // 설정 화면 (키가 없으면 처음에 자동으로 열림)
    var showSettings by mutableStateOf(false)
    // 키가 없으면 소개 화면부터
    var showWelcome by mutableStateOf(!AppSettings.hasApiKey); private set

    fun finishWelcome() {
        showWelcome = false
        if (!AppSettings.hasApiKey) openSettings()
    }

    // ───── 촬영 화면 ─────
    var sceneAdvice by mutableStateOf<SceneAdvice?>(null); private set
    /** 분석 당시의 줌/렌즈. 이후 바뀌면 화면 가이드 좌표가 맞지 않으므로 가이드를 숨긴다. */
    var sceneZoom by mutableStateOf(1f); private set
    var sceneLens by mutableStateOf(CameraSelector.LENS_FACING_BACK); private set
    var sceneAnalyzing by mutableStateOf(false); private set
    var message by mutableStateOf<String?>(null)

    var lensFacing by mutableStateOf(CameraSelector.LENS_FACING_BACK); private set
    var zoom by mutableStateOf(1f)
    var minZoom by mutableStateOf(1f)
    var maxZoom by mutableStateOf(1f)
    var flashChoice by mutableStateOf(FlashChoice.AI)
    var timerSec by mutableStateOf(0)        // 0, 3, 10
    var showGrid by mutableStateOf(AppSettings.showGrid)

    // ───── 보정 화면 ─────
    var photo by mutableStateOf<Bitmap?>(null); private set       // 원본 (풀해상도)
    var preview by mutableStateOf<Bitmap?>(null); private set     // 화면 표시용 축소본
    var params by mutableStateOf(ColorParams())
    var colorAdvice by mutableStateOf<ColorAdvice?>(null); private set
    var colorAnalyzing by mutableStateOf(false); private set
    var saving by mutableStateOf(false); private set

    private var sceneJob: Job? = null
    private var colorJob: Job? = null

    // ───── 설정 화면 ─────
    var models by mutableStateOf<List<ModelInfo>>(emptyList()); private set
    var settingsBusy by mutableStateOf(false); private set
    var settingsStatus by mutableStateOf(""); private set
    var settingsError by mutableStateOf(false); private set
    var keyHint by mutableStateOf(AppSettings.keyHint); private set
    var modelId by mutableStateOf(AppSettings.model); private set

    // ───────── 카메라 ─────────

    fun toggleLens() {
        lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK)
            CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
    }

    fun cycleFlash() {
        flashChoice = FlashChoice.entries[(flashChoice.ordinal + 1) % FlashChoice.entries.size]
    }

    fun cycleTimer() {
        timerSec = when (timerSec) { 0 -> 3; 3 -> 10; else -> 0 }
    }

    fun toggleGrid() {
        showGrid = !showGrid
        AppSettings.showGrid = showGrid
    }

    /** 가이드(박스·포즈)가 현재 화면과 맞는지 */
    val guideValid: Boolean
        get() = sceneAdvice != null && lensFacing == sceneLens &&
            kotlin.math.abs(zoom - sceneZoom) / sceneZoom < 0.08f

    fun analyzeScene(frame: Bitmap) {
        if (sceneAnalyzing) return
        sceneAnalyzing = true
        val z = zoom
        val lens = lensFacing
        sceneJob = viewModelScope.launch {
            try {
                val advice = GeminiClient.analyzeScene(frame, z)
                noteFallback()
                sceneZoom = z
                sceneLens = lens
                sceneAdvice = advice
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = e.toUserMessage("장면 분석 실패")
            } finally {
                sceneAnalyzing = false
            }
        }
    }

    /** 선택 모델이 혼잡해서 대체 모델로 처리됐으면 알려준다 */
    private fun noteFallback() {
        val used = GeminiClient.lastUsedModel
        if (used.isNotBlank() && used != AppSettings.model) {
            message = "${AppSettings.model} 응답이 없어 $used 모델로 분석했어요"
        }
    }

    fun cancelScene() {
        sceneJob?.cancel()
        sceneAnalyzing = false
    }

    fun clearScene() {
        cancelScene()
        sceneAdvice = null
        flashChoice = FlashChoice.AI
    }

    // ───────── 보정 ─────────

    fun setCaptured(bitmap: Bitmap) {
        photo = bitmap
        val scale = 2048f / maxOf(bitmap.width, bitmap.height)
        preview = if (scale < 1f)
            Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt(), (bitmap.height * scale).toInt(), true)
        else bitmap
        params = ColorParams()
        colorAdvice = null
        if (AppSettings.autoColor && AppSettings.hasApiKey) analyzeColor()
    }

    fun analyzeColor() {
        val img = preview ?: return
        if (colorAnalyzing) return
        colorAnalyzing = true
        colorJob = viewModelScope.launch {
            try {
                val advice = GeminiClient.analyzeColor(img)
                noteFallback()
                colorAdvice = advice
                params = ColorParams(advice.brightness, advice.contrast, advice.saturation, advice.warmth)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = e.toUserMessage("색감 분석 실패")
            } finally {
                colorAnalyzing = false
            }
        }
    }

    fun resetParams() { params = ColorParams() }

    fun applyAiParams() {
        colorAdvice?.let { params = ColorParams(it.brightness, it.contrast, it.saturation, it.warmth) }
    }

    /** 마지막으로 저장한 사진 (촬영 화면 왼쪽 아래 썸네일) */
    var lastSavedUri by mutableStateOf<android.net.Uri?>(null); private set
    var lastThumb by mutableStateOf<Bitmap?>(null); private set

    fun save(context: Context, onDone: () -> Unit) {
        val src = photo ?: return
        if (saving) return
        saving = true
        viewModelScope.launch {
            val uri = runCatching {
                val rendered = ColorAdjust.render(src, params)
                try {
                    val u = ColorAdjust.saveToGallery(context, rendered)
                    if (u != null) {
                        val s = 240f / maxOf(rendered.width, rendered.height)
                        lastThumb = Bitmap.createScaledBitmap(
                            rendered, (rendered.width * s).toInt().coerceAtLeast(1),
                            (rendered.height * s).toInt().coerceAtLeast(1), true
                        )
                    }
                    u
                } finally {
                    rendered.recycle()
                }
            }.getOrNull()
            saving = false
            if (uri != null) {
                lastSavedUri = uri
                message = "갤러리에 저장했어요"
                onDone()
            } else {
                message = "저장하지 못했어요"
            }
        }
    }

    fun discard() {
        colorJob?.cancel()
        colorAnalyzing = false
        photo = null; preview = null; colorAdvice = null; params = ColorParams()
    }

    // ───────── 설정 ─────────

    fun openSettings() {
        keyHint = AppSettings.keyHint
        modelId = AppSettings.model
        settingsStatus = ""
        settingsError = false
        showSettings = true
    }

    fun closeSettings() {
        if (AppSettings.hasApiKey) showSettings = false
    }

    private fun status(text: String, error: Boolean = false) {
        settingsStatus = text
        settingsError = error
    }

    /** 키 저장 → 모델 목록 조회로 키를 바로 검증 */
    fun saveKey(input: String) {
        val key = input.trim()
        if (key.isEmpty()) return
        if (!AppSettings.saveApiKey(key)) {
            status("키를 안전하게 저장하지 못했어요", true); return
        }
        keyHint = AppSettings.keyHint
        refreshModels(afterSave = true)
    }

    fun deleteKey() {
        AppSettings.deleteApiKey()
        keyHint = AppSettings.keyHint
        models = emptyList()
        status("저장된 키를 삭제했어요")
    }

    fun refreshModels(afterSave: Boolean = false) {
        val key = AppSettings.apiKey
        if (key.isBlank() || settingsBusy) return
        settingsBusy = true
        status(if (afterSave) "키를 확인하는 중…" else "모델 목록을 불러오는 중…")
        viewModelScope.launch {
            try {
                val list = GeminiClient.listModels(key)
                models = list
                AppSettings.knownModels = list.map { it.id }
                if (list.isNotEmpty() && list.none { it.id == modelId }) {
                    selectModel(list.first().id)
                }
                status(
                    if (list.isEmpty()) "사용 가능한 모델이 없어요. 모델 ID를 직접 입력해주세요"
                    else (if (afterSave) "키 확인 완료. " else "") + "모델 ${list.size}개를 찾았어요",
                    list.isEmpty()
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status(e.toUserMessage("모델 목록을 불러오지 못했어요"), true)
            } finally {
                settingsBusy = false
            }
        }
    }

    fun selectModel(id: String) {
        val clean = id.trim().removePrefix("models/")
        if (clean.isEmpty()) return
        AppSettings.model = clean
        modelId = clean
    }

    /** 목록의 모델을 차례로 테스트해 실제로 응답하는 모델을 자동 선택 */
    fun findWorkingModel() {
        val key = AppSettings.apiKey
        if (key.isBlank() || settingsBusy) return
        settingsBusy = true
        viewModelScope.launch {
            try {
                if (models.isEmpty()) {
                    models = GeminiClient.listModels(key)
                    AppSettings.knownModels = models.map { it.id }
                }
                val candidates = (listOf(modelId) + models.map { it.id }).distinct().take(8)
                val found = GeminiClient.findWorkingModel(key, candidates) { status("$it 확인 중…") }
                if (found != null) {
                    selectModel(found)
                    status("$found 모델이 정상 응답해요. 이 모델로 설정했어요")
                } else {
                    status("응답하는 모델을 찾지 못했어요. Gemini 서버가 혼잡할 수 있으니 잠시 후 다시 시도해주세요", true)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status(e.toUserMessage("모델 확인 실패"), true)
            } finally {
                settingsBusy = false
            }
        }
    }

    fun testConnection() {
        val key = AppSettings.apiKey
        if (key.isBlank() || settingsBusy) return
        settingsBusy = true
        status("$modelId 연결 테스트 중…")
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { GeminiClient.testConnection(key, modelId) }
                status("연결 성공! $modelId 모델을 사용할 수 있어요")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status(e.toUserMessage("연결 실패"), true)
            } finally {
                settingsBusy = false
            }
        }
    }
}
