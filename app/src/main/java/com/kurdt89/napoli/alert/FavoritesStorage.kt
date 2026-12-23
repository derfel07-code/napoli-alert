package com.kurdt89.napoli.alert

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class FavoritesStorage(context: Context) {
    private val prefs = context.getSharedPreferences("nta_prefs", Context.MODE_PRIVATE)

    fun getContactEmail(): String = prefs.getString("contact_email", "") ?: ""
    fun setContactEmail(email: String) {
        prefs.edit().putString("contact_email", email.trim()).apply()
    }

    fun getAlertsEndpoint(): String =
        prefs.getString("alerts_url", "") ?: ""
    fun setAlertsEndpoint(url: String) {
        prefs.edit().putString("alerts_url", url.trim()).apply()
    }

    fun isGlobalNotificationsEnabled(): Boolean =
        prefs.getBoolean("global_notify", true)
    fun setGlobalNotificationsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("global_notify", enabled).apply()
    }

    fun isNotifyAllStrikes(): Boolean =
        prefs.getBoolean("notify_all_strikes", true)
    fun setNotifyAllStrikes(enabled: Boolean) {
        prefs.edit().putBoolean("notify_all_strikes", enabled).apply()
    }

    fun getFavorites(): List<FavoriteLine> {
        val raw = prefs.getString("favorites_json", null) ?: return defaultLines()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        FavoriteLine(
                            id = o.getString("id"),
                            label = o.getString("label"),
                            type = LineType.valueOf(o.getString("type")),
                            notifyEnabled = o.optBoolean("notifyEnabled", true)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            defaultLines()
        }
    }

    fun saveFavorites(list: List<FavoriteLine>) {
        val arr = JSONArray()
        for (f in list) {
            arr.put(
                JSONObject().apply {
                    put("id", f.id)
                    put("label", f.label)
                    put("type", f.type.name)
                    put("notifyEnabled", f.notifyEnabled)
                }
            )
        }
        prefs.edit().putString("favorites_json", arr.toString()).apply()
    }

    fun getSeenAlertIds(): Set<String> =
        prefs.getStringSet("seen_alerts", emptySet()) ?: emptySet()

    fun saveSeenAlertIds(ids: Set<String>) {
        prefs.edit().putStringSet("seen_alerts", ids.take(200).toSet()).apply()
    }

    private fun defaultLines(): List<FavoriteLine> = listOf(
        FavoriteLine("metro-1", "Metro Linea 1", LineType.METRO, true),
        FavoriteLine("metro-6", "Metro Linea 6", LineType.METRO, false),
        FavoriteLine("fun-centrale", "Funicolare Centrale", LineType.FUNICOLARE, true),
        FavoriteLine("fun-chiaia", "Funicolare Chiaia", LineType.FUNICOLARE, false),
        FavoriteLine("fun-mergellina", "Funicolare Mergellina", LineType.FUNICOLARE, false),
        FavoriteLine("fun-montesanto", "Funicolare Montesanto", LineType.FUNICOLARE, false)
    )
}
