package com.hongbong.smartcam.camera

import android.hardware.camera2.CaptureRequest
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.ImageCapture
import com.hongbong.smartcam.ai.SceneAdvice
import kotlin.math.roundToInt

/** Gemini 장면 분석 결과를 실제 카메라에 적용 (노출 보정, 화이트밸런스, 플래시) */
object CameraSettings {

    @OptIn(ExperimentalCamera2Interop::class)
    fun apply(camera: Camera, imageCapture: ImageCapture, advice: SceneAdvice) {
        // 1) 노출 보정 (EV → 기기별 보정 단계 인덱스로 변환)
        val exposure = camera.cameraInfo.exposureState
        if (exposure.isExposureCompensationSupported) {
            val step = exposure.exposureCompensationStep.toFloat()
            val range = exposure.exposureCompensationRange
            val index = (advice.exposureEv / step).roundToInt().coerceIn(range.lower, range.upper)
            camera.cameraControl.setExposureCompensationIndex(index)
        }

        // 2) 화이트밸런스 (Camera2 interop)
        val awb = when (advice.whiteBalance) {
            "DAYLIGHT" -> CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT
            "CLOUDY" -> CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT
            "SHADE" -> CaptureRequest.CONTROL_AWB_MODE_SHADE
            "INCANDESCENT" -> CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT
            "FLUORESCENT" -> CaptureRequest.CONTROL_AWB_MODE_FLUORESCENT
            else -> CaptureRequest.CONTROL_AWB_MODE_AUTO
        }
        Camera2CameraControl.from(camera.cameraControl).setCaptureRequestOptions(
            CaptureRequestOptions.Builder()
                .setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, awb)
                .build()
        )

        // 3) 플래시
        imageCapture.flashMode = when (advice.flash) {
            "ON" -> ImageCapture.FLASH_MODE_ON
            "OFF" -> ImageCapture.FLASH_MODE_OFF
            else -> ImageCapture.FLASH_MODE_AUTO
        }
    }

    /** 사용자가 고른 플래시 > AI 추천 순. 플래시가 없는 렌즈(전면 등)는 항상 끔 */
    fun flashMode(choice: com.hongbong.smartcam.ui.FlashChoice, advice: SceneAdvice?, hasFlash: Boolean): Int {
        if (!hasFlash) return ImageCapture.FLASH_MODE_OFF
        val f = when (choice) {
            com.hongbong.smartcam.ui.FlashChoice.AI -> advice?.flash ?: "AUTO"
            else -> choice.name
        }
        return when (f) {
            "ON" -> ImageCapture.FLASH_MODE_ON
            "OFF" -> ImageCapture.FLASH_MODE_OFF
            else -> ImageCapture.FLASH_MODE_AUTO
        }
    }

    fun reset(camera: Camera, imageCapture: ImageCapture) = apply(camera, imageCapture, SceneAdvice())

    fun wbLabel(wb: String) = when (wb) {
        "DAYLIGHT" -> "주광"
        "CLOUDY" -> "흐림"
        "SHADE" -> "그늘"
        "INCANDESCENT" -> "백열등"
        "FLUORESCENT" -> "형광등"
        else -> "자동"
    }

    fun flashLabel(f: String) = when (f) { "ON" -> "켬"; "OFF" -> "끔"; else -> "자동" }
}
