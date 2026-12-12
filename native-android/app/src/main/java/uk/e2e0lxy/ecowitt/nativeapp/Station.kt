package uk.e2e0lxy.ecowitt.nativeapp

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URL
import java.net.URLEncoder
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.net.ssl.HttpsURLConnection
import kotlin.math.*

data class Credentials(val applicationKey: String, val apiKey: String, val mac: String) {
    fun valid() = applicationKey.isNotBlank() && apiKey.isNotBlank() && Regex("(?i)([0-9a-f]{2}:){5}[0-9a-f]{2}").matches(mac)
    override fun toString() = "Credentials(redacted)"
}
data class Coordinates(val latitude: Double, val longitude: Double) {
    fun valid() = latitude.isFinite() && longitude.isFinite() && latitude in -90.0..90.0 && longitude in -180.0..180.0
}
data class Reading(val group: String, val name: String, val value: String, val unit: String)
data class Station(val name: String, val coordinates: Coordinates?, val readings: List<Reading>)
data class Nearby(val id: String, val name: String, val distanceMiles: Double)

fun distanceMiles(a: Coordinates, b: Coordinates): Double {
    val dLat = Math.toRadians(b.latitude - a.latitude)
    val dLon = Math.toRadians(b.longitude - a.longitude)
    val h = sin(dLat / 2).pow(2) + cos(Math.toRadians(a.latitude)) * cos(Math.toRadians(b.latitude)) * sin(dLon / 2).pow(2)
    return 3958.7613 * 2 * asin(sqrt(h.coerceIn(0.0, 1.0)))
}

class CredentialStore(context: Context) {
    private val prefs = context.getSharedPreferences("station_secure", Context.MODE_PRIVATE)
    private val alias = "ecowitt_station_v1"
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }
    fun save(c: Credentials) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        val data = JSONObject().put("application", c.applicationKey).put("api", c.apiKey).put("mac", c.mac)
        val encrypted = cipher.doFinal(data.toString().toByteArray(Charsets.UTF_8))
        check(prefs.edit().putString("iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString("data", Base64.encodeToString(encrypted, Base64.NO_WRAP)).commit())
    }
    fun load(): Credentials? {
        val data = prefs.getString("data", null) ?: return null
        val iv = prefs.getString("iv", null) ?: return null
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
            }
            val json = JSONObject(String(cipher.doFinal(Base64.decode(data, Base64.NO_WRAP)), Charsets.UTF_8))
            Credentials(json.getString("application"), json.getString("api"), json.getString("mac"))
        } catch (_: Exception) { null }
    }
    fun clear() { prefs.edit().clear().commit() }
}

class EcowittClient {
    private val mutex = Mutex()
    private var lastRequest = 0L
    private suspend fun request(endpoint: String, c: Credentials, extra: Map<String,String> = emptyMap()): JSONObject = withContext(Dispatchers.IO) {
        mutex.withLock {
            val wait = 1100L - (android.os.SystemClock.elapsedRealtime() - lastRequest)
            if (wait > 0) delay(wait)
            val params = mapOf("application_key" to c.applicationKey, "api_key" to c.apiKey, "mac" to c.mac) + extra
            val query = params.entries.joinToString("&") { (k,v) -> k + "=" + URLEncoder.encode(v, "UTF-8") }
            val conn = URL("https://api.ecowitt.net/api/v3/device/" + endpoint + "?" + query).openConnection() as HttpsURLConnection
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 15000
            conn.readTimeout = 15000
            try {
                lastRequest = android.os.SystemClock.elapsedRealtime()
                if (conn.responseCode != 200) error("Ecowitt service unavailable")
                val root = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                if (root.optInt("code", -1) != 0) error("Ecowitt rejected the request. Check station credentials.")
                root.getJSONObject("data")
            } finally { conn.disconnect() }
        }
    }
    suspend fun connect(c: Credentials): Station {
        require(c.valid())
        val info = request("info", c)
        val coords = Coordinates(info.optDouble("latitude"), info.optDouble("longitude")).takeIf { it.valid() }
        return Station(info.optString("name", "My weather station").ifBlank { "My weather station" }, coords, current(c))
    }
    suspend fun current(c: Credentials): List<Reading> {
        val data = request("real_time", c, mapOf("call_back" to "all"))
        val result = mutableListOf<Reading>()
        for (group in data.keys()) {
            val fields = data.optJSONObject(group) ?: continue
            for (name in fields.keys()) {
                val item = fields.optJSONObject(name) ?: continue
                if (item.isNull("value")) continue
                val value = item.optString("value", "")
                if (value.isNotBlank() && value != "--") result.add(Reading(group, name, value, item.optString("unit")))
            }
        }
        return result
    }
}
