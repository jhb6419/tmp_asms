package com.hongbong.smartcam.edit

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 밝기·대비·채도·색온도 (-1 ~ 1) */
data class ColorParams(
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val warmth: Float = 0f
)

object ColorAdjust {

    /** 4x5 컬러 매트릭스 값 (미리보기와 저장에서 동일하게 사용) */
    fun matrix(p: ColorParams): FloatArray {
        val m = ColorMatrix()

        // 채도
        m.setSaturation(1f + p.saturation)

        // 대비 (128 기준 확대/축소)
        val c = 1f + p.contrast * 0.5f
        val t = (1f - c) * 128f
        m.postConcat(ColorMatrix(floatArrayOf(
            c, 0f, 0f, 0f, t,
            0f, c, 0f, 0f, t,
            0f, 0f, c, 0f, t,
            0f, 0f, 0f, 1f, 0f
        )))

        // 밝기 + 색온도
        val b = p.brightness * 60f
        val w = p.warmth * 25f
        m.postConcat(ColorMatrix(floatArrayOf(
            1f, 0f, 0f, 0f, b + w,
            0f, 1f, 0f, 0f, b + w * 0.3f,
            0f, 0f, 1f, 0f, b - w,
            0f, 0f, 0f, 1f, 0f
        )))
        return m.array
    }

    suspend fun render(src: Bitmap, p: ColorParams): Bitmap = withContext(Dispatchers.Default) {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(matrix(p))
        }
        Canvas(out).drawBitmap(src, 0f, 0f, paint)
        out
    }

    /** 갤러리 Pictures/SmartCam 에 저장 */
    suspend fun saveToGallery(context: Context, bitmap: Bitmap): Uri? = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "SmartCam_${System.currentTimeMillis()}.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/SmartCam")
            put(MediaStore.Images.Media.DATE_TAKEN, System.currentTimeMillis())
            put(MediaStore.Images.Media.IS_PENDING, 1)   // 다 쓰기 전엔 갤러리에 안 보이게
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext null
        val ok = try {
            resolver.openOutputStream(uri)?.use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) } == true
        } catch (e: Exception) {
            false
        }
        if (ok) {
            resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
        } else {
            resolver.delete(uri, null, null)   // 깨진 빈 파일 남기지 않기
        }
        if (ok) uri else null
    }
}
