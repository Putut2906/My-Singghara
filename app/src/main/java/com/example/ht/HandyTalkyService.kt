package com.example.ht

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

/**
 * Foreground service agar Handy Talky tetap menerima radar + suara saat aplikasi
 * di background atau layar mati/terkunci (selama service hidup).
 *
 * Batas Android: TIDAK bisa berjalan bila proses aplikasi dimatikan total
 * (force-stop / swipe-away yang menghentikan service). Untuk "selalu aktif",
 * service ini startForeground dengan notifikasi persisten + PARTIAL_WAKE_LOCK.
 */
class HandyTalkyService : Service() {

    companion object {
        private const val TAG = "HandyTalkyService"
        private const val CHANNEL_ID = "handytalky_service"
        private const val NOTIF_ID = 9876
        const val ACTION_STOP = "com.example.ht.ACTION_STOP_HT"

        @Volatile
        var isRunning: Boolean = false
            private set

        fun start(context: Context) {
            try {
                ContextCompat.startForegroundService(
                    context, Intent(context, HandyTalkyService::class.java)
                )
            } catch (e: Exception) {
                Log.e(TAG, "start HT service gagal: ${e.message}")
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, HandyTalkyService::class.java))
            } catch (_: Exception) {}
        }
    }

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        createChannel()

        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this, 1, Intent(this, HandyTalkyService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Handy Talky aktif")
            .setContentText("Menerima radar & suara HT di jaringan lokal")
            .setSmallIcon(R.drawable.ic_stat_singghara)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Hentikan", stopIntent)
            .build()

        isRunning = true
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            } else {
                startForeground(NOTIF_ID, notification)
            }
        } catch (e: Exception) {
            Log.w(TAG, "startForeground ditolak: ${e.message}")
        }

        // Nyalakan mesin HT (socket radar + AudioTrack penerima). init() idempoten.
        try { HandyTalkyManager.init(applicationContext) } catch (e: Exception) {
            Log.e(TAG, "HT init gagal: ${e.message}")
        }

        // Wake lock parsial agar tetap menerima saat layar mati.
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MySingghara:HT").apply {
                setReferenceCounted(false)
                if (!isHeld()) acquire(8 * 60 * 60 * 1000L) // max 8 jam, aman
            }
        } catch (e: Exception) {
            Log.w(TAG, "wake lock gagal: ${e.message}")
        }

        return START_STICKY
    }

    override fun onDestroy() {
        isRunning = false
        try { wakeLock?.let { if (it.isHeld) it.release() } } catch (_: Exception) {}
        try { HandyTalkyManager.destroy() } catch (_: Exception) {}
        super.onDestroy()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "Handy Talky", NotificationManager.IMPORTANCE_LOW)
                )
            }
        }
    }
}
