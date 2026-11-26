package com.hongbong.smartcam.ai

import kotlinx.serialization.json.*

/** Gemini responseSchema (OpenAPI 부분집합). 응답 JSON 구조를 강제해 파싱 실패를 줄인다. */
internal object Schemas {

    private fun JsonObjectBuilder.str(name: String, vararg enum: String) = putJsonObject(name) {
        put("type", "STRING")
        if (enum.isNotEmpty()) putJsonArray("enum") { enum.forEach { add(it) } }
    }

    private fun JsonObjectBuilder.num(name: String) = putJsonObject(name) { put("type", "NUMBER") }

    private fun JsonObjectBuilder.intArray(name: String) = putJsonObject(name) {
        put("type", "ARRAY")
        putJsonObject("items") { put("type", "INTEGER") }
    }

    private fun JsonObjectBuilder.order(vararg keys: String) =
        putJsonArray("propertyOrdering") { keys.forEach { add(it) } }

    fun scene(): JsonObject = buildJsonObject {
        put("type", "OBJECT")
        putJsonObject("properties") {
            str("scene", "PORTRAIT", "FOOD", "LANDSCAPE", "NIGHT", "BACKLIT", "MACRO", "DOCUMENT", "GENERAL")
            str("sceneLabel")
            num("exposureEv")
            str("whiteBalance", "AUTO", "DAYLIGHT", "CLOUDY", "SHADE", "INCANDESCENT", "FLUORESCENT")
            str("flash", "AUTO", "ON", "OFF")
            num("zoomSuggestion")
            putJsonObject("tips") {
                put("type", "ARRAY")
                putJsonObject("items") { put("type", "STRING") }
            }
            str("reason")
            str("subjectName")
            intArray("subjectBox")
            intArray("targetBox")
            putJsonObject("pose") {
                put("type", "ARRAY")
                putJsonObject("items") {
                    put("type", "OBJECT")
                    putJsonObject("properties") {
                        str("name")
                        intArray("point")
                    }
                    putJsonArray("required") { add("name"); add("point") }
                }
            }
            str("poseTip")
        }
        putJsonArray("required") {
            listOf("scene", "sceneLabel", "exposureEv", "whiteBalance", "flash", "tips").forEach { add(it) }
        }
        order(
            "scene", "sceneLabel", "exposureEv", "whiteBalance", "flash", "zoomSuggestion", "tips", "reason",
            "subjectName", "subjectBox", "targetBox", "pose", "poseTip"
        )
    }

    fun color(): JsonObject = buildJsonObject {
        put("type", "OBJECT")
        putJsonObject("properties") {
            num("brightness"); num("contrast"); num("saturation"); num("warmth")
            str("style"); str("summary")
        }
        putJsonArray("required") {
            listOf("brightness", "contrast", "saturation", "warmth").forEach { add(it) }
        }
        order("brightness", "contrast", "saturation", "warmth", "style", "summary")
    }
}
