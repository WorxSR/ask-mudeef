package com.example.ui.util

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

data class DetectedDeviceLocation(
    val countryCode: String?,
    val countryName: String?,
    val areaName: String?,
    val source: String,
    val hasLocationPermission: Boolean,
)

object CountryLocationHelper {

    private val geoHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
            .build()
    }

    fun hasLocationPermission(context: Context): Boolean {
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        return coarse || fine
    }

    suspend fun detectCurrentCountry(
        context: Context,
        allowNetworkFallback: Boolean = true,
    ): DetectedDeviceLocation = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val permissionGranted = hasLocationPermission(appContext)

        if (permissionGranted) {
            val gpsResult = detectViaLocationManager(appContext)
            if (gpsResult != null && !gpsResult.countryCode.isNullOrBlank()) {
                return@withContext gpsResult.copy(hasLocationPermission = true)
            }
        }

        val simOrNetwork = detectViaTelephony(appContext)
        if (!simOrNetwork.isNullOrBlank()) {
            val localeDisplay = runCatching {
                Locale.Builder().setRegion(simOrNetwork).build().displayCountry.takeIf { it.isNotBlank() }
            }.getOrNull()
            return@withContext DetectedDeviceLocation(
                countryCode = simOrNetwork,
                countryName = localeDisplay,
                areaName = null,
                source = "network",
                hasLocationPermission = permissionGranted,
            )
        }

        if (allowNetworkFallback) {
            val ipGeo = detectViaIpLookup()
            if (ipGeo != null && !ipGeo.countryCode.isNullOrBlank()) {
                return@withContext ipGeo.copy(hasLocationPermission = permissionGranted)
            }
        }

        val localeCountry = Locale.getDefault().country.trim().uppercase().takeIf { it.length == 2 }
        val localeName = localeCountry?.let { code ->
            runCatching {
                Locale.Builder().setRegion(code).build().displayCountry.takeIf { name -> name.isNotBlank() }
            }.getOrNull()
        }
        DetectedDeviceLocation(
            countryCode = localeCountry,
            countryName = localeName,
            areaName = null,
            source = "locale",
            hasLocationPermission = permissionGranted,
        )
    }

    @SuppressLint("MissingPermission")
    private suspend fun detectViaLocationManager(context: Context): DetectedDeviceLocation? {
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER,
        )
        val bestLocation: Location? = providers
            .mapNotNull { provider ->
                runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
            }
            .maxByOrNull { it.time }

        bestLocation ?: return null
        if (!Geocoder.isPresent()) return null

        val geocoder = Geocoder(context, Locale.ENGLISH)
        val address = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            withTimeoutOrNull(2500L) {
                suspendCancellableCoroutine<Address?> { cont ->
                    runCatching {
                        geocoder.getFromLocation(
                            bestLocation.latitude,
                            bestLocation.longitude,
                            1,
                            object : Geocoder.GeocodeListener {
                                override fun onGeocode(addresses: MutableList<Address>) {
                                    if (cont.isActive) cont.resume(addresses.firstOrNull())
                                }

                                override fun onError(errorMessage: String?) {
                                    if (cont.isActive) cont.resume(null)
                                }
                            },
                        )
                    }.onFailure {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
        } else {
            @Suppress("DEPRECATION")
            runCatching {
                geocoder.getFromLocation(bestLocation.latitude, bestLocation.longitude, 1)?.firstOrNull()
            }.getOrNull()
        }

        val code = address?.countryCode?.trim()?.uppercase()?.takeIf { it.length == 2 } ?: return null
        val area = address.subLocality?.takeIf { it.isNotBlank() }
            ?: address.locality?.takeIf { it.isNotBlank() }
        return DetectedDeviceLocation(
            countryCode = code,
            countryName = address.countryName,
            areaName = area,
            source = "gps",
            hasLocationPermission = true,
        )
    }

    private fun detectViaTelephony(context: Context): String? {
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager ?: return null
        val networkIso = tm.networkCountryIso?.trim()?.uppercase()?.takeIf { it.length == 2 }
        if (networkIso != null) return networkIso
        return tm.simCountryIso?.trim()?.uppercase()?.takeIf { it.length == 2 }
    }

    private fun detectViaIpLookup(): DetectedDeviceLocation? {
        val endpoints = listOf(
            "https://ipwho.is/",
            "https://ipapi.co/json/",
        )
        for (url in endpoints) {
            val parsed = runCatching {
                val req = Request.Builder().url(url).get().build()
                geoHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val raw = resp.body?.string()?.trim().orEmpty()
                    if (!raw.startsWith("{")) return@use null
                    val json = JSONObject(raw)
                    if (json.has("success") && !json.optBoolean("success", true)) return@use null
                    val code = json.optString("country_code", "").trim().uppercase().takeIf { it.length == 2 }
                        ?: return@use null
                    val countryName = json.optString("country", "")
                        .ifBlank { json.optString("country_name", "") }
                        .takeIf { it.isNotBlank() }
                    val city = json.optString("city", "").takeIf { it.isNotBlank() }
                    DetectedDeviceLocation(
                        countryCode = code,
                        countryName = countryName,
                        areaName = city,
                        source = "ip",
                        hasLocationPermission = false,
                    )
                }
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }
}
