package net.prototux.aare.launch

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.util.Log
import org.lsposed.hiddenapibypass.HiddenApiBypass

/** Root app_process entry point. Hands the privileged Binder back to Mereview and serves it. */
object LaunchMain {
    @JvmStatic
    fun main(args: Array<String>) {
        val appPackage = args.getOrNull(0) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { HiddenApiBypass.addHiddenApiExemptions("Landroid/app/ActivityThread;") }
        }
        Looper.prepareMainLooper()
        val host = LaunchHostService(null)
        val context = systemContext()
        if (context != null) {
            val bundle = Bundle().apply { putBinder(EXTRA_BINDER, host) }
            val intent = Intent(ACTION_HOST).setPackage(appPackage).putExtra(EXTRA_BUNDLE, bundle)
            runCatching { context.sendBroadcast(intent) }
                .onFailure { Log.w(TAG, "could not return launch-host Binder", it) }
        }
        Looper.loop()
    }

    @SuppressLint("PrivateApi")
    private fun systemContext(): Context? = runCatching {
        val cls = Class.forName("android.app.ActivityThread")
        val thread = cls.getMethod("currentActivityThread").invoke(null) ?: cls.getMethod("systemMain").invoke(null)
        cls.getMethod("getSystemContext").invoke(thread) as Context
    }.getOrNull()

    const val ACTION_HOST = "net.prototux.aare.LAUNCH_HOST"
    const val EXTRA_BUNDLE = "bundle"
    const val EXTRA_BINDER = "host"
    private const val TAG = "MereviewLaunchMain"
}
