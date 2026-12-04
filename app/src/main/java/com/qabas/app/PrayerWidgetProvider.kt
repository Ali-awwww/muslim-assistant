package com.qabas.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.RemoteViews
import java.util.Calendar

/**
 * ودجت مواقيت الصلاة للشاشة الرئيسية — البند 216 (v1.4.2).
 *
 * مجاني دائماً وبلا أي سحابة: يقرأ المواقيت من المصدر المحلي نفسه الذي
 * يستخدمه التطبيق ([PrayerCalculationHelper.calculatePrayerTimesForUser])،
 * ويعرض الصلاة الحالية والقادمة مع العدّ التنازلي حتى موعدها.
 *
 * آلية التحديث (صادقة، بلا ادّعاء لحظية):
 * - منبّه حدودي لمرة واحدة عند موعد الصلاة القادمة (setAndAllowWhileIdle):
 *   يبدّل «الحالية/القادمة» عند كل صلاة ويعيد جدولة نفسه.
 * - منبّه تكراري غير دقيق كل 60 ثانية (setInexactRepeating) يحدّث نصّ
 *   العدّ التنازلي. النظام قد يجمّع التحديثات (Doze) فيتأخر النص دقيقة
 *   أو دقيقتين — موعد الصلاة نفسه دقيق دائماً، والعدّ التنازلي تقديري.
 * - لا يوجد تحديث دوري من النظام (updatePeriodMillis=0 في
 *   prayer_widget_info.xml) — لا استيقاظ كل 30 دقيقة بلا فائدة.
 * - بعد إعادة التشغيل يجدول الودجت نفسه من جديد (BOOT_COMPLETED).
 * - عند إزالة آخر ودجت (onDisabled) تُلغى المنبّهات فلا يبقى أي استيقاظ.
 */
class PrayerWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        refreshAll(context)
        scheduleRefreshes(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_WIDGET_TICK -> refreshAll(context)
            ACTION_WIDGET_BOUNDARY -> {
                refreshAll(context)
                scheduleRefreshes(context)
            }
            Intent.ACTION_BOOT_COMPLETED -> {
                refreshAll(context)
                scheduleRefreshes(context)
            }
            else -> super.onReceive(context, intent)
        }
    }

    override fun onDisabled(context: Context) {
        cancelRefreshes(context)
    }

    companion object {
        private const val TAG = "PrayerWidget"
        const val ACTION_WIDGET_TICK = "com.qabas.app.ACTION_PRAYER_WIDGET_TICK"
        const val ACTION_WIDGET_BOUNDARY = "com.qabas.app.ACTION_PRAYER_WIDGET_BOUNDARY"
        private const val REQUEST_TICK = 9101
        private const val REQUEST_BOUNDARY = 9102
        private const val REQUEST_OPEN_APP = 9103
        private const val TICK_INTERVAL_MS = 60_000L

        /** يحدّث كل نسخ الودجت الموضوعة؛ لا يفعل شيئاً إن لم تكن هناك نسخة. */
        fun refreshAll(context: Context) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(
                    ComponentName(context, PrayerWidgetProvider::class.java),
                )
                if (ids.isEmpty()) return
                val views = viewsFor(context)
                ids.forEach { manager.updateAppWidget(it, views) }
            }.onFailure { Log.w(TAG, "widget refresh failed", it) }
        }

        /** يجدول المنبّه الحدودي (عند الصلاة القادمة) + منبّه الدقيقة. */
        fun scheduleRefreshes(context: Context) {
            runCatching {
                val alarmManager =
                    context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
                val city = PrayerCalculationHelper.getSavedCity(context)
                val times = PrayerCalculationHelper.calculatePrayerTimesForUser(
                    context, Calendar.getInstance(), city,
                )
                val boundaryAt = System.currentTimeMillis() + times.millisUntilNextPrayer + 1_000L
                boundaryPendingIntent(context)?.let { boundary ->
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP, boundaryAt, boundary,
                    )
                } ?: Log.w(TAG, "widget schedule failed: boundary PendingIntent is null")
                val firstTick = System.currentTimeMillis() / TICK_INTERVAL_MS * TICK_INTERVAL_MS + TICK_INTERVAL_MS
                tickPendingIntent(context)?.let { tick ->
                    alarmManager.setInexactRepeating(
                        AlarmManager.RTC, firstTick, TICK_INTERVAL_MS, tick,
                    )
                } ?: Log.w(TAG, "widget schedule failed: tick PendingIntent is null")
            }.onFailure { Log.w(TAG, "widget schedule failed", it) }
        }

        /** يلغي المنبّهين (عند إزالة آخر ودجت). */
        fun cancelRefreshes(context: Context) {
            runCatching {
                val alarmManager =
                    context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
                alarmManager.cancel(tickPendingIntent(context, noCreate = true) ?: return)
                alarmManager.cancel(boundaryPendingIntent(context, noCreate = true) ?: return)
            }.onFailure { Log.w(TAG, "widget cancel failed", it) }
        }

        private fun viewsFor(context: Context): RemoteViews {
            val city = PrayerCalculationHelper.getSavedCity(context)
            val times = PrayerCalculationHelper.calculatePrayerTimesForUser(
                context, Calendar.getInstance(), city,
            )
            return RemoteViews(context.packageName, R.layout.prayer_widget).apply {
                setTextViewText(R.id.prayer_widget_city, city.nameAr)
                setTextViewText(
                    R.id.prayer_widget_current,
                    "الحالية: ${times.currentPrayerName}",
                )
                setTextViewText(
                    R.id.prayer_widget_next,
                    "القادمة: ${times.nextPrayerName} ${times.nextPrayerTimeFormatted}",
                )
                setTextViewText(
                    R.id.prayer_widget_countdown,
                    PrayerCalculationHelper.formatCountdown(times.millisUntilNextPrayer),
                )
                setOnClickPendingIntent(R.id.prayer_widget_root, openAppPendingIntent(context))
            }
        }

        private fun tickPendingIntent(context: Context, noCreate: Boolean = false): PendingIntent? {
            val flags = (if (noCreate) PendingIntent.FLAG_NO_CREATE else PendingIntent.FLAG_UPDATE_CURRENT) or
                PendingIntent.FLAG_IMMUTABLE
            return PendingIntent.getBroadcast(
                context, REQUEST_TICK,
                Intent(context, PrayerWidgetProvider::class.java).setAction(ACTION_WIDGET_TICK),
                flags,
            )
        }

        private fun boundaryPendingIntent(context: Context, noCreate: Boolean = false): PendingIntent? {
            val flags = (if (noCreate) PendingIntent.FLAG_NO_CREATE else PendingIntent.FLAG_UPDATE_CURRENT) or
                PendingIntent.FLAG_IMMUTABLE
            return PendingIntent.getBroadcast(
                context, REQUEST_BOUNDARY,
                Intent(context, PrayerWidgetProvider::class.java).setAction(ACTION_WIDGET_BOUNDARY),
                flags,
            )
        }

        private fun openAppPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            return PendingIntent.getActivity(
                context, REQUEST_OPEN_APP, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }
}
