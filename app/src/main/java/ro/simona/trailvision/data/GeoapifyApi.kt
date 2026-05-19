package ro.simona.trailvision.data

import com.google.gson.Gson
import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class GeoapifyApi(
    private val apiKey: String,
    private val gson: Gson = Gson()
) {
    suspend fun reverseGeocode(lat: Double, lng: Double): GeoapifyReverseGeocodeResult? {
        val url = "$BASE_URL/geocode/reverse?lat=$lat&lon=$lng&lang=ro&format=json&apiKey=${encodedKey()}"
        val json = getJson(url) ?: return null
        val results = json.getAsJsonArray("results") ?: return null
        if (results.size() == 0) return null
        val top = results[0].asJsonObject
        return GeoapifyReverseGeocodeResult(
            formatted = top.get("formatted")?.asString ?: "Locatie necunoscuta",
            city = top.get("city")?.asString,
            country = top.get("country")?.asString
        )
    }

    suspend fun routeDistanceMeters(
        fromLat: Double,
        fromLng: Double,
        toLat: Double,
        toLng: Double
    ): Int? {
        val waypoints = "$fromLat,$fromLng|$toLat,$toLng"
        val url = "$BASE_URL/routing?waypoints=$waypoints&mode=drive&apiKey=${encodedKey()}"
        val json = getJson(url) ?: return null
        val features = json.getAsJsonArray("features") ?: return null
        if (features.size() == 0) return null
        val properties = features[0].asJsonObject.getAsJsonObject("properties") ?: return null
        return properties.get("distance")?.asDouble?.toInt()
    }

    suspend fun nearbyPlaces(
        lat: Double,
        lng: Double,
        categories: String = "catering.restaurant"
    ): List<String> {
        val filter = URLEncoder.encode("circle:$lng,$lat,1500", "UTF-8")
        val bias = URLEncoder.encode("proximity:$lng,$lat", "UTF-8")
        val url = "$BASE_URL/places?categories=$categories&filter=$filter&bias=$bias&limit=5&lang=ro&apiKey=${encodedKey()}"
        val json = getJson(url) ?: return emptyList()
        val features = json.getAsJsonArray("features") ?: return emptyList()
        return features.mapNotNull { feature ->
            val props = feature.asJsonObject.getAsJsonObject("properties")
            props?.get("name")?.asString
        }
    }

    private suspend fun getJson(url: String): JsonObject? = withContext(Dispatchers.IO) {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.requestMethod = "GET"
        connection.connectTimeout = 15000
        connection.readTimeout = 15000
        connection.setRequestProperty("Accept", "application/json")

        runCatching {
            val code = connection.responseCode
            if (code !in 200..299) return@withContext null
            BufferedReader(InputStreamReader(connection.inputStream)).use { reader ->
                gson.fromJson(reader, JsonObject::class.java)
            }
        }.getOrNull().also {
            connection.disconnect()
        }
    }

    private fun encodedKey(): String = URLEncoder.encode(apiKey, "UTF-8")

    companion object {
        private const val BASE_URL = "https://api.geoapify.com/v1"
    }
}

data class GeoapifyReverseGeocodeResult(
    val formatted: String,
    val city: String?,
    val country: String?
)
