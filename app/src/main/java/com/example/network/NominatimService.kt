package com.example.network

import android.content.Context
import android.location.Geocoder
import android.os.Build
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.Locale
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class NominatimAddressDetails(
    val road: String? = null,
    @Json(name = "house_number") val houseNumber: String? = null,
    val suburb: String? = null,
    val neighbourhood: String? = null,
    val city: String? = null,
    val town: String? = null,
    val municipality: String? = null,
    val state: String? = null,
    val country: String? = null
)

@JsonClass(generateAdapter = true)
data class NominatimPlace(
    @Json(name = "place_id") val placeId: Long = 0L,
    @Json(name = "display_name") val displayName: String = "",
    val lat: String = "0.0",
    val lon: String = "0.0",
    val address: NominatimAddressDetails? = null
)

data class GeocodedSuggestion(
    val displayName: String,
    val shortAddress: String,
    val commune: String,
    val city: String,
    val lat: Double,
    val lng: Double
)

interface NominatimApi {
    @GET("search")
    suspend fun search(
        @Query("q") query: String,
        @Query("format") format: String = "jsonv2",
        @Query("addressdetails") addressDetails: Int = 1,
        @Query("limit") limit: Int = 6,
        @Query("countrycodes") countryCodes: String = "cl"
    ): List<NominatimPlace>

    @GET("reverse")
    suspend fun reverse(
        @Query("lat") lat: Double,
        @Query("lon") lon: Double,
        @Query("format") format: String = "jsonv2",
        @Query("addressdetails") addressDetails: Int = 1
    ): NominatimPlace
}

class GeocodingService(private val appContext: Context) {
    private val api: NominatimApi by lazy {
        val userAgentInterceptor = Interceptor { chain ->
            val request = chain.request().newBuilder()
                .header("User-Agent", "MesaGoAndroid/1.0 (soporte@mesago.cl)")
                .header("Accept-Language", "es-CL,es;q=0.9")
                .build()
            chain.proceed(request)
        }
        val client = OkHttpClient.Builder()
            .addInterceptor(userAgentInterceptor)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
        val moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
        Retrofit.Builder()
            .baseUrl("https://nominatim.openstreetmap.org/")
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(NominatimApi::class.java)
    }

    suspend fun searchAddresses(query: String, restrictToChile: Boolean = true): Result<List<GeocodedSuggestion>> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.length < 3) return@withContext Result.success(emptyList())
            try {
                val results = api.search(
                    query = trimmed,
                    countryCodes = if (restrictToChile) "cl" else ""
                )
                val mapped = results.mapNotNull { place ->
                    val lat = place.lat.toDoubleOrNull() ?: return@mapNotNull null
                    val lng = place.lon.toDoubleOrNull() ?: return@mapNotNull null
                    place.toSuggestion(lat, lng)
                }
                if (mapped.isNotEmpty()) {
                    Result.success(mapped)
                } else {
                    Result.success(fallbackAndroidGeocoder(trimmed))
                }
            } catch (e: Exception) {
                val fallback = runCatching { fallbackAndroidGeocoder(trimmed) }.getOrDefault(emptyList())
                if (fallback.isNotEmpty()) {
                    Result.success(fallback)
                } else {
                    Result.failure(e)
                }
            }
        }

    suspend fun reverseGeocode(lat: Double, lng: Double): GeocodedSuggestion =
        withContext(Dispatchers.IO) {
            try {
                val place = api.reverse(lat = lat, lon = lng)
                place.toSuggestion(lat, lng)
            } catch (_: Exception) {
                GeocodedSuggestion(
                    displayName = "Ubicación en mapa (${"%.5f".format(lat)}, ${"%.5f".format(lng)})",
                    shortAddress = "Pin en mapa (${"%.4f".format(lat)}, ${"%.4f".format(lng)})",
                    commune = "Santiago",
                    city = "Santiago",
                    lat = lat,
                    lng = lng
                )
            }
        }

    @Suppress("DEPRECATION")
    private fun fallbackAndroidGeocoder(query: String): List<GeocodedSuggestion> {
        if (!Geocoder.isPresent()) return emptyList()
        val geocoder = Geocoder(appContext, Locale.forLanguageTag("es-CL"))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return emptyList()
        val addresses = geocoder.getFromLocationName(query, 5) ?: return emptyList()
        return addresses.map { addr ->
            val line = addr.getAddressLine(0) ?: query
            val commune = addr.subLocality ?: addr.locality ?: "Santiago"
            GeocodedSuggestion(
                displayName = line,
                shortAddress = listOfNotNull(addr.thoroughfare, addr.subThoroughfare)
                    .joinToString(" ")
                    .ifBlank { line.substringBefore(",") },
                commune = commune,
                city = addr.locality ?: addr.adminArea ?: "Santiago",
                lat = addr.latitude,
                lng = addr.longitude
            )
        }
    }

    private fun NominatimPlace.toSuggestion(lat: Double, lng: Double): GeocodedSuggestion {
        val roadPart = listOfNotNull(address?.road, address?.houseNumber)
            .joinToString(" ")
            .trim()
            .ifBlank { displayName.substringBefore(",").trim() }
        val communePart = address?.suburb
            ?: address?.neighbourhood
            ?: address?.municipality
            ?: address?.town
            ?: address?.city
            ?: "Santiago"
        val cityPart = address?.city ?: address?.town ?: address?.state ?: "Santiago"
        return GeocodedSuggestion(
            displayName = displayName,
            shortAddress = roadPart,
            commune = communePart,
            city = cityPart,
            lat = lat,
            lng = lng
        )
    }
}
