package com.mammadali.burnguard

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import kotlin.math.roundToInt

class GuardWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = draw(context)

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action != TOGGLE) return
        val prefs = Prefs(context)
        prefs.on = !prefs.on
        draw(context)
    }

    companion object {
        private const val TOGGLE = "com.mammadali.burnguard.TOGGLE"

        fun draw(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val me = ComponentName(context, GuardWidget::class.java)
            if (manager.getAppWidgetIds(me).isEmpty()) return

            val running = GuardState.running
            val on = running && Prefs(context).on
            val today = Stats.week(context).last().second.total().percent.roundToInt()
            val open = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
            )
            val toggle = PendingIntent.getBroadcast(
                context, 0, Intent(context, GuardWidget::class.java).setAction(TOGGLE), PendingIntent.FLAG_IMMUTABLE,
            )
            val views = RemoteViews(context.packageName, R.layout.widget).apply {
                setTextViewText(R.id.percent, "$today%")
                setTextViewText(
                    R.id.button,
                    context.getString(if (!running) R.string.widget_setup else if (on) R.string.widget_on else R.string.off),
                )
                setInt(R.id.button, "setBackgroundResource", if (on) R.drawable.widget_on else R.drawable.widget_off)
                setTextColor(R.id.button, if (on) 0xFF000000.toInt() else 0xFFF5F6FA.toInt())
                setOnClickPendingIntent(R.id.widget, open)
                setOnClickPendingIntent(R.id.button, if (running) toggle else open)
            }
            manager.updateAppWidget(me, views)
        }
    }
}
