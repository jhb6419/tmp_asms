package com.hongbong.smartcam.ai

import android.graphics.Bitmap
import android.util.Base64
import com.hongbong.smartcam.settings.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

object GeminiClient {
    private val http = OkHttpClient.Builder()
        .callTimeout(60, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

    suspend fun analyzeScene(frame: Bitmap): SceneAdvice =
        ask(frame, Prompts.SCENE, SceneAdvice.serializer()).let {
            it.copy(
                exposureEv = it.exposureEv.coerceIn(-2f, 2f),
                tips = it.tips.take(3),
                subjectBox = it.subjectBox.validBox(),
                targetBox = it.targetBox.validBox(),
                pose = it.pose.filter { p -> p.point.size == 2 }
                    .map { p -> p.copy(point = p.point.map { v -> v.coerceIn(0, 1000) }) }
            )
        }

    suspend fun analyzeColor(photo: Bitmap): ColorAdvice =
        ask(photo, Prompts.COLOR, ColorAdvice.serializer()).let {
            it.copy(
                brightness = it.brightness.coerceIn(-1f, 1f),
                contrast = it.contrast.coerceIn(-1f, 1f),
                saturation = it.saturation.coerceIn(-1f, 1f),
                warmth = it.warmth.coerceIn(-1f, 1f)
            )
        }

    private suspend fun <T> ask(
        image: Bitmap,
        prompt: String,
        deserializer: DeserializationStrategy<T>
    ): T = withContext(Dispatchers.IO) {
        val key = AppSettings.apiKey
        require(key.isNotBlank()) { "설정에서 Gemini API 키를 입력해주세요" }
        val fullPrompt = AppSettings.stylePreference.takeIf { it.isNotBlank() }
            ?.let { "$prompt\n\nUser's personal preference (follow it): $it" } ?: prompt

        val body = buildJsonObject {
            putJsonArray("contents") {
                addJsonObject {
                    putJsonArray("parts") {
                        addJsonObject { put("text", fullPrompt) }
                        addJsonObject {
                            putJsonObject("inline_data") {
                                put("mime_type", "image/jpeg")
                                put("data", image.toJpegBase64(maxSide = 1024))
                            }
                        }
                    }
                }
            }
            putJsonObject("generationConfig") {
                put("responseMimeType", "application/json")
                put("temperature", 0.2)
            }
        }

        val url = "https://generativelanguage.googleapis.com/v1beta/models/" +
            "${AppSettings.model}:generateContent"
        val request = Request.Builder()
            .url(url)
            .header("x-goog-api-key", key)
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()

        http.newCall(request).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error(
                when (resp.code) {
                    400, 401, 403 -> "API 키를 확인해주세요 (${resp.code})"
                    404 -> "모델 이름을 확인해주세요: ${AppSettings.model}"
                    429 -> "요청 한도 초과. 잠시 후 다시 시도해주세요"
                    else -> "Gemini 오류 ${resp.code}: ${raw.take(150)}"
                }
            )
            val text = json.parseToJsonElement(raw).jsonObject["candidates"]
                ?.jsonArray?.firstOrNull()?.jsonObject?.get("content")
                ?.jsonObject?.get("parts")?.jsonArray?.firstOrNull()
                ?.jsonObject?.get("text")?.jsonPrimitive?.content
                ?: error("Gemini 응답이 비어 있어요")
            val cleaned = text.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
            json.decodeFromString(deserializer, cleaned)
        }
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
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }
}
