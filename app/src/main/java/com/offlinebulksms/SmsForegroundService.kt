package com.offlinebulksms

import android.app.*
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.telephony.SmsManager
import androidx.core.app.NotificationCompat
import java.util.concurrent.atomic.AtomicBoolean

class SmsForegroundService : Service() {
    companion object {
        const val ACTION_START = "com.offlinebulksms.START"
        const val ACTION_STOP = "com.offlinebulksms.STOP"
        const val ACTION_STATUS = "com.offlinebulksms.STATUS"
        const val CHANNEL = "sms_campaign"
        @Volatile var running = false
        @Volatile var successCount = 0
        @Volatile var failedCount = 0
        private val stopFlag = AtomicBoolean(false)
    }

    private var thread: Thread? = null
    private var contacts: ArrayList<ContactItem> = arrayListOf()
    private var message = ""
    private var subId = -1
    private var delayMs = 5000L

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                if (running) return START_NOT_STICKY
                contacts = intent.getSerializableExtra("contacts") as? ArrayList<ContactItem> ?: arrayListOf()
                message = intent.getStringExtra("message").orEmpty()
                subId = intent.getIntExtra("subId", -1)
                delayMs = intent.getLongExtra("delayMs", 5000L).coerceIn(1000L, 600000L)
                stopFlag.set(false)
                successCount = 0
                failedCount = 0
                startForeground(11, notification("Campaign running"))
                running = true
                thread = Thread { sendQueue() }.also { it.start() }
            }
            ACTION_STOP -> {
                stopFlag.set(true)
                running = false
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
            ACTION_STATUS -> {
                val status = intent.getStringExtra("status")
                val index = intent.getIntExtra("index", -1)
                if (status == "Success") successCount++ else if (status == "Failed") failedCount++
                if (index in contacts.indices) contacts[index].status = status ?: "Failed"
            }
        }
        return START_NOT_STICKY
    }

    private fun sendQueue() {
        try {
            val manager = if (Build.VERSION.SDK_INT >= 31) {
                getSystemService(SmsManager::class.java).createForSubscriptionId(subId)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getSmsManagerForSubscriptionId(subId)
            }
            contacts.forEachIndexed { index, contact ->
                if (stopFlag.get()) return@forEachIndexed
                if (!contact.consented || contact.status != "Pending") return@forEachIndexed
                val parts = manager.divideMessage(message.replace("{name}", contact.name))
                val sent = PendingIntent.getBroadcast(
                    this, index,
                    Intent(this, SmsStatusReceiver::class.java).putExtra("index", index),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                if (parts.size > 1) {
                    val sentList = ArrayList<PendingIntent>().apply { repeat(parts.size) { add(sent) } }
                    manager.sendMultipartTextMessage(contact.phone, null, parts, sentList, null)
                } else {
                    manager.sendTextMessage(contact.phone, null, message.replace("{name}", contact.name), sent, null)
                }
                Thread.sleep(delayMs)
            }
        } catch (_: Exception) {
            failedCount++
        } finally {
            running = false
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL, "SMS Campaign", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun notification(text: String) =
        NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.sym_action_email)
            .setContentTitle("Offline Bulk SMS")
            .setContentText(text)
            .setOngoing(true)
            .build()

    override fun onBind(intent: Intent?): IBinder? = null
}
