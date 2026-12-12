package uk.e2e0lxy.ecowitt.nativeapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = CredentialStore(this)
        val client = EcowittClient()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF83D9F4), background = Color(0xFF0A1828), surface = Color(0xFF14293B))) {
                Surface(Modifier.fillMaxSize()) { StationApp(store, client) }
            }
        }
    }
}

@Composable
private fun StationApp(store: CredentialStore, client: EcowittClient) {
    var credentials by remember { mutableStateOf(store.load()) }
    var station by remember { mutableStateOf<Station?>(null) }
    var editing by remember { mutableStateOf(credentials == null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var radius by remember { mutableIntStateOf(25) }
    var manualLat by remember { mutableStateOf("") }
    var manualLon by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    LaunchedEffect(credentials, editing) {
        val c = credentials ?: return@LaunchedEffect
        if (editing) return@LaunchedEffect
        while (true) {
            try {
                station = client.connect(c)
                error = null
            } catch (e: CancellationException) { throw e }
              catch (_: Exception) { error = "Unable to refresh station. Check connection and credentials." }
            delay(60000)
        }
    }
    if (editing) {
        var appKey by remember { mutableStateOf(credentials?.applicationKey ?: "") }
        var apiKey by remember { mutableStateOf(credentials?.apiKey ?: "") }
        var mac by remember { mutableStateOf(credentials?.mac ?: "") }
        LazyColumn(Modifier.fillMaxSize().safeDrawingPadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item { Text("Ecowitt Weather", style = MaterialTheme.typography.headlineLarge) }
            item { Text("Connect your own weather station. Keys are encrypted on this device and sent only to Ecowitt.") }
            item { OutlinedTextField(appKey, { appKey = it }, label = { Text("Application key") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth()) }
            item { OutlinedTextField(apiKey, { apiKey = it }, label = { Text("API key") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth()) }
            item { OutlinedTextField(mac, { mac = it }, label = { Text("Station MAC address") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
            item {
                Button(enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = {
                    val c = Credentials(appKey.trim(), apiKey.trim(), mac.trim().replace("-", ":").uppercase(Locale.ROOT))
                    if (!c.valid()) { error = "Enter both keys and a valid MAC address."; return@Button }
                    scope.launch {
                        busy = true
                        error = null
                        try {
                            val result = client.connect(c)
                            store.save(c)
                            station = result
                            credentials = c
                            manualLat = ""; manualLon = ""
                            editing = false
                        } catch (e: CancellationException) { throw e }
                          catch (_: Exception) { error = "Connection failed. Check both keys, MAC address and internet connection." }
                        finally { busy = false }
                    }
                }) { Text(if (busy) "Connecting…" else "Connect weather station") }
            }
            if (credentials != null) item { TextButton(onClick = { editing = false; error = null }) { Text("Cancel") } }
            error?.let { item { Text(it, color = MaterialTheme.colorScheme.error) } }
        }
        return
    }
    val current = station
    LazyColumn(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(current?.name ?: "My weather station", style = MaterialTheme.typography.headlineSmall)
                    Text(if (error != null) "Refresh failed — readings may be stale" else if (current == null) "Connecting…" else "Ecowitt cloud")
                }
                TextButton(onClick = { editing = true; error = null }) { Text("Settings") }
            }
        }
        error?.let { item { Text(it, color = MaterialTheme.colorScheme.error) } }
        if (current != null) {
            val temperature = current.readings.firstOrNull { it.group == "outdoor" && it.name == "temperature" }
            if (temperature != null) item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp)) {
                        Text("Outdoor temperature")
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(temperature.value + " " + temperature.unit, style = MaterialTheme.typography.displayMedium, modifier = Modifier.weight(1f))
                            val value = temperature.value.toFloatOrNull()
                            val celsius = if (temperature.unit.contains("F", true)) value?.let { (it - 32f) * 5f / 9f } else value
                            Canvas(Modifier.size(44.dp, 100.dp)) {
                                val x = size.width / 2
                                val bottom = size.height * .85f
                                drawLine(Color(0xFF536778), Offset(x, 12f), Offset(x, bottom), 20f, StrokeCap.Round)
                                celsius?.let { drawLine(Color(0xFF63D6EF), Offset(x, bottom), Offset(x, bottom - (bottom - 12f) * ((it + 30f) / 80f).coerceIn(0f, 1f)), 10f, StrokeCap.Round) }
                                drawCircle(Color(0xFF63D6EF), 13f, Offset(x, bottom))
                            }
                        }
                    }
                }
            }
            items(current.readings.groupBy { it.group }.entries.toList(), key = { it.key }) { group ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(group.key.replace('_', ' ').replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleMedium)
                        for (r in group.value) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(r.name.replace('_', ' '), Modifier.weight(1f))
                            Text(r.value + " " + r.unit)
                        }
                    }
                }
            }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Nearby weather stations", style = MaterialTheme.typography.titleLarge)
                    val manual = Coordinates(manualLat.toDoubleOrNull() ?: Double.NaN, manualLon.toDoubleOrNull() ?: Double.NaN).takeIf { it.valid() }
                    val coords = manual ?: current?.coordinates
                    Text(coords?.let { "Search centre: %.3f, %.3f".format(Locale.ROOT, it.latitude, it.longitude) } ?: "Station location unavailable")
                    OutlinedTextField(manualLat, { manualLat = it }, label = { Text("Override latitude (optional)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(manualLon, { manualLon = it }, label = { Text("Override longitude (optional)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                    if ((manualLat.isNotBlank() || manualLon.isNotBlank()) && manual == null) Text("Enter valid latitude and longitude.")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (r in listOf(10,25,50,100)) FilterChip(selected = radius == r, onClick = { radius = r }, label = { Text("$r mi") })
                    }
                    Text("Nearby public station provider is not connected. No station results are available.")
                }
            }
        }
        item { TextButton(onClick = { store.clear(); credentials = null; station = null; editing = true; error = null; manualLat = ""; manualLon = "" }) { Text("Disconnect station") } }
    }
}
