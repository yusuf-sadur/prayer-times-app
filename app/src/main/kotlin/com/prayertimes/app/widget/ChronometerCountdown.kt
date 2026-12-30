package com.prayertimes.app.widget

import android.content.Context
import android.os.SystemClock
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.annotation.ColorInt
import com.prayertimes.app.R
import java.time.Instant

/**
 * Inflates a native Android <Chronometer> countdown view wrapped in RemoteViews.
 * Launcher renders the second-by-second countdown natively with zero app wakeups
 * and zero battery drain.
 */
object ChronometerCountdown {

    fun build(
        context: Context,
        targetInstant: Instant,
        @ColorInt textColor: Int,
        textSizeSp: Float,
        isLarge: Boolean = false,
    ): RemoteViews {
        val layoutId = if (isLarge) R.layout.widget_chronometer_large else R.layout.widget_chronometer
        val remainingMs = (targetInstant.toEpochMilli() - System.currentTimeMillis()).coerceAtLeast(0L)
        val baseElapsedMs = SystemClock.elapsedRealtime() + remainingMs

        return RemoteViews(context.packageName, layoutId).apply {
            setChronometer(R.id.widget_chronometer_view, baseElapsedMs, "%s", true)
            setChronometerCountDown(R.id.widget_chronometer_view, true)
            setTextColor(R.id.widget_chronometer_view, textColor)
            setTextViewTextSize(R.id.widget_chronometer_view, TypedValue.COMPLEX_UNIT_SP, textSizeSp)
        }
    }
}
