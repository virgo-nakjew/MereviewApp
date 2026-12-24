package net.prototux.aare.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/** Schedules non-exact maintenance reminders; no special exact-alarm permission is required. */
object ServiceReminderScheduler {
    private const val ACTION_REMINDER = "com.virgonakj.mereview.action.SERVICE_REMINDER"
    private const val EXTRA_DUE_DATE = "due_date"
    private const val EXTRA_STAGE = "stage"
    private const val PRE_DUE = 1
    private const val DUE = 2

    fun schedule(context: Context, dueDateUtc: Long) {
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        cancel(context)
        if (dueDateUtc <= 0L) return

        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = dueDateUtc
        }
        val year = utc.get(Calendar.YEAR)
        val month = utc.get(Calendar.MONTH)
        val day = utc.get(Calendar.DAY_OF_MONTH)
        val dueAt = Calendar.getInstance().apply {
            set(year, month, day, 9, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val now = System.currentTimeMillis()
        val dueDay = Calendar.getInstance().apply {
            timeInMillis = dueAt
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val today = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val effectiveDueAt = when {
            dueAt > now -> dueAt
            dueDay == today -> now + TimeUnit.MINUTES.toMillis(1)
            else -> return
        }

        val sevenDaysBefore = effectiveDueAt - TimeUnit.DAYS.toMillis(7)
        val triggerAt = if (sevenDaysBefore > now) sevenDaysBefore else effectiveDueAt
        val stage = if (sevenDaysBefore > now) PRE_DUE else DUE
        alarm.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerAt,
            pendingIntent(context, dueDateUtc, stage),
        )
        if (stage == PRE_DUE) {
            alarm.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                effectiveDueAt,
                pendingIntent(context, dueDateUtc, DUE),
            )
        }
    }

    fun cancel(context: Context) {
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        listOf(PRE_DUE, DUE).forEach { stage ->
            alarm.cancel(pendingIntent(context, 0L, stage))
        }
    }

    private fun pendingIntent(context: Context, dueDate: Long, stage: Int): PendingIntent {
        val intent = Intent(context, ServiceReminderReceiver::class.java)
            .setAction(ACTION_REMINDER)
            .putExtra(EXTRA_DUE_DATE, dueDate)
            .putExtra(EXTRA_STAGE, stage)
        return PendingIntent.getBroadcast(
            context,
            stage,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    internal fun dueDate(intent: Intent): Long = intent.getLongExtra(EXTRA_DUE_DATE, 0L)
    internal fun stage(intent: Intent): Int = intent.getIntExtra(EXTRA_STAGE, DUE)
    internal const val STAGE_PRE_DUE = PRE_DUE
    internal const val STAGE_DUE = DUE
}
