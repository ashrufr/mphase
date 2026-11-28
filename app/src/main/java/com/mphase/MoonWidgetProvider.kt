package com.mphase

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent

/**
 * Home-screen app widget showing the current moon phase as a transparent image.
 *
 * Updates:
 *  - periodically via `updatePeriodMillis` in `@xml/moon_widget_info`,
 *  - when the widget is added/enabled/resized,
 *  - when the system clock or timezone changes,
 *  - after device boot,
 *  - when the user taps the widget ([ACTION_REFRESH]).
 */
class MoonWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        for (appWidgetId in appWidgetIds) {
            MoonWidgetRenderer.update(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: android.os.Bundle?,
    ) {
        MoonWidgetRenderer.update(context, appWidgetManager, appWidgetId)
    }

    override fun onDisabled(context: Context) {
        // No widgets remain; release cached rendered bitmap.
        MoonWidgetRenderer.clearCache()
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_BOOT_COMPLETED,
            ACTION_REFRESH,
            -> refreshAll(context)
        }
    }

    private fun refreshAll(context: Context) {
        val appWidgetManager = AppWidgetManager.getInstance(context)
        val componentName = ComponentName(context, MoonWidgetProvider::class.java)
        val ids = appWidgetManager.getAppWidgetIds(componentName)
        if (ids.isNotEmpty()) onUpdate(context, appWidgetManager, ids)
    }

    companion object {
        const val ACTION_REFRESH = "com.mphase.action.REFRESH"
    }
}
