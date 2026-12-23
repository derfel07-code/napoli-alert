package com.kurdt89.napoli.alert

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class AlertsWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val storage = FavoritesStorage(applicationContext)
        if (!storage.isGlobalNotificationsEnabled()) return@withContext Result.success()

        val endpoint = storage.getAlertsEndpoint()
        if (endpoint.isBlank()) return@withContext Result.success()

        try {
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                requestMethod = "GET"
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()

            val json = JSONObject(body)
            val arr = json.optJSONArray("alerts") ?: return@withContext Result.success()
            val favorites = storage.getFavorites().filter { it.notifyEnabled }
            val notifyAllStrikes = storage.isNotifyAllStrikes()
            val seen = storage.getSeenAlertIds().toMutableSet()
            val isFirstRun = seen.isEmpty()

            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val alert = TransportAlert(
                    id = o.optString("id"),
                    type = o.optString("type"),
                    title = o.optString("title"),
                    message = o.optString("message"),
                    status = o.optString("status"),
                    source = o.optString("source")
                )
                if (alert.id.isBlank()) continue
                if (!seen.contains(alert.id)) {
                    seen.add(alert.id)
                    if (!isFirstRun && matches(alert, favorites, notifyAllStrikes)) {
                        NotificationHelper.sendAlert(applicationContext, alert)
                    }
                }
            }
            storage.saveSeenAlertIds(seen)
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    private fun matches(
        alert: TransportAlert,
        favorites: List<FavoriteLine>,
        notifyAllStrikes: Boolean
    ): Boolean {
        val text = "${alert.title} ${alert.message}".lowercase()
        if (alert.type == "sciopero") {
            if (notifyAllStrikes) return true
            return favorites.any { text.contains(it.label.lowercase()) }
        }
        return favorites.any { fav ->
            when (fav.type) {
                LineType.METRO -> {
                    val num = Regex("(\\d+)").find(fav.id)?.groupValues?.get(1)
                    if (num != null) Regex("linea\\s*$num\\b").containsMatchIn(text)
                    else text.contains("metro")
                }
                LineType.FUNICOLARE -> {
                    val key = fav.label.lowercase().replace("funicolare ", "").trim()
                    text.contains(key)
                }
                LineType.BUS -> {
                    val escaped = Regex.escape(fav.label.trim())
                    Regex("(?i)(?:^|[^a-z0-9])$escaped(?:$|[^a-z0-9])").containsMatchIn(text)
                }
            }
        }
    }
}
