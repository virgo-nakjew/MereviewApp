package net.prototux.aare.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import net.prototux.aare.ui.MainActivity
import java.text.DateFormat
import java.util.Date
import java.util.TimeZone

class ServiceReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val dueDate = ServiceReminderScheduler.dueDate(intent)
        val stage = ServiceReminderScheduler.stage(intent)
        val savedDate = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
            .getLong("service_due_date", 0L)
        // Ignore alarms left over from a date that the user has since changed or cleared.
        if (dueDate <= 0L || savedDate != dueDate) return

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channelId = "service_reminders"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(channelId, "การแจ้งเตือนบำรุงรักษารถ", NotificationManager.IMPORTANCE_DEFAULT)
                    .apply { description = "แจ้งเตือนวันบำรุงรักษารถตามวันที่กำหนด" },
            )
        }

        val date = DateFormat.getDateInstance(DateFormat.MEDIUM).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date(dueDate))
        val isDue = stage == ServiceReminderScheduler.STAGE_DUE
        val title = if (isDue) "ถึงกำหนดบำรุงรักษารถแล้ว" else "ใกล้ถึงกำหนดบำรุงรักษารถ"
        val message = if (isDue) "ถึงกำหนดบำรุงรักษาแล้ว · $date" else "อีก 7 วันจะถึงกำหนดบำรุงรักษา · $date"
        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: Intent(context, MainActivity::class.java)
        val contentIntent = PendingIntent.getActivity(
            context, 7001, launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = Notification.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_menu_info_details)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(Notification.BigTextStyle().bigText(message))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_REMINDER)
            .build()
        runCatching { manager.notify(7002, notification) }
    }
}
