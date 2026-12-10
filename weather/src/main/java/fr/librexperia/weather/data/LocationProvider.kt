package fr.librexperia.weather.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

/** Position approximative via le LocationManager d'Android (sans services Google). */
class LocationProvider(context: Context) {
    private val app = context.applicationContext
    private val manager: LocationManager? = app.getSystemService(LocationManager::class.java)

    fun hasPermission(): Boolean =
        app.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    suspend fun currentPlace(): Place? {
        if (!hasPermission() || manager == null) return null
        val location = withTimeoutOrNull(12_000) { fresh() } ?: lastKnown() ?: return null
        val name = reverseGeocode(location) ?: "Ma position"
        return Place(
            id = Place.CURRENT_ID,
            name = name,
            latitude = location.latitude,
            longitude = location.longitude,
            isCurrentLocation = true,
        )
    }

    @SuppressLint("MissingPermission")
    private suspend fun fresh(): Location? {
        val m = manager ?: return null
        val provider = when {
            m.isProviderEnabled(LocationManager.FUSED_PROVIDER) -> LocationManager.FUSED_PROVIDER
            m.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            else -> return null
        }
        return suspendCancellableCoroutine { cont ->
            val signal = CancellationSignal()
            cont.invokeOnCancellation { signal.cancel() }
            m.getCurrentLocation(provider, signal, app.mainExecutor) { loc ->
                if (cont.isActive) cont.resume(loc)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun lastKnown(): Location? {
        val m = manager ?: return null
        return listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .mapNotNull { runCatching { m.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
    }

    private suspend fun reverseGeocode(location: Location): String? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(app, Locale.FRANCE)
        fun name(a: Address?): String? = a?.locality ?: a?.subAdminArea ?: a?.adminArea
        return withTimeoutOrNull(6_000) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocation(location.latitude, location.longitude, 1, object : Geocoder.GeocodeListener {
                        override fun onGeocode(addresses: MutableList<Address>) {
                            if (cont.isActive) cont.resume(name(addresses.firstOrNull()))
                        }

                        override fun onError(errorMessage: String?) {
                            if (cont.isActive) cont.resume(null)
                        }
                    })
                }
            } else {
                withContext(Dispatchers.IO) {
                    @Suppress("DEPRECATION")
                    runCatching { name(geocoder.getFromLocation(location.latitude, location.longitude, 1)?.firstOrNull()) }.getOrNull()
                }
            }
        }
    }
}
