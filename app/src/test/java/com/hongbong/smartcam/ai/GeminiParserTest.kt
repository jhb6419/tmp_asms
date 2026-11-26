package com.hongbong.smartcam.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiParserTest {

    @Test
    fun extractText_skipsThoughtParts_andJoinsText() {
        val body = """{"candidates":[{"content":{"parts":[
            {"text":"thinking...","thought":true},{"text":"{\"a\":"},{"text":"1}"}]}}]}"""
        assertEquals("{\"a\":1}", GeminiParser.extractText(body))
    }

    @Test
    fun extractText_blocked() {
        val body = """{"promptFeedback":{"blockReason":"SAFETY"}}"""
        val e = runCatching { GeminiParser.extractText(body) }.exceptionOrNull() as GeminiException
        assertEquals(ErrorKind.BLOCKED, e.kind)
    }

    @Test
    fun extractJsonObject_stripsCodeFence() {
        assertEquals("{\"x\":1}", GeminiParser.extractJsonObject("```json\n{\"x\":1}\n```"))
    }

    @Test
    fun sceneAdvice_parsesWithDefaults() {
        val json = GeminiParser.extractJsonObject("""{"scene":"FOOD","sceneLabel":"음식","exposureEv":0.3,"zoomSuggestion":2}""")
        val a = GeminiParser.json.decodeFromString(SceneAdvice.serializer(), json)
        assertEquals("FOOD", a.scene)
        assertEquals(2f, a.zoomSuggestion)
        assertTrue(a.tips.isEmpty())
    }

    @Test
    fun mapHttpError_kinds() {
        assertEquals(ErrorKind.AUTH, GeminiParser.mapHttpError(400, """{"error":{"message":"API key not valid"}}""").kind)
        assertEquals(ErrorKind.BAD_REQUEST, GeminiParser.mapHttpError(400, "{}").kind)
        assertEquals(ErrorKind.MODEL, GeminiParser.mapHttpError(404, "{}").kind)
        assertEquals(ErrorKind.QUOTA, GeminiParser.mapHttpError(429, "{}").kind)
        assertEquals(ErrorKind.SERVER, GeminiParser.mapHttpError(503, "{}").kind)
    }

    @Test
    fun parseModelList_filtersAndSorts() {
        val body = """{"models":[
          {"name":"models/gemini-2.5-pro","supportedGenerationMethods":["generateContent"]},
          {"name":"models/gemini-2.5-flash","supportedGenerationMethods":["generateContent"]},
          {"name":"models/gemini-2.5-flash-lite","supportedGenerationMethods":["generateContent"]},
          {"name":"models/text-embedding-004","supportedGenerationMethods":["embedContent"]},
          {"name":"models/gemini-2.5-flash-preview-tts","supportedGenerationMethods":["generateContent"]}
        ]}"""
        val ids = GeminiParser.parseModelList(body).map { it.id }
        assertEquals(listOf("gemini-2.5-flash", "gemini-2.5-flash-lite", "gemini-2.5-pro"), ids)
    }
}
