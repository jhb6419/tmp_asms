package com.hongbong.smartcam.ai

import android.graphics.Bitmap
import android.util.Base64
import com.hongbong.smartcam.settings.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.*
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Gemini REST 직접 호출.
 * - API 키는 URL이 아니라 x-goog-api-key 헤더로만 보낸다.
 * - 코루틴이 취소되면(화면 이탈 등) HTTP 요청도 함께 취소된다.
 * - responseSchema 로 JSON 구조를 강제하고, 모델이 스키마를 거부하면(400) 스키마 없이 1회 재시도한다.
 */
object GeminiClient {
    private const val BASE = "https://generativelanguage.googleapis.com/v1beta"
    private const val KEY_HEADER = "x-goog-api-key"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    private val MODEL_ID_REGEX = Regex("""[A-Za-z0-9._\-]+""")

    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .callTimeout(60, TimeUnit.SECONDS)
        .build()

    private val json get() = GeminiParser.json

    // ───────── 설정 화면용 ─────────

    /** 이 키로 쓸 수 있는 모델 목록 (추천 순) */
    suspend fun listModels(apiKey: String): List<ModelInfo> {
        val request = Request.Builder()
            .url("$BASE/models?pageSize=200")
            .header(KEY_HEADER, apiKey.trim())
            .get()
            .build()
        val (code, body) = execute(request)
        if (code != 200) throw GeminiParser.mapHttpError(code, body)
        return GeminiParser.parseModelList(body)
    }

    /** 연결 테스트: 아주 짧은 generateContent 1회 */
    suspend fun testConnection(apiKey: String, modelId: String) {
        val payload = buildJsonObject {
            putJsonArray("contents") {
                addJsonObject {
                    put("role", "user")
                    putJsonArray("parts") { addJsonObject { put("text", "연결 테스트입니다. OK 한 단어로만 답하세요.") } }
                }
            }
        }
        val (code, body) = postWithRetry(apiKey, modelId, payload)
        if (code != 200) throw GeminiParser.mapHttpError(code, body)
        GeminiParser.extractText(body)
    }

    /**
     * 후보 모델을 차례로 연결 테스트해서 처음으로 성공한 모델 ID 를 돌려준다.
     * @param onTry 진행 상황 표시용
     */
    suspend fun findWorkingModel(apiKey: String, candidates: List<String>, onTry: (String) -> Unit): String? {
        for (id in candidates) {
            onTry(id)
            try {
                testConnection(apiKey, id)
                return id
            } catch (e: GeminiException) {
                if (e.kind == ErrorKind.AUTH || e.kind == ErrorKind.NETWORK) throw e
            }
        }
        return null
    }

    /** 마지막 분석에 실제로 사용된 모델 (대체 모델로 넘어갔는지 확인용) */
    @Volatile var lastUsedModel: String = ""
        private set

    // ───────── 카메라 기능 ─────────

    suspend fun analyzeScene(frame: Bitmap, zoom: Float): SceneAdvice =
        ask(
            frame, Prompts.SCENE, Schemas.scene(), SceneAdvice.serializer(),
            extra = "Current zoom: %.1fx. Use zoomSuggestion to recommend a different zoom if it would clearly help.".format(zoom)
        ).let {
            it.copy(
                exposureEv = it.exposureEv.coerceIn(-2f, 2f),
                zoomSuggestion = it.zoomSuggestion.coerceIn(0f, 10f),
                tips = it.tips.take(3),
                subjectBox = it.subjectBox.validBox(),
                targetBox = it.targetBox.validBox(),
                pose = it.pose.filter { p -> p.point.size == 2 }
                    .map { p -> p.copy(point = p.point.map { v -> v.coerceIn(0, 1000) }) }
            )
        }

    suspend fun analyzeColor(photo: Bitmap): ColorAdvice =
        ask(photo, Prompts.COLOR, Schemas.color(), ColorAdvice.serializer()).let {
            it.copy(
                brightness = it.brightness.coerceIn(-1f, 1f),
                contrast = it.contrast.coerceIn(-1f, 1f),
                saturation = it.saturation.coerceIn(-1f, 1f),
                warmth = it.warmth.coerceIn(-1f, 1f)
            )
        }

    // ───────── 내부 ─────────

    private suspend fun <T> ask(
        image: Bitmap,
        systemPrompt: String,
        schema: JsonObject,
        deserializer: DeserializationStrategy<T>,
        extra: String = ""
    ): T {
        val key = AppSettings.apiKey
        if (key.isBlank()) throw GeminiException(ErrorKind.NO_KEY, "API 키 없음")
        val model = AppSettings.model

        val imageB64 = withContext(Dispatchers.Default) { image.toJpegBase64(maxSide = 1024) }
        val userText = buildString {
            append("Analyze the attached image and answer with the JSON object only.")
            if (extra.isNotBlank()) append("\n").append(extra)
            AppSettings.stylePreference.takeIf { it.isNotBlank() }?.let {
                append("\n\nUser's personal preference (follow it): ").append(it.take(500))
            }
        }

        // 선택 모델 → (혼잡/사용불가/한도초과면) 대체 모델 순으로 시도
        var lastError: GeminiException? = null
        for (candidate in listOf(model) + AppSettings.fallbackModels(model)) {
            try {
                val text = generate(key, candidate, systemPrompt, imageB64, userText, schema)
                val result = try {
                    json.decodeFromString(deserializer, GeminiParser.extractJsonObject(text))
                } catch (e: GeminiException) {
                    throw e
                } catch (e: Exception) {
                    throw GeminiException(ErrorKind.BAD_RESPONSE, "결과 형식 오류")
                }
                lastUsedModel = candidate
                return result
            } catch (e: GeminiException) {
                lastError = e
                if (e.kind !in FALLBACK_KINDS) throw e
            }
        }
        throw lastError ?: GeminiException(ErrorKind.SERVER, "알 수 없는 오류")
    }

