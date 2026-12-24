package net.prototux.aare.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Re-arms wireless listening after a reboot, if the user enabled it. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            net.prototux.aare.mirror.PhoneScreenDisplayProfile.recover(context)
            ServiceReminderScheduler.schedule(
                context,
                context.getSharedPreferences("settings", Context.MODE_PRIVATE).getLong("service_due_date", 0L),
            )
            ProjectionService.startIdleIfEnabled(context)
        }
    }
}
