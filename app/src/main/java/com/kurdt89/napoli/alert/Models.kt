package com.kurdt89.napoli.alert

enum class LineType(val label: String) {
    BUS("Pullman"),
    METRO("Metro"),
    FUNICOLARE("Funicolare")
}

data class FavoriteLine(
    val id: String,
    val label: String,
    val type: LineType,
    val notifyEnabled: Boolean = true
)

data class LiveBus(
    val vehicleId: String,        // ID interno del server
    val displayNumber: String,    // Matricola letta sul pullman (label se presente)
    val routeId: String,          // Linea (es. C16, 151)
    val lat: Double,
    val lon: Double,
    val ageSeconds: Long
)

data class TransportAlert(
    val id: String,
    val type: String,             // "sciopero", "metro", "funicolari", "bus"
    val title: String,
    val message: String,
    val status: String,           // "in-corso", "programmato", "risolto", "avviso"
    val source: String
)
