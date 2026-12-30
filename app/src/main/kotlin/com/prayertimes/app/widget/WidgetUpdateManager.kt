package com.prayertimes.app.widget

import android.content.Context
import androidx.glance.appwidget.updateAll

object WidgetUpdateManager {
    suspend fun updateAll(context: Context) {
        val appContext = context.applicationContext
        runCatching { FullDailyCardWidget().updateAll(appContext) }
    }
}
