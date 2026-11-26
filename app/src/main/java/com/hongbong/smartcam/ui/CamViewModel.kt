package com.hongbong.smartcam.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hongbong.smartcam.ai.ColorAdvice
import com.hongbong.smartcam.ai.GeminiClient
import com.hongbong.smartcam.ai.SceneAdvice
import com.hongbong.smartcam.edit.ColorAdjust
import com.hongbong.smartcam.edit.ColorParams
import com.hongbong.smartcam.settings.AppSettings
import kotlinx.coroutines.launch

class CamViewModel : ViewModel() {
    // 설정 화면 (키가 없으면 처음에 자동으로 열림)
    var showSettings by mutableStateOf(!AppSettings.hasApiKey)

    // 촬영 화면
    var sceneAdvice by mutableStateOf<SceneAdvice?>(null); private set
    var analyzing by mutableStateOf(false); private set
    var message by mutableStateOf<String?>(null)

    // 보정 화면
    var photo by mutableStateOf<Bitmap?>(null); private set       // 원본 (풀해상도)
    var preview by mutableStateOf<Bitmap?>(null); private set     // 화면 표시용 축소본
    var params by mutableStateOf(ColorParams())
    var colorAdvice by mutableStateOf<ColorAdvice?>(null); private set
    var saving by mutableStateOf(false); private set

    fun analyzeScene(frame: Bitmap) {
        if (analyzing) return
        analyzing = true
        viewModelScope.launch {
            runCatching { GeminiClient.analyzeScene(frame) }
                .onSuccess { sceneAdvice = it }
                .onFailure { message = it.message ?: "장면 분석 실패" }
            analyzing = false
        }
    }

    fun clearScene() { sceneAdvice = null }

    fun setCaptured(bitmap: Bitmap) {
        photo = bitmap
        val scale = 2048f / maxOf(bitmap.width, bitmap.height)
        preview = if (scale < 1f)
            Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt(), (bitmap.height * scale).toInt(), true)
        else bitmap
        params = ColorParams()
        colorAdvice = null
        analyzeColor()   // 촬영 직후 자동으로 AI 보정 추천
    }

    fun analyzeColor() {
        val img = preview ?: return
        if (analyzing) return
        analyzing = true
        viewModelScope.launch {
            runCatching { GeminiClient.analyzeColor(img) }
                .onSuccess {
                    colorAdvice = it
                    params = ColorParams(it.brightness, it.contrast, it.saturation, it.warmth)
                }
                .onFailure { message = it.message ?: "색감 분석 실패" }
            analyzing = false
        }
    }

    fun save(context: Context, onDone: () -> Unit) {
        val src = photo ?: return
        saving = true
        viewModelScope.launch {
            val ok = runCatching {
                ColorAdjust.saveToGallery(context, ColorAdjust.render(src, params))
            }.getOrDefault(false)
            message = if (ok) "갤러리에 저장했어요 (Pictures/SmartCam)" else "저장 실패"
            saving = false
            if (ok) onDone()
        }
    }

    fun discard() {
        photo = null; preview = null; colorAdvice = null; params = ColorParams()
    }
}
