package com.igtimer.gray

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Prefs(context).enabled) {
            context.startForegroundService(Intent(context, MonitorService::class.java))
        }
    }
}
