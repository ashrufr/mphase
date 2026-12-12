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
 *  - at local midnight (00:00), scheduled by [MidnightRefreshScheduler],
 *  - when the widget is added/enabled/resized,
 *  - when the system clock or timezone changes,
 *  - after device boot.
 *
 * Tapping the widget opens [MoonWidgetConfigActivity] instead of refreshing.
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
        if (appWidgetIds.isNotEmpty()) MidnightRefreshScheduler.scheduleNext(context)
    }

    override fun onEnabled(context: Context) {
        MidnightRefreshScheduler.scheduleNext(context)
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
        // No widgets remain; cancel scheduling and release cached rendered bitmap.
        MidnightRefreshScheduler.cancel(context)
        MoonWidgetRenderer.clearCache()
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        super.onReceive(context, intent)

        when (action) {
            MidnightRefreshScheduler.ACTION_MIDNIGHT_REFRESH -> {
                // Re-render at midnight even when the phase name has not changed.
                MoonWidgetRenderer.clearCache()
                refreshAll(context)
                if (hasWidgets(context)) MidnightRefreshScheduler.scheduleNext(context)
            }
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_BOOT_COMPLETED,
            -> {
                refreshAll(context)
                if (hasWidgets(context)) MidnightRefreshScheduler.scheduleNext(context)
            }
        }
    }

    private fun refreshAll(context: Context) {
        val appWidgetManager = AppWidgetManager.getInstance(context)
        val componentName = ComponentName(context, MoonWidgetProvider::class.java)
        val ids = appWidgetManager.getAppWidgetIds(componentName)
        if (ids.isNotEmpty()) {
            // Render directly so callers control when the midnight schedule is advanced.
            for (appWidgetId in ids) {
                MoonWidgetRenderer.update(context, appWidgetManager, appWidgetId)
            }
        }
    }

    private fun hasWidgets(context: Context): Boolean {
        val appWidgetManager = AppWidgetManager.getInstance(context)
        val componentName = ComponentName(context, MoonWidgetProvider::class.java)
        return appWidgetManager.getAppWidgetIds(componentName).isNotEmpty()
    }
}
