package com.hongbong.smartcam.ai

/** Gemini 호출 실패 종류. 화면에 보여줄 문구는 [userMessage] 에서 만든다. */
enum class ErrorKind {
    NO_KEY, AUTH, MODEL, QUOTA, NETWORK, TIMEOUT, SERVER, BAD_REQUEST, BAD_RESPONSE, BLOCKED
}

/** message 에는 API 키나 이미지 데이터를 절대 넣지 않는다. */
class GeminiException(val kind: ErrorKind, message: String, val httpCode: Int = 0) : Exception(message) {
    /** 서버가 준 원인 (짧게) */
    private val detail: String
        get() = buildString {
            if (httpCode > 0) append("HTTP ").append(httpCode)
            val m = message.orEmpty()
            if (m.isNotBlank() && !m.startsWith("HTTP")) {
                if (isNotEmpty()) append(": ")
                append(m.take(120))
            }
        }

    /** 사용자에게 보여줄 한국어 안내 */
    fun userMessage(): String = when (kind) {
        ErrorKind.NO_KEY -> "설정에서 Gemini API 키를 입력해주세요"
        ErrorKind.AUTH -> "API 키가 올바르지 않거나 권한이 없어요 ($detail)"
        ErrorKind.MODEL -> "이 모델은 사용할 수 없어요. 설정에서 '작동하는 모델 찾기'를 눌러주세요 ($detail)"
        ErrorKind.QUOTA -> "이 모델의 사용 한도를 넘었어요. 다른 모델을 쓰거나 잠시 후 시도해주세요 ($detail)"
        ErrorKind.NETWORK -> "네트워크에 연결할 수 없어요"
        ErrorKind.TIMEOUT -> "응답 시간이 초과됐어요. 다시 시도해주세요"
        ErrorKind.SERVER -> "Gemini 서버가 혼잡해요. 잠시 후 다시 시도하거나 다른 모델을 골라주세요 ($detail)"
        ErrorKind.BLOCKED -> "안전 정책으로 요청이 차단됐어요"
        ErrorKind.BAD_REQUEST -> "이 모델이 요청 형식을 받지 않아요 ($detail)"
        ErrorKind.BAD_RESPONSE -> "AI 응답을 해석하지 못했어요 ($message)"
    }
}

data class ModelInfo(val id: String, val displayName: String)

/** 예외를 화면용 문구로 */
fun Throwable.toUserMessage(fallback: String): String = when (this) {
    is GeminiException -> userMessage()
    else -> message ?: fallback
}
