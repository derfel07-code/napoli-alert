package com.kurdt89.napoli.alert

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NotificationHelper.createChannels(this)

        val workRequest = PeriodicWorkRequestBuilder<AlertsWorker>(15, TimeUnit.MINUTES).build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "nta_alerts_check",
            ExistingPeriodicWorkPolicy.KEEP,
            workRequest
        )

        setContent {
            MaterialTheme {
                NapoliAlertApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NapoliAlertApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val storage = remember { FavoritesStorage(context) }
    val scope = rememberCoroutineScope()

    var tab by remember { mutableIntStateOf(0) }
    var favorites by remember { mutableStateOf(storage.getFavorites()) }
    var globalNotify by remember { mutableStateOf(storage.isGlobalNotificationsEnabled()) }
    var notifyAllStrikes by remember { mutableStateOf(storage.isNotifyAllStrikes()) }
    var contactEmail by remember { mutableStateOf(storage.getContactEmail()) }
    var alertsUrl by remember { mutableStateOf(storage.getAlertsEndpoint()) }
    var newBusLine by remember { mutableStateOf("") }
    var buses by remember { mutableStateOf<List<LiveBus>>(emptyList()) }
    var busStatus by remember { mutableStateOf("Inserisci l'email e premi Aggiorna") }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Napoli Trasporti Alert") })
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    icon = { Text("🚌") },
                    label = { Text("Pullman") }
                )
                NavigationBarItem(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    icon = { Text("★") },
                    label = { Text("Preferiti") }
                )
                NavigationBarItem(
                    selected = tab == 2,
                    onClick = { tab = 2 },
                    icon = { Text("⚙") },
                    label = { Text("Notifiche") }
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            when (tab) {
                0 -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(busStatus, style = MaterialTheme.typography.bodySmall)
                        Button(onClick = {
                            scope.launch {
                                busStatus = "Aggiornamento..."
                                buses = fetchLiveBuses(contactEmail)
                                busStatus = "${buses.size} pullman attivi"
                            }
                        }) { Text("Aggiorna") }
                    }
                    Spacer(Modifier.height(12.dp))
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(buses, key = { it.vehicleId }) { bus ->
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text(
                                        text = if (bus.routeId.isNotBlank()) "Linea ${bus.routeId}" else "Linea n/d",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Matricola mezzo: ${bus.displayNumber} · agg. ${bus.ageSeconds}s fa",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                }
                1 -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newBusLine,
                            onValueChange = { newBusLine = it },
                            label = { Text("Aggiungi linea bus (es. C16)") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = {
                            val clean = newBusLine.trim().uppercase()
                            if (clean.isNotEmpty() && favorites.none { it.label.equals(clean, true) }) {
                                val updated = favorites + FavoriteLine("bus-$clean", clean, LineType.BUS, true)
                                favorites = updated
                                storage.saveFavorites(updated)
                                newBusLine = ""
                            }
                        }) { Text("Aggiungi") }
                    }
                    Spacer(Modifier.height(12.dp))
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(favorites, key = { it.id }) { fav ->
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(fav.label, fontWeight = FontWeight.Bold)
                                        Text(fav.type.label, style = MaterialTheme.typography.bodySmall)
                                    }
                                    Switch(
                                        checked = fav.notifyEnabled,
                                        onCheckedChange = { enabled ->
                                            val updated = favorites.map {
                                                if (it.id == fav.id) it.copy(notifyEnabled = enabled) else it
                                            }
                                            favorites = updated
                                            storage.saveFavorites(updated)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
                2 -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Notifiche globali", fontWeight = FontWeight.Bold)
                        Switch(checked = globalNotify, onCheckedChange = {
                            globalNotify = it
                            storage.setGlobalNotificationsEnabled(it)
                        })
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Avvisa su tutti gli scioperi ANM/TPL")
                        Switch(checked = notifyAllStrikes, onCheckedChange = {
                            notifyAllStrikes = it
                            storage.setNotifyAllStrikes(it)
                        })
                    }
                    Spacer(Modifier.height(16.dp))
                    OutlinedTextField(
                        value = contactEmail,
                        onValueChange = {
                            contactEmail = it
                            storage.setContactEmail(it)
                        },
                        label = { Text("Email per BusOne") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = alertsUrl,
                        onValueChange = {
                            alertsUrl = it
                            storage.setAlertsEndpoint(it)
                        },
                        label = { Text("URL API avvisi Netlify (/.netlify/functions/alerts)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

private suspend fun fetchLiveBuses(email: String): List<LiveBus> = withContext(Dispatchers.IO) {
    if (email.isBlank()) return@withContext emptyList()
    try {
        val url = URL("https://proxy.busone.app/anm/gtfs-rt/vehicle-positions.json")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("X-BusOne-Client", "Napoli Trasporti Alert; $email")
            setRequestProperty("X-BusOne-Use", "personal")
        }
        val text = conn.inputStream.bufferedReader().use { it.readText() }
        conn.disconnect()

        val root = JSONObject(text)
        val entities = root.optJSONArray("entity") ?: return@withContext emptyList()
        val nowSec = System.currentTimeMillis() / 1000L

        buildList {
            for (i in 0 until entities.length()) {
                val e = entities.getJSONObject(i)
                val v = e.optJSONObject("vehicle") ?: continue
                val pos = v.optJSONObject("position") ?: continue
                val trip = v.optJSONObject("trip")
                val vehicleMeta = v.optJSONObject("vehicle")

                val vehicleId = vehicleMeta?.optString("id").orEmpty().ifBlank { e.optString("id") }
                // Fix identificativi: separa l'ID tecnico dalla matricola leggibile sul mezzo
                val label = vehicleMeta?.optString("label").orEmpty().ifBlank { vehicleId }
                val routeId = trip?.optString("routeId").orEmpty()
                    .ifBlank { trip?.optString("route_id").orEmpty() }
                val ts = v.optLong("timestamp", e.optLong("timestamp", 0L))
                val age = if (ts > 0) (nowSec - ts).coerceAtLeast(0) else 9999L
                if (age <= 180) {
                    add(
                        LiveBus(
                            vehicleId = vehicleId,
                            displayNumber = label,
                            routeId = routeId,
                            lat = pos.optDouble("latitude"),
                            lon = pos.optDouble("longitude"),
                            ageSeconds = age
                        )
                    )
                }
            }
        }
    } catch (_: Exception) {
        emptyList()
    }
}
