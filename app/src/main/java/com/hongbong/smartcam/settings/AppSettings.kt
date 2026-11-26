package com.hongbong.smartcam.settings

import android.content.Context
import android.content.SharedPreferences
import com.hongbong.smartcam.BuildConfig

/** 앱 안에서 입력한 설정 (휴대폰에만 저장됨) */
object AppSettings {
    private lateinit var prefs: SharedPreferences

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences("smartcam_settings", Context.MODE_PRIVATE)
    }

    var apiKey: String
        get() = prefs.getString("api_key", null)?.takeIf { it.isNotBlank() } ?: BuildConfig.GEMINI_API_KEY
        set(v) = prefs.edit().putString("api_key", v.trim()).apply()

    var model: String
        get() = prefs.getString("model", null)?.takeIf { it.isNotBlank() } ?: BuildConfig.GEMINI_MODEL
        set(v) = prefs.edit().putString("model", v.trim()).apply()

    /** 사용자 취향 (예: "따뜻한 톤 선호, 과한 보정 싫음") → AI 프롬프트에 추가됨 */
    var stylePreference: String
        get() = prefs.getString("style", "") ?: ""
        set(v) = prefs.edit().putString("style", v.trim()).apply()

    val hasApiKey: Boolean get() = apiKey.isNotBlank()
}
