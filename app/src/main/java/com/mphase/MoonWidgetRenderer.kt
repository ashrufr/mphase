package com.mphase

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.widget.RemoteViews
import java.time.Instant

/**
 * Builds and pushes the [RemoteViews] for one moon widget instance.
 *
 * Battery-minimal:
 *  - no background work / no wakelocks / no network / no polling loop; the
 *    widget only re-renders when Android calls it (long `updatePeriodMillis`,
 *    time/timezone change, boot, tap, resize, settings change);
 *  - **rendered-image cache**: the expensive bitmap pipeline (resource decode +
 *    full pixel scan + allocation) is skipped when nothing relevant changed —
 *    same moon phase + same image/dark-side settings reuses the cached bitmap;
 *  - `RemoteViews` is still (re)sent so the widget always reflects current
 *    state; only the pixel work is skipped.
 */
object MoonWidgetRenderer {

    @Volatile private var cacheKey: String? = null
    @Volatile private var cachedBitmap: Bitmap? = null

    fun update(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int) {
        val views = buildViews(context, appWidgetId)
        appWidgetManager.updateAppWidget(appWidgetId, views)
    }

    fun buildViews(context: Context, appWidgetId: Int): RemoteViews {
        val state = MoonPhaseCalculator.current(Instant.now())
        val phase = state.phase
        val settings = MoonWidgetPrefs.load(context)

        val views = RemoteViews(context.packageName, R.layout.widget_moon)

        val image = renderedImage(context, phase, settings)
        if (image != null) {
            views.setImageViewBitmap(R.id.moon_image, image)
        } else {
            views.setImageViewResource(R.id.moon_image, phase.imageRes)
        }

        views.setTextViewText(R.id.moon_phase_label, context.getString(phase.labelRes))

        // Tap to open the widget configuration screen.
        val configIntent = Intent(context, MoonWidgetConfigActivity::class.java).apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            appWidgetId,
            configIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        views.setOnClickPendingIntent(R.id.moon_root, pendingIntent)

        return views
    }

    /**
     * Returns the processed moon bitmap for [phase] + [settings], reusing the
     * cached bitmap when the relevant inputs are unchanged. Cheap no-op renders
     * (same phase, image selection, orientation, glow, black cutoff, and
     * dark-side settings) cost nothing.
     */
    private fun renderedImage(context: Context, phase: MoonPhase, settings: MoonWidgetSettings): Bitmap? {
        val key = "${phase.name}|${settings.darkColor}|${settings.darkAlpha}|${settings.blackThreshold}|${settings.glowStrength}|${settings.hemisphere}|${settings.deathStar}"

        val cached = cachedBitmap
        if (key == cacheKey && cached != null && !cached.isRecycled) {
            return cached
        }

        // Load the real moon phase image + its dark-side mask, then produce a
        // background-blending bitmap: pure black removed AND shadowed (dark)
        // moon recolored + re-alphased per user settings.
        val options = BitmapFactory.Options().apply { inScaled = false }
        val sourceImageRes = if (settings.deathStar) R.drawable.moon_death_star else phase.imageRes
        val source = BitmapFactory.decodeResource(context.resources, sourceImageRes, options)
        // The real Death Star source is aligned to the same 256px disc as the
        // moon assets, so the current phase's masks shade it exactly like the
        // moon: dark-side transparency/color, lit-side glow, and terminator.
        val darkMask = BitmapFactory.decodeResource(context.resources, phase.darkMaskRes, options)
        val litMask = BitmapFactory.decodeResource(context.resources, phase.litMaskRes, options)

        if (source == null) {
            darkMask?.recycle()
            litMask?.recycle()
            return null
        }

        var processed = MoonImageProcessor.process(
            source = source,
            darkMask = darkMask,
            darkColor = settings.darkColor,
            darkAlpha = settings.darkAlpha,
            blackThreshold = settings.blackThreshold,
            litMask = litMask,
            glowStrength = settings.glowStrength,
        )
        source.recycle()
        darkMask?.recycle()
        litMask?.recycle()

        // The southern-hemisphere sky view is rotated 180° relative to the
        // north: the waxing/waning lit side swaps and surface features invert.
        if (settings.hemisphere == Hemisphere.SOUTH) {
            val matrix = Matrix().apply { postRotate(180f) }
            val rotated = Bitmap.createBitmap(processed, 0, 0, processed.width, processed.height, matrix, true)
            if (rotated != processed) processed.recycle()
            processed = rotated
        }

        cacheKey = key
        cachedBitmap = processed
        return processed
    }

    /** Drop any cached rendered bitmap (e.g. low-memory). Safe to call anytime. */
    fun clearCache() {
        cachedBitmap?.let { if (!it.isRecycled) it.recycle() }
        cachedBitmap = null
        cacheKey = null
    }
}
