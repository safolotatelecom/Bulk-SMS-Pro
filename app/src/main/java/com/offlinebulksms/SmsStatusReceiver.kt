package com.offlinebulksms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class SmsStatusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = if (resultCode == android.app.Activity.RESULT_OK) "Success" else "Failed"
        val update = Intent(context, SmsForegroundService::class.java).apply {
            action = SmsForegroundService.ACTION_STATUS
            putExtra("status", status)
            putExtra("index", intent.getIntExtra("index", -1))
        }
        context.startService(update)
    }
}
