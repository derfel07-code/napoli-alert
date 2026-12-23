package com.kurdt89.napoli.alert

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat

object NotificationHelper {
    const val CHANNEL_STRIKES = "nta_strikes"
    const val CHANNEL_DISRUPTIONS = "nta_disruptions"

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_STRIKES,
                    "Scioperi Trasporti Napoli",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply { description = "Notifiche su scioperi ANM e TPL Napoli" }
            )
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_DISRUPTIONS,
                    "Interruzioni e Guasti",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply { description = "Guasti e sospensioni delle linee preferite" }
            )
        }
    }

    fun sendAlert(context: Context, alert: TransportAlert) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = if (alert.type == "sciopero") CHANNEL_STRIKES else CHANNEL_DISRUPTIONS

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(
                if (alert.status == "risolto") "Ripristinato · ${alert.title}" else alert.title
            )
            .setContentText(alert.message.take(180))
            .setStyle(NotificationCompat.BigTextStyle().bigText(alert.message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        manager.notify(alert.id.hashCode(), notification)
    }
}
