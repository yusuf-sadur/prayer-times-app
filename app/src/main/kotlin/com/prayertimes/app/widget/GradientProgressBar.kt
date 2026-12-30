package com.prayertimes.app.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader

/**
 * Generates a tiny, rounded Emerald-to-Gold gradient progress bar bitmap once
 * per widget update (only on prayer transitions / midnight) so the Glance
 * widgets match the Home screen's exact linear progress style with zero overhead.
 */
object GradientProgressBar {
    fun render(
        progress: Float,
        trackColor: Int,
        emeraldDeep: Int = 0xFF0F7659.toInt(),
        emerald: Int = 0xFF34D399.toInt(),
        gold: Int = 0xFFE6C280.toInt(),
        widthPx: Int = 420,
        heightPx: Int = 14,
    ): Bitmap {
        val clamped = progress.coerceIn(0f, 1f)
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val radius = heightPx / 2f

        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = trackColor }
        canvas.drawRoundRect(RectF(0f, 0f, widthPx.toFloat(), heightPx.toFloat()), radius, radius, trackPaint)

        val fillWidth = (widthPx * clamped).coerceAtLeast(if (clamped > 0f) heightPx.toFloat() else 0f)
        if (fillWidth > 0f) {
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, fillWidth, 0f,
                    intArrayOf(emeraldDeep, emerald, gold),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRoundRect(RectF(0f, 0f, fillWidth, heightPx.toFloat()), radius, radius, fillPaint)
        }
        return bitmap
    }
}
