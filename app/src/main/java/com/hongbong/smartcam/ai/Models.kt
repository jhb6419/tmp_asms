package com.hongbong.smartcam.ai

import kotlinx.serialization.Serializable

/** Gemini가 프리뷰 프레임을 보고 돌려주는 장면 분석 + 촬영 세팅 */
@Serializable
data class SceneAdvice(
    val scene: String = "GENERAL",          // PORTRAIT, FOOD, LANDSCAPE, NIGHT, BACKLIT, MACRO, DOCUMENT, GENERAL
    val sceneLabel: String = "일반",
    val exposureEv: Float = 0f,             // -2.0 ~ 2.0
    val whiteBalance: String = "AUTO",      // AUTO, DAYLIGHT, CLOUDY, SHADE, INCANDESCENT, FLUORESCENT
    val flash: String = "AUTO",             // AUTO, ON, OFF
    val zoomSuggestion: Float = 0f,         // 추천 줌 배율 (0 = 현재 유지)
    val tips: List<String> = emptyList(),   // 구도 팁 (최대 3개)
    val reason: String = "",
    // ── 화면 가이드 (좌표는 0~1000, 화면 기준) ──
    val subjectName: String = "",            // 주 피사체 이름 (예: "사람", "커피잔")
    val subjectBox: List<Int> = emptyList(), // 현재 피사체 위치 [ymin, xmin, ymax, xmax]
    val targetBox: List<Int> = emptyList(),  // 피사체를 옮길 추천 위치 [ymin, xmin, ymax, xmax]
    val pose: List<PosePoint> = emptyList(), // 사람일 때 추천 포즈 관절 좌표
    val poseTip: String = ""                 // 포즈 설명 한 줄
)

@Serializable
data class PosePoint(
    val name: String,                        // head, neck, l_shoulder, r_shoulder, ...
    val point: List<Int> = emptyList()       // [y, x] 0~1000
)

/** Gemini가 촬영된 사진을 보고 추천하는 색감 보정값 (각 -1.0 ~ 1.0, 0 = 변화 없음) */
@Serializable
data class ColorAdvice(
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val warmth: Float = 0f,
    val style: String = "",
    val summary: String = ""
)
