package com.hongbong.smartcam.settings

import android.content.Context
import android.content.SharedPreferences
import com.hongbong.smartcam.BuildConfig

/** 앱 안에서 입력한 설정 (휴대폰에만 저장됨). API 키는 Keystore 로 암호화해 보관. */
object AppSettings {
    const val DEFAULT_MODEL = "gemini-2.5-flash"

    private lateinit var prefs: SharedPreferences
    private lateinit var secure: SecureKeyStore

    /** 복호화한 키를 메모리에만 캐시 (매 요청마다 Keystore 접근 방지) */
    @Volatile private var cachedKey: String? = null

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences("smartcam_settings", Context.MODE_PRIVATE)
        secure = SecureKeyStore(context)
        // v0.1 에서 평문으로 저장했던 키가 있으면 암호화 저장소로 옮기고 평문은 지운다.
        prefs.getString("api_key", null)?.takeIf { it.isNotBlank() }?.let { old ->
            if (secure.saveKey(old)) prefs.edit().remove("api_key").apply()
        }
        cachedKey = secure.loadKey()
    }

    /** 저장된 키 → 없으면 local.properties 의 개발용 기본값 */
    val apiKey: String
        get() = cachedKey?.takeIf { it.isNotBlank() } ?: BuildConfig.GEMINI_API_KEY

    fun saveApiKey(key: String): Boolean {
        val k = key.trim()
        if (k.isEmpty()) return false
        val ok = secure.saveKey(k)
        if (ok) cachedKey = k
        return ok
    }

    fun deleteApiKey() {
        secure.deleteKey()
        cachedKey = null
    }

    /** 화면 표시용: 앞 4자리 + 뒤 4자리만 */
    val keyHint: String
        get() {
            val k = apiKey
            return when {
                k.isBlank() -> ""
                k.length <= 10 -> "••••"
                else -> "${k.take(4)}••••${k.takeLast(4)}"
            }
        }

    var model: String
        get() = prefs.getString("model", null)?.takeIf { it.isNotBlank() }
            ?: BuildConfig.GEMINI_MODEL.ifBlank { DEFAULT_MODEL }
        set(v) = prefs.edit().putString("model", v.trim()).apply()

    /** 마지막으로 조회한 모델 목록 (추천 순). 선택 모델이 혼잡할 때 대체 모델로 사용 */
    var knownModels: List<String>
        get() = prefs.getString("models_cache", "").orEmpty().split('\n').filter { it.isNotBlank() }
        set(v) = prefs.edit().putString("models_cache", v.joinToString("\n")).apply()

    /** 선택 모델이 실패할 때 차례로 시도할 모델 (최대 2개, 빠른 flash 계열 우선) */
    fun fallbackModels(current: String = model): List<String> {
        val known = knownModels.filter { it != current }
        val pool = known.ifEmpty { listOf("gemini-2.5-flash", "gemini-2.5-flash-lite", "gemini-2.0-flash") }
        return pool.filter { it != current && it.contains("flash") && !it.contains("preview") }.take(2)
            .ifEmpty { pool.filter { it != current }.take(2) }
    }

    /** 사용자 취향 (예: "따뜻한 톤 선호, 과한 보정 싫음") → AI 프롬프트에 추가됨 */
    var stylePreference: String
        get() = prefs.getString("style", "") ?: ""
        set(v) = prefs.edit().putString("style", v.trim()).apply()

    /** 촬영 직후 AI 색감 보정을 자동으로 실행할지 */
    var autoColor: Boolean
        get() = prefs.getBoolean("auto_color", true)
        set(v) = prefs.edit().putBoolean("auto_color", v).apply()

    /** 3분할 격자 표시 */
    var showGrid: Boolean
        get() = prefs.getBoolean("show_grid", true)
        set(v) = prefs.edit().putBoolean("show_grid", v).apply()

    val hasApiKey: Boolean get() = apiKey.isNotBlank()
}
