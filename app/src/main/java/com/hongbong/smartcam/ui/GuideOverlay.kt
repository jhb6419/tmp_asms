package com.hongbong.smartcam.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.hongbong.smartcam.ai.SceneAdvice
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private val BONES = listOf(
    "head" to "neck",
    "neck" to "l_shoulder", "neck" to "r_shoulder",
    "l_shoulder" to "l_elbow", "l_elbow" to "l_wrist",
    "r_shoulder" to "r_elbow", "r_elbow" to "r_wrist",
    "l_shoulder" to "l_hip", "r_shoulder" to "r_hip", "l_hip" to "r_hip",
    "l_hip" to "l_knee", "l_knee" to "l_ankle",
    "r_hip" to "r_knee", "r_knee" to "r_ankle"
)

/**
 * 화면 위에 그리는 촬영 가이드
 *  - 흰 점선: 분석 당시 피사체 위치
 *  - 노란 테두리: 피사체를 옮길 추천 위치
 *  - 화살표: 이동 방향
 *  - 노란 선 인형: 추천 포즈 (사람일 때)
 */
@Composable
fun GuideOverlay(advice: SceneAdvice, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    Canvas(modifier) {
        val subject = advice.subjectBox.toRect(size)
        val target = advice.targetBox.toRect(size)

        // 1) 현재 피사체 (흰 점선)
        subject?.let {
            drawRect(
                Color(0x99FFFFFF), it.topLeft, it.size,
                style = Stroke(2.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f)))
            )
        }

        // 2) 추천 위치 (노란 반투명 + 코너 브래킷)
        target?.let {
            drawRect(Accent.copy(alpha = 0.12f), it.topLeft, it.size)
            drawCorners(it, Accent)
            val label = measurer.measure(
                "여기에 ${advice.subjectName.ifBlank { "피사체" }}",
                TextStyle(color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            )
            val pad = 6f
            val ly = (it.top - label.size.height - pad * 2).coerceAtLeast(0f)
            drawRect(Accent, Offset(it.left, ly), Size(label.size.width + pad * 2, label.size.height + pad * 2))
            drawText(label, topLeft = Offset(it.left + pad, ly + pad))
        }

        // 3) 이동 화살표 (차이가 클 때만)
        if (subject != null && target != null) {
            val from = subject.center; val to = target.center
            if (hypot(to.x - from.x, to.y - from.y) > size.minDimension * 0.06f) {
                drawArrow(from, to, Color.White)
            }
        }

        // 4) 추천 포즈 (선 인형)
        val pts = advice.pose.associate { p ->
            p.name to Offset(p.point[1] / 1000f * size.width, p.point[0] / 1000f * size.height)
        }
        if (pts.isNotEmpty()) {
            val poseColor = Accent.copy(alpha = 0.85f)
            BONES.forEach { (a, b) ->
                val pa = pts[a]; val pb = pts[b]
                if (pa != null && pb != null) drawLine(poseColor, pa, pb, 7f, StrokeCap.Round)
            }
            pts["head"]?.let { h ->
                val r = pts["neck"]?.let { n -> hypot(h.x - n.x, h.y - n.y) * 0.75f } ?: 28f
                drawCircle(poseColor, r.coerceIn(14f, 90f), h, style = Stroke(7f))
            }
            pts.values.forEach { drawCircle(Color.White, 5f, it) }
        }
    }
}

private fun List<Int>.toRect(canvas: Size): Rect? {
    if (this.size != 4) return null
    val (ymin, xmin, ymax, xmax) = this
    return Rect(xmin / 1000f * canvas.width, ymin / 1000f * canvas.height,
        xmax / 1000f * canvas.width, ymax / 1000f * canvas.height)
}

private fun DrawScope.drawCorners(r: Rect, color: Color) {
    val len = minOf(r.width, r.height) * 0.22f
    val w = 8f
    listOf(
        r.topLeft to Offset(1f, 1f), r.topRight to Offset(-1f, 1f),
        r.bottomLeft to Offset(1f, -1f), r.bottomRight to Offset(-1f, -1f)
    ).forEach { (p, d) ->
        drawLine(color, p, Offset(p.x + len * d.x, p.y), w, StrokeCap.Round)
        drawLine(color, p, Offset(p.x, p.y + len * d.y), w, StrokeCap.Round)
    }
}

private fun DrawScope.drawArrow(from: Offset, to: Offset, color: Color) {
    drawLine(color, from, to, 5f, StrokeCap.Round,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(20f, 12f)))
    val angle = atan2(to.y - from.y, to.x - from.x)
    val head = 34f
    listOf(angle + 2.6f, angle - 2.6f).forEach { a ->
        drawLine(color, to, Offset(to.x + head * cos(a), to.y + head * sin(a)), 6f, StrokeCap.Round)
    }
}
