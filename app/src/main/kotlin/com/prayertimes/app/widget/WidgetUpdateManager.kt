package com.prayertimes.app.widget

import android.content.Context
import androidx.glance.appwidget.updateAll

object WidgetUpdateManager {
    suspend fun updateAll(context: Context) {
        val appContext = context.applicationContext
        runCatching { FullDailyCardWidget().updateAll(appContext) }
        runCatching { NextPrayerPillWidget().updateAll(appContext) }
        runCatching { AllInOneStripWidget().updateAll(appContext) }
        runCatching { MinimalCountdownWidget().updateAll(appContext) }
    }
}
