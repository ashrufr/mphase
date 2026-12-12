package com.mphase

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Schedules a refresh at 00:00 local time.
 *
 * A one-shot alarm is re-scheduled after every midnight firing. Exact delivery
 * is requested when Android permits it; otherwise Android still receives the
 * intended midnight time but may delay delivery (for example in Doze/idle).
 */
object MidnightRefreshScheduler {

    const val ACTION_MIDNIGHT_REFRESH = "com.mphase.action.MIDNIGHT_REFRESH"

    private const val REQUEST_CODE_MIDNIGHT_REFRESH = 1001

    /** Schedule the next local midnight, replacing any previously scheduled refresh. */
    fun scheduleNext(context: Context) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(AlarmManager::class.java)
        val triggerAtMillis = nextMidnightMillis(
            nowMillis = System.currentTimeMillis(),
            zoneId = ZoneId.systemDefault(),
        )
        val pendingIntent = refreshPendingIntent(
            context = appContext,
            flags = PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val canScheduleExactAlarm =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

        if (canScheduleExactAlarm) {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent,
            )
        } else {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent,
            )
        }
    }

    /** Cancel a previously scheduled midnight refresh, if one exists. */
    fun cancel(context: Context) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(AlarmManager::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            appContext,
            REQUEST_CODE_MIDNIGHT_REFRESH,
            refreshIntent(appContext),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        ) ?: return

        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    /**
     * Return the epoch-millis time of the first local 00:00 strictly after
     * [nowMillis]. [zoneId] controls which midnight is meant; it is injected
     * for tests.
     */
    fun nextMidnightMillis(nowMillis: Long, zoneId: ZoneId): Long {
        val now = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
        val today: LocalDate = now.toLocalDate()
        val todayStartMillis = today.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val nextDate = if (todayStartMillis > nowMillis) today else today.plusDays(1)
        return nextDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
    }

    private fun refreshPendingIntent(context: Context, flags: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_MIDNIGHT_REFRESH,
            refreshIntent(context),
            flags or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun refreshIntent(context: Context): Intent =
        Intent(context, MoonWidgetProvider::class.java).setAction(ACTION_MIDNIGHT_REFRESH)
}
