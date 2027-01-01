package com.mammadali.burnguard

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import java.time.DayOfWeek
import java.time.LocalDateTime
import kotlin.math.roundToInt

// sunday evening, once
fun summaryIsDue(now: LocalDateTime, lastDay: String?) =
    now.dayOfWeek == DayOfWeek.SUNDAY && now.hour >= 18 && lastDay != now.toLocalDate().toString()

// the app that gave off the most light, after what we saved
fun hardestApp(week: List<Day>): String? = week.flatMap { it.entries }
    .groupBy({ it.key }, { it.value.seconds - it.value.saved })
    .maxByOrNull { it.value.sum() }?.key

object Notices {
    fun allowed(context: Context) = Build.VERSION.SDK_INT < 33 ||
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun weekly(context: Context, prefs: Prefs, now: LocalDateTime = LocalDateTime.now()) {
        if (!prefs.weeklySummary || !allowed(context) || !summaryIsDue(now, prefs.summaryDay)) return
        prefs.summaryDay = now.toLocalDate().toString()
        val week = Stats.week(context).map { it.second }
        val all = week.fold(Saved()) { sum, day -> sum + day.total() }
        if (all.seconds < 600f) return
        val name = hardestApp(week)?.let { appName(context, it) }
        show(
            context, 1, context.getString(R.string.summary_title, all.percent.roundToInt()),
            if (name == null) "" else context.getString(R.string.summary_body, name),
        )
    }

    fun update(context: Context, prefs: Prefs) {
        val update = Updater.available ?: return
        if (!allowed(context) || prefs.toldVersion == update.version) return
        prefs.toldVersion = update.version
        show(context, 2, context.getString(R.string.update_ready, update.version), context.getString(R.string.update_tap))
    }

    private fun appName(context: Context, id: String) = try {
        context.packageManager.run { getApplicationLabel(getApplicationInfo(id, 0)).toString() }
    } catch (e: PackageManager.NameNotFoundException) {
        null
    }

    private fun show(context: Context, id: Int, title: String, text: String) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel("quiet", context.getString(R.string.channel), NotificationManager.IMPORTANCE_LOW),
        )
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        manager.notify(
            id,
            Notification.Builder(context, "quiet")
                .setSmallIcon(R.drawable.ic_guard)
                .setColor(0xFFFFC61A.toInt())
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build(),
        )
    }
}
