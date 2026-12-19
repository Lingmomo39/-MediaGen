package com.example.mediagen

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder

/** 视频生成期间保持后台运行的前台服务（仅显示一条常驻通知）。 */
class KeepAliveService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel("keep", "后台生成", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, "keep")
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("汐境")
            .setContentText("视频生成中，保持后台运行…")
            .setOngoing(true)
            .build()
        startForeground(7, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        return START_NOT_STICKY
    }
}