    private val FALLBACK_KINDS = setOf(ErrorKind.SERVER, ErrorKind.MODEL, ErrorKind.QUOTA, ErrorKind.TIMEOUT)

    /** 한 모델로 생성. 스키마/thinking 설정을 거부(400)하면 기본 설정으로 1회 재시도 */
    private suspend fun generate(
        key: String, model: String, system: String, imageB64: String, userText: String, schema: JsonObject
    ): String {
        var (code, body) = postWithRetry(key, model, payload(model, system, imageB64, userText, schema, tuned = true))
        if (code == 400 && GeminiParser.mapHttpError(code, body).kind == ErrorKind.BAD_REQUEST) {
            val retry = postWithRetry(key, model, payload(model, system, imageB64, userText, null, tuned = false))
            code = retry.first; body = retry.second
        }
        if (code != 200) throw GeminiParser.mapHttpError(code, body)
        return GeminiParser.extractText(body)
    }

    private fun payload(
        model: String, system: String, imageB64: String, userText: String, schema: JsonObject?, tuned: Boolean
    ) = buildJsonObject {
        putJsonObject("systemInstruction") {
            putJsonArray("parts") { addJsonObject { put("text", system) } }
        }
        putJsonArray("contents") {
            addJsonObject {
                put("role", "user")
                putJsonArray("parts") {
                    addJsonObject {
                        putJsonObject("inlineData") {
                            put("mimeType", "image/jpeg")
                            put("data", imageB64)
                        }
                    }
                    addJsonObject { put("text", userText) }
                }
            }
        }
        putJsonObject("generationConfig") {
            put("responseMimeType", "application/json")
            put("temperature", 0.2)
            if (schema != null) put("responseSchema", schema)
            // 2.5 flash 계열은 생각(thinking) 단계를 끄면 응답이 몇 배 빨라진다 (카메라는 속도가 중요)
            if (tuned && model.contains("2.5-flash")) {
                putJsonObject("thinkingConfig") { put("thinkingBudget", 0) }
            }
        }
    }

    private suspend fun post(apiKey: String, modelId: String, payload: JsonObject): Pair<Int, String> {
        val id = modelId.trim().removePrefix("models/")
        if (!MODEL_ID_REGEX.matches(id)) throw GeminiException(ErrorKind.MODEL, "모델 ID 형식 오류")
        val request = Request.Builder()
            .url("$BASE/models/$id:generateContent")
            .header(KEY_HEADER, apiKey.trim())
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()
        return execute(request)
    }

    private val RETRY_CODES = setOf(500, 502, 503, 504)

    /** 일시적 서버 오류(500/503 등 — 'model is overloaded')는 잠깐 기다렸다 최대 2번 더 시도 */
    private suspend fun postWithRetry(apiKey: String, modelId: String, payload: JsonObject): Pair<Int, String> {
        var attempt = 0
        while (true) {
            val res = post(apiKey, modelId, payload)
            if (res.first !in RETRY_CODES || attempt >= 2) return res
            attempt++
            delay(1200L * attempt)
        }
    }

    /** 취소 가능한 비동기 호출 */
    private suspend fun execute(request: Request): Pair<Int, String> =
        suspendCancellableCoroutine { cont ->
            val call = http.newCall(request)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resumeWithException(mapIo(e))
                }

                override fun onResponse(call: Call, response: Response) {
                    val result = try {
                        response.use { it.code to (it.body?.string() ?: "") }
                    } catch (e: IOException) {
                        if (cont.isActive) cont.resumeWithException(mapIo(e))
                        return
                    }
                    if (cont.isActive) cont.resume(result)
                }
            })
        }

    private fun mapIo(e: IOException) = when (e) {
        is InterruptedIOException -> GeminiException(ErrorKind.TIMEOUT, "timeout")
        else -> GeminiException(ErrorKind.NETWORK, "network")
    }

    private fun List<Int>.validBox(): List<Int> {
        if (size != 4) return emptyList()
        val b = map { it.coerceIn(0, 1000) }
        return if (b[2] > b[0] && b[3] > b[1]) b else emptyList()
    }

    private fun Bitmap.toJpegBase64(maxSide: Int): String {
        val scale = maxSide.toFloat() / maxOf(width, height)
        val src = if (scale < 1f)
            Bitmap.createScaledBitmap(this, (width * scale).toInt(), (height * scale).toInt(), true)
        else this
        val out = ByteArrayOutputStream()
        src.compress(Bitmap.CompressFormat.JPEG, 85, out)
        if (src !== this) src.recycle()
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }
}
