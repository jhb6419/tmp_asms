package com.hongbong.smartcam.ai

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Gemini 응답 해석·오류 매핑. Android 의존성이 없어 JVM 단위 테스트가 가능하다. */
object GeminiParser {

    val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

    /** 카메라 앱에 맞지 않는 모델(이미지 생성, 음성, 임베딩 등)은 목록에서 숨긴다. */
    private val HIDDEN_KEYWORDS = listOf(
        "embedding", "tts", "image", "imagen", "live", "audio", "aqa", "veo", "lyria", "banana",
        "robotics", "computer-use", "transcribe", "omni", "customtools", "gemma", "learnlm", "thinking",
    )

    private fun JsonElement?.asObj(): JsonObject? = this as? JsonObject
    private fun JsonElement?.asArr(): JsonArray? = this as? JsonArray
    private fun JsonElement?.asStr(): String? {
        val p = this as? JsonPrimitive ?: return null
        return if (p.isString) p.content else null
    }

    private fun parseObject(body: String): JsonObject? = try {
        json.parseToJsonElement(body) as? JsonObject
    } catch (e: Exception) {
        null
    }

    /** generateContent 응답에서 모델이 출력한 텍스트만 꺼낸다 (thinking 요약 파트는 제외, 여러 파트는 이어붙임). */
    fun extractText(body: String): String {
        val root = parseObject(body)
            ?: throw GeminiException(ErrorKind.BAD_RESPONSE, "응답이 JSON이 아닙니다")
        val candidates = root["candidates"].asArr()
        if (candidates == null || candidates.isEmpty()) {
            val block = root["promptFeedback"].asObj()?.get("blockReason").asStr()
            if (block != null) throw GeminiException(ErrorKind.BLOCKED, "차단됨: $block")
            throw GeminiException(ErrorKind.BAD_RESPONSE, "응답에 결과가 없습니다")
        }
        val first = candidates[0].asObj()
        val parts = first?.get("content").asObj()?.get("parts").asArr()
        val sb = StringBuilder()
        parts?.forEach { p ->
            val o = p.asObj() ?: return@forEach
            if ((o["thought"] as? JsonPrimitive)?.content == "true") return@forEach
            o["text"].asStr()?.let { sb.append(it) }
        }
        if (sb.isBlank()) {
            val reason = first?.get("finishReason").asStr() ?: "알 수 없음"
            if (reason == "SAFETY") throw GeminiException(ErrorKind.BLOCKED, "차단됨: SAFETY")
            throw GeminiException(ErrorKind.BAD_RESPONSE, "빈 응답 (finishReason: $reason)")
        }
        return sb.toString()
    }

    /** 모델이 출력한 텍스트에서 JSON 객체 부분만 잘라낸다 (```json 코드블록 등이 섞여도 동작). */
    fun extractJsonObject(text: String): String {
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        if (start < 0 || end <= start) throw GeminiException(ErrorKind.BAD_RESPONSE, "JSON 형식이 아닙니다")
        return text.substring(start, end + 1)
    }

    fun errorMessage(body: String): String =
        (parseObject(body)?.get("error").asObj()?.get("message").asStr() ?: "").take(200)

    fun mapHttpError(code: Int, body: String): GeminiException {
        val msg = errorMessage(body).ifEmpty { "HTTP $code" }
        val keyInvalid = body.contains("API_KEY_INVALID") || body.contains("API key not valid")
        val kind = when {
            code == 400 && keyInvalid -> ErrorKind.AUTH
            code == 400 -> ErrorKind.BAD_REQUEST
            code == 401 || code == 403 -> ErrorKind.AUTH
            code == 404 -> ErrorKind.MODEL
            code == 429 -> ErrorKind.QUOTA
            code in 500..599 -> ErrorKind.SERVER
            else -> ErrorKind.BAD_RESPONSE
        }
        return GeminiException(kind, msg, code)
    }

    /** models.list 응답에서 generateContent 지원 + 이미지 입력 가능한 모델만 추천 순으로. */
    fun parseModelList(body: String): List<ModelInfo> {
        val root = parseObject(body)
            ?: throw GeminiException(ErrorKind.BAD_RESPONSE, "모델 목록 형식이 올바르지 않습니다")
        val out = ArrayList<ModelInfo>()
        root["models"].asArr()?.forEach { m ->
            val o = m.asObj() ?: return@forEach
            val name = o["name"].asStr() ?: return@forEach
            val methods = o["supportedGenerationMethods"].asArr()?.mapNotNull { it.asStr() }.orEmpty()
            if ("generateContent" !in methods) return@forEach
            val id = name.removePrefix("models/")
            if (!id.startsWith("gemini")) return@forEach
            if (HIDDEN_KEYWORDS.any { id.contains(it) }) return@forEach
            out.add(ModelInfo(id, o["displayName"].asStr() ?: id))
        }
        return out.sortedWith(
            compareBy<ModelInfo>({ if (isPreview(it.id)) 1 else 0 }, { group(it.id) }, { -version(it.id) }, { it.id })
        )
    }

    private fun isPreview(id: String) = id.contains("preview") || id.contains("exp")

    /** 카메라는 빠른 응답이 중요하므로 flash → flash-lite → pro 순 */
    private fun group(id: String): Int = when {
        id.contains("flash") && !id.contains("lite") -> 0
        id.contains("flash") -> 1
        else -> 2
    }

    private val versionRegex = Regex("""(\d+)(?:\.(\d+))?""")

    private fun version(id: String): Double {
        val m = versionRegex.find(id) ?: return 0.0
        return (m.groupValues[1].toDoubleOrNull() ?: 0.0) * 100 + (m.groupValues[2].toDoubleOrNull() ?: 0.0)
    }
}
