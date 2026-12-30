package com.prayertimes.wear.complication

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.MonochromaticImage
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import com.prayertimes.core.engine.PrayerTimeCalculator
import com.prayertimes.wear.R
import com.prayertimes.wear.data.WearLocalStore
import com.prayertimes.wear.ui.WearMainActivity
import java.time.Instant

class PrayerComplicationService : SuspendingComplicationDataSourceService() {

    private fun tapIntent(): PendingIntent = PendingIntent.getActivity(
        this,
        101,
        Intent(this, WearMainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LAUNCHER)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun complicationIcon(): MonochromaticImage =
        MonochromaticImage.Builder(
            Icon.createWithResource(this, R.drawable.ic_complication_prayer),
        ).build()

    /**
     * Strips AM/PM on SHORT_TEXT so the prayer name and exact time both fit
     * cleanly inside Pixel Watch's tight curved corner slot budget.
     */
    private fun compactShortTime(fullFormatted: String, use24Hour: Boolean): String =
        if (use24Hour) {
            fullFormatted
        } else {
            fullFormatted
                .replace(" AM", "")
                .replace(" PM", "")
                .replace(" am", "")
                .replace(" pm", "")
        }

    override fun getPreviewData(type: ComplicationType): ComplicationData? {
        val icon = complicationIcon()
        return when (type) {
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(
                text = PlainComplicationText.Builder("4:58").build(),
                contentDescription = PlainComplicationText.Builder("Next prayer Fajr at 4:58 AM").build(),
            )
                .setTitle(PlainComplicationText.Builder("Fajr").build())
                .setMonochromaticImage(icon)
                .build()

            ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(
                text = PlainComplicationText.Builder("Fajr · 4:58 AM").build(),
                contentDescription = PlainComplicationText.Builder("Next prayer Fajr at 4:58 AM").build(),
            )
                .setTitle(PlainComplicationText.Builder("Colombo").build())
                .setMonochromaticImage(icon)
                .build()

            else -> null
        }
    }

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        val store = WearLocalStore(applicationContext)
        val state = store.current()
        val now = Instant.now()
        val window = state.computeWindow(now) ?: return getPreviewData(request.complicationType)

        val nextTimeStr = PrayerTimeCalculator.formatInstant(
            window.nextPrayerTime,
            state.city.zoneId,
            state.use24Hour,
        )
        val shortTimeStr = compactShortTime(nextTimeStr, state.use24Hour)
        val fullName = window.nextPrayer.displayName
        val icon = complicationIcon()
        val cd = PlainComplicationText.Builder(
            "Next prayer $fullName at $nextTimeStr in ${state.city.displayName}",
        ).build()

        return when (request.complicationType) {
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(
                text = PlainComplicationText.Builder(shortTimeStr).build(),
                contentDescription = cd,
            )
                .setTitle(PlainComplicationText.Builder(fullName).build())
                .setMonochromaticImage(icon)
                .setTapAction(tapIntent())
                .build()

            ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(
                text = PlainComplicationText.Builder("$fullName · $nextTimeStr").build(),
                contentDescription = cd,
            )
                .setTitle(PlainComplicationText.Builder(state.city.displayName).build())
                .setMonochromaticImage(icon)
                .setTapAction(tapIntent())
                .build()

            else -> null
        }
    }
}
